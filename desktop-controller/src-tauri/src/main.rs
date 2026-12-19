#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::{
    fs,
    net::{SocketAddr, TcpStream},
    path::{Path, PathBuf},
    sync::Mutex,
    time::{Duration, SystemTime, UNIX_EPOCH},
};
use tauri::{Manager, WindowEvent};

const EXPECTED_PORT: u16 = 8765;
const EXPECTED_PROTOCOL: u64 = 1;

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct DiscoveryDescriptor {
    protocol_version: u64,
    session_id: String,
    url: String,
    port: u16,
    token: String,
    pid: u64,
    started_at: u64,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct BridgeInfo {
    url: String,
    token: String,
    session_id: String,
    protocol_version: u64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct ModInstallerManifest {
    version: String,
    download_url: String,
    sha256: String,
    minecraft_version: String,
    fabric_loader: String,
    mod_id: String,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct MinecraftDirectoryStatus {
    minecraft_dir: String,
    mods_dir: String,
    mods_directory_exists: bool,
    existing_mod_files: Vec<String>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct ModInstallResult {
    version: String,
    installed_file: String,
    minecraft_dir: String,
    mods_dir: String,
    backup_dir: Option<String>,
    sha256: String,
}
#[derive(Default)]
struct CloseToTray(Mutex<bool>);

#[tauri::command]
fn set_close_to_tray(enabled: bool, state: tauri::State<'_, CloseToTray>) -> Result<(), String> {
    let mut value = state.0.lock().map_err(|_| "Не удалось изменить настройку окна".to_string())?;
    *value = enabled;
    Ok(())
}

#[tauri::command]
fn set_tray_status(status: String, app: tauri::AppHandle) -> Result<(), String> {
    let label = match status.as_str() {
        "online" => "CONNECTED",
        "connecting" => "CONNECTING",
        "reconnecting" => "RECONNECTING",
        "waiting" => "WAITING FOR MINECRAFT",
        _ => "OFFLINE",
    };
    if let Some(tray) = app.tray_by_id("uranium-tray") {
        tray.set_tooltip(Some(&format!("Uranium Control · {label}")))
            .map_err(|e| format!("Не удалось обновить статус трея: {e}"))?;
    }
    Ok(())
}

#[tauri::command]
fn set_autostart(enabled: bool, app: tauri::AppHandle) -> Result<(), String> {
    use tauri_plugin_autostart::ManagerExt;
    let manager = app.autolaunch();
    let result = if enabled { manager.enable() } else { manager.disable() };
    result.map_err(|e| format!("Не удалось изменить автозапуск: {e}"))
}

#[tauri::command]
fn get_autostart(app: tauri::AppHandle) -> Result<bool, String> {
    use tauri_plugin_autostart::ManagerExt;
    app.autolaunch().is_enabled().map_err(|e| format!("Не удалось проверить автозапуск: {e}"))
}

fn descriptor_path() -> Option<PathBuf> {
    let base = match std::env::var_os("LOCALAPPDATA") {
        Some(value) => PathBuf::from(value).join("Uranium"),
        None => match std::env::var_os("USERPROFILE") {
            Some(value) => PathBuf::from(value).join(".uranium"),
            None => return None,
        },
    };
    Some(base.join("bridge.json"))
}

/// Reads only a valid, current-protocol loopback session descriptor.
#[tauri::command]
fn discover_minecraft_bridge() -> Result<Option<BridgeInfo>, String> {
    let descriptor = match descriptor_path() { Some(path) => path, None => return Ok(None) };
    let contents = match fs::read_to_string(descriptor) { Ok(value) => value, Err(_) => return Ok(None) };
    let info: DiscoveryDescriptor = match serde_json::from_str(&contents) { Ok(value) => value, Err(_) => return Ok(None) };
    let valid_token = info.token.len() == 43 && info.token.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-');
    let valid_session = !info.session_id.is_empty() && info.session_id.len() <= 64;
    if info.protocol_version != EXPECTED_PROTOCOL || info.port != EXPECTED_PORT
        || info.url != format!("ws://127.0.0.1:{EXPECTED_PORT}") || !valid_token
        || !valid_session || info.pid == 0 || info.started_at == 0 { return Ok(None); }
    let address = SocketAddr::from(([127, 0, 0, 1], info.port));
    if TcpStream::connect_timeout(&address, Duration::from_millis(300)).is_err() { return Ok(None); }
    Ok(Some(BridgeInfo { url: info.url, token: info.token, session_id: info.session_id, protocol_version: info.protocol_version }))
}

#[tauri::command]
fn get_default_minecraft_dir() -> Result<String, String> {
    let root = std::env::var_os("APPDATA")
        .map(PathBuf::from)
        .or_else(|| {
            std::env::var_os("USERPROFILE")
                .map(PathBuf::from)
                .map(|path| path.join("AppData").join("Roaming"))
        })
        .ok_or_else(|| "Не удалось определить папку AppData. Укажи каталог Minecraft вручную.".to_string())?;

    Ok(root.join(".minecraft").to_string_lossy().into_owned())
}

fn is_stable_semver(value: &str) -> bool {
    let parts: Vec<&str> = value.split('.').collect();
    parts.len() == 3 && parts.iter().all(|part| {
        !part.is_empty()
            && part.bytes().all(|byte| byte.is_ascii_digit())
            && (*part == "0" || !part.starts_with('0'))
    })
}

fn is_uranium_mod_filename(name: &str) -> bool {
    if name.eq_ignore_ascii_case("uranium-client.jar") {
        return true;
    }
    let Some(version) = name
        .strip_prefix("uranium-client-")
        .and_then(|value| value.strip_suffix(".jar"))
    else {
        return false;
    };
    is_stable_semver(version)
}

fn inspect_minecraft_directory_inner(minecraft_dir: &str) -> Result<MinecraftDirectoryStatus, String> {
    let root = PathBuf::from(minecraft_dir.trim());
    if root.as_os_str().is_empty() {
        return Err("Не указана папка Minecraft.".to_string());
    }
    if !root.exists() || !root.is_dir() {
        return Err(format!("Папка Minecraft не найдена: {}", root.to_string_lossy()));
    }
    let looks_like_minecraft = ["versions", "libraries", "mods"]
        .iter()
        .any(|marker| root.join(marker).is_dir());
    if !looks_like_minecraft {
        return Err("Выбранная папка не похожа на каталог Minecraft: внутри не найдены папки versions, libraries или mods.".to_string());
    }

    let mods_dir = root.join("mods");
    let mods_directory_exists = mods_dir.is_dir();
    let mut existing_mod_files = Vec::new();
    if mods_directory_exists {
        let entries = fs::read_dir(&mods_dir)
            .map_err(|error| format!("Не удалось прочитать папку mods: {error}"))?;
        for entry in entries {
            let entry = entry.map_err(|error| format!("Не удалось прочитать содержимое mods: {error}"))?;
            let file_type = entry.file_type().map_err(|error| format!("Не удалось определить тип файла: {error}"))?;
            if !file_type.is_file() { continue; }
            if let Some(name) = entry.file_name().to_str() {
                if is_uranium_mod_filename(name) { existing_mod_files.push(name.to_string()); }
            }
        }
    }
    existing_mod_files.sort();
    Ok(MinecraftDirectoryStatus {
        minecraft_dir: root.to_string_lossy().into_owned(),
        mods_dir: mods_dir.to_string_lossy().into_owned(),
        mods_directory_exists,
        existing_mod_files,
    })
}

#[tauri::command]
fn inspect_minecraft_directory(minecraft_dir: String) -> Result<MinecraftDirectoryStatus, String> {
    inspect_minecraft_directory_inner(&minecraft_dir)
}

fn backup_directory() -> Result<PathBuf, String> {
    let root = std::env::var_os("LOCALAPPDATA")
        .map(PathBuf::from)
        .or_else(|| std::env::var_os("APPDATA").map(PathBuf::from))
        .ok_or_else(|| "Не удалось определить папку для резервных копий.".to_string())?;
    let timestamp = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_err(|_| "Системные часы вернули некорректное время.".to_string())?
        .as_millis();
    Ok(root.join("Uranium").join("Backups").join("ModInstaller").join(timestamp.to_string()))
}

fn restore_backups(backup_dir: &Path, originals: &[PathBuf]) {
    for original in originals {
        if original.exists() { continue; }
        if let Some(name) = original.file_name() {
            let backup = backup_dir.join(name);
            if backup.is_file() { let _ = fs::copy(backup, original); }
        }
    }
}

#[tauri::command]
async fn install_minecraft_mod(
    minecraft_dir: String,
    manifest: ModInstallerManifest,
) -> Result<ModInstallResult, String> {
    if manifest.mod_id != "uranium-client" {
        return Err("Манифест относится не к Uranium Client (mod ID не совпадает).".to_string());
    }
    if !is_stable_semver(&manifest.version) {
        return Err("Указана некорректная стабильная версия мода.".to_string());
    }
    if manifest.minecraft_version.trim().is_empty() || manifest.fabric_loader.trim().is_empty() {
        return Err("В манифесте не указаны требования Minecraft и Fabric Loader.".to_string());
    }
    if manifest.sha256.len() != 64 || !manifest.sha256.bytes().all(|byte| byte.is_ascii_hexdigit()) {
        return Err("В манифесте указан некорректный SHA-256.".to_string());
    }
    const RELEASE_PREFIX: &str = "https://github.com/Jijambae/Uranium-Client/releases/download/";
    if !manifest.download_url.starts_with(RELEASE_PREFIX) {
        return Err("Загрузка разрешена только из официального GitHub Release Uranium Client.".to_string());
    }

    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(90))
        .connect_timeout(Duration::from_secs(20))
        .redirect(reqwest::redirect::Policy::limited(10))
        .build()
        .map_err(|error| format!("Не удалось подготовить загрузчик: {error}"))?;
    let response = client
        .get(&manifest.download_url)
        .header(reqwest::header::USER_AGENT, "Uranium-Control-Mod-Installer")
        .send()
        .await
        .map_err(|error| format!("Не удалось скачать мод: {error}"))?;
    if !response.status().is_success() {
        return Err(format!("GitHub вернул HTTP {} при загрузке мода.", response.status()));
    }
    let final_url = response.url();
    let allowed_final_host = matches!(
        final_url.host_str().unwrap_or_default(),
        "github.com" | "release-assets.githubusercontent.com" | "objects.githubusercontent.com"
    );
    if final_url.scheme() != "https" || !allowed_final_host {
        return Err("GitHub перенаправил загрузку на неожиданный адрес. Установка отменена.".to_string());
    }
    if response.content_length().is_some_and(|length| length > 100 * 1024 * 1024) {
        return Err("Размер файла превышает безопасный лимит 100 МБ.".to_string());
    }
    let downloaded = response.bytes().await
        .map_err(|error| format!("Не удалось получить файл мода: {error}"))?;
    if downloaded.is_empty() || downloaded.len() as u64 > 100 * 1024 * 1024 {
        return Err("Загруженный файл пуст или превышает лимит 100 МБ.".to_string());
    }

    let actual_sha256 = Sha256::digest(&downloaded)
        .iter()
        .map(|byte| format!("{:02x}", byte))
        .collect::<String>();
    if !actual_sha256.eq_ignore_ascii_case(&manifest.sha256) {
        return Err(format!("Проверка SHA-256 не пройдена. Ожидалось {}, получено {}. Файл не установлен.", manifest.sha256, actual_sha256));
    }

    let folder_status = inspect_minecraft_directory_inner(&minecraft_dir)?;
    let mods_dir = PathBuf::from(&folder_status.mods_dir);
    fs::create_dir_all(&mods_dir)
        .map_err(|error| format!("Не удалось создать папку mods: {error}"))?;
    let installed_name = format!("uranium-client-{}.jar", manifest.version);
    let installed_path = mods_dir.join(&installed_name);
    let temporary_path = mods_dir.join(format!(".{installed_name}.part"));
    if temporary_path.exists() {
        fs::remove_file(&temporary_path).map_err(|error| format!("Не удалось очистить временный файл: {error}"))?;
    }
    fs::write(&temporary_path, &downloaded)
        .map_err(|error| format!("Не удалось сохранить временный JAR: {error}"))?;

    let existing_paths: Vec<PathBuf> = folder_status.existing_mod_files.iter().map(|name| mods_dir.join(name)).collect();
    let mut backup_path: Option<PathBuf> = None;
    if !existing_paths.is_empty() {
        let backup_dir = match backup_directory() {
            Ok(path) => path,
            Err(error) => { let _ = fs::remove_file(&temporary_path); return Err(error); }
        };
        if let Err(error) = fs::create_dir_all(&backup_dir) {
            let _ = fs::remove_file(&temporary_path);
            return Err(format!("Не удалось создать резервную копию: {error}"));
        }
        for original in &existing_paths {
            let Some(name) = original.file_name() else {
                let _ = fs::remove_dir_all(&backup_dir);
                let _ = fs::remove_file(&temporary_path);
                return Err("Не удалось определить имя старого JAR-файла.".to_string());
            };
            if let Err(error) = fs::copy(original, backup_dir.join(name)) {
                let _ = fs::remove_dir_all(&backup_dir);
                let _ = fs::remove_file(&temporary_path);
                return Err(format!("Не удалось создать резервную копию {}: {error}", name.to_string_lossy()));
            }
        }
        for original in &existing_paths {
            if let Err(error) = fs::remove_file(original) {
                restore_backups(&backup_dir, &existing_paths);
                let _ = fs::remove_file(&temporary_path);
                return Err(format!("Не удалось заменить предыдущую версию мода: {error}. Предыдущие файлы восстановлены, где это возможно."));
            }
        }
        backup_path = Some(backup_dir);
    }

    if let Err(error) = fs::rename(&temporary_path, &installed_path) {
        if let Some(backup_dir) = &backup_path { restore_backups(backup_dir, &existing_paths); }
        let _ = fs::remove_file(&temporary_path);
        return Err(format!("Не удалось поместить новый JAR в папку mods: {error}. Предыдущие файлы восстановлены, где это возможно."));
    }

    Ok(ModInstallResult {
        version: manifest.version,
        installed_file: installed_path.to_string_lossy().into_owned(),
        minecraft_dir: folder_status.minecraft_dir,
        mods_dir: mods_dir.to_string_lossy().into_owned(),
        backup_dir: backup_path.map(|path| path.to_string_lossy().into_owned()),
        sha256: actual_sha256,
    })
}
fn main() {
    tauri::Builder::default()
        .manage(CloseToTray(Mutex::new(true)))
        .plugin(tauri_plugin_autostart::init(tauri_plugin_autostart::MacosLauncher::LaunchAgent, Some(vec!["--background"])))
        .plugin(tauri_plugin_notification::init())
        .plugin(tauri_plugin_updater::Builder::new().build())
        .plugin(tauri_plugin_process::init())
        .setup(|app| {
            use tauri::menu::{Menu, MenuItem, PredefinedMenuItem};
            use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
            let show = MenuItem::with_id(app, "show", "Открыть Uranium Control", true, None::<&str>)?;
            let hide = MenuItem::with_id(app, "hide", "Свернуть в трей", true, None::<&str>)?;
            let separator = PredefinedMenuItem::separator(app)?;
            let quit = MenuItem::with_id(app, "quit", "Выход", true, None::<&str>)?;
            let menu = Menu::with_items(app, &[&show, &hide, &separator, &quit])?;
            let mut tray = TrayIconBuilder::with_id("uranium-tray").menu(&menu).tooltip("Uranium Control").show_menu_on_left_click(false);
            if let Some(icon) = app.default_window_icon() { tray = tray.icon(icon.clone()); }
            tray.on_menu_event(|app, event| match event.id().as_ref() {
                "show" => { if let Some(window) = app.get_webview_window("main") { let _ = window.unminimize(); let _ = window.show(); let _ = window.set_focus(); } },
                "hide" => { if let Some(window) = app.get_webview_window("main") { let _ = window.hide(); } },
                "quit" => app.exit(0),
                _ => {}
            }).on_tray_icon_event(|tray, event| {
                if let TrayIconEvent::Click { button: MouseButton::Left, button_state: MouseButtonState::Up, .. } = event {
                    let app = tray.app_handle();
                    if let Some(window) = app.get_webview_window("main") {
                        let _ = window.unminimize();
                        let _ = window.show();
                        let _ = window.set_focus();
                    }
                }
            }).build(app)?;
            if std::env::args().any(|arg| arg == "--background") { if let Some(window) = app.get_webview_window("main") { let _ = window.hide(); } }
            Ok(())
        })
        .on_window_event(|window, event| {
            if let WindowEvent::CloseRequested { api, .. } = event {
                let should_hide = window.app_handle().state::<CloseToTray>().0.lock().map(|v| *v).unwrap_or(true);
                if should_hide { api.prevent_close(); let _ = window.hide(); }
            }
        })
        .invoke_handler(tauri::generate_handler![discover_minecraft_bridge, set_close_to_tray, set_tray_status, set_autostart, get_autostart, get_default_minecraft_dir, inspect_minecraft_directory, install_minecraft_mod])
        .run(tauri::generate_context!())
        .expect("error while running Uranium Control");
}
