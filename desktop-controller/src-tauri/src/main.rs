#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::{
    fs,
    io::{Cursor, Read},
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

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct ModBackupInfo {
    backup_dir: String,
    label: String,
    created_at: Option<u64>,
    minecraft_dir: Option<String>,
    files: Vec<String>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct ModRestoreResult {
    minecraft_dir: String,
    mods_dir: String,
    restored_files: Vec<String>,
    rollback_backup_dir: Option<String>,
}
#[derive(Default)]
struct CloseToTray(Mutex<bool>);

#[tauri::command]
fn set_close_to_tray(enabled: bool, state: tauri::State<'_, CloseToTray>) -> Result<(), String> {
    let mut value = state
        .0
        .lock()
        .map_err(|_| "Не удалось изменить настройку окна".to_string())?;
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
    let result = if enabled {
        manager.enable()
    } else {
        manager.disable()
    };
    result.map_err(|e| format!("Не удалось изменить автозапуск: {e}"))
}

#[tauri::command]
fn get_autostart(app: tauri::AppHandle) -> Result<bool, String> {
    use tauri_plugin_autostart::ManagerExt;
    app.autolaunch()
        .is_enabled()
        .map_err(|e| format!("Не удалось проверить автозапуск: {e}"))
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
    let descriptor = match descriptor_path() {
        Some(path) => path,
        None => return Ok(None),
    };
    let contents = match fs::read_to_string(descriptor) {
        Ok(value) => value,
        Err(_) => return Ok(None),
    };
    let info: DiscoveryDescriptor = match serde_json::from_str(&contents) {
        Ok(value) => value,
        Err(_) => return Ok(None),
    };
    let valid_token = info.token.len() == 43
        && info
            .token
            .bytes()
            .all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-');
    let valid_session = !info.session_id.is_empty() && info.session_id.len() <= 64;
    if info.protocol_version != EXPECTED_PROTOCOL
        || info.port != EXPECTED_PORT
        || info.url != format!("ws://127.0.0.1:{EXPECTED_PORT}")
        || !valid_token
        || !valid_session
        || info.pid == 0
        || info.started_at == 0
    {
        return Ok(None);
    }
    let address = SocketAddr::from(([127, 0, 0, 1], info.port));
    if TcpStream::connect_timeout(&address, Duration::from_millis(300)).is_err() {
        return Ok(None);
    }
    Ok(Some(BridgeInfo {
        url: info.url,
        token: info.token,
        session_id: info.session_id,
        protocol_version: info.protocol_version,
    }))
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
        .ok_or_else(|| {
            "Не удалось определить папку AppData. Укажи каталог Minecraft вручную.".to_string()
        })?;

    Ok(root.join(".minecraft").to_string_lossy().into_owned())
}

fn is_stable_semver(value: &str) -> bool {
    let parts: Vec<&str> = value.split('.').collect();
    parts.len() == 3
        && parts.iter().all(|part| {
            !part.is_empty()
                && part.bytes().all(|byte| byte.is_ascii_digit())
                && (*part == "0" || !part.starts_with('0'))
        })
}

fn is_uranium_mod_filename(name: &str) -> bool {
    let normalized = name.to_ascii_lowercase();
    if normalized == "uranium-client.jar" {
        return true;
    }
    let Some(version) = normalized
        .strip_prefix("uranium-client-")
        .and_then(|value| value.strip_suffix(".jar"))
    else {
        return false;
    };
    is_stable_semver(version)
}

fn inspect_minecraft_directory_inner(
    minecraft_dir: &str,
) -> Result<MinecraftDirectoryStatus, String> {
    let root = PathBuf::from(minecraft_dir.trim());
    if root.as_os_str().is_empty() {
        return Err("Не указана папка Minecraft.".to_string());
    }
    if !root.exists() || !root.is_dir() {
        return Err(format!(
            "Папка Minecraft не найдена: {}",
            root.to_string_lossy()
        ));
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
            let entry =
                entry.map_err(|error| format!("Не удалось прочитать содержимое mods: {error}"))?;
            let file_type = entry
                .file_type()
                .map_err(|error| format!("Не удалось определить тип файла: {error}"))?;
            if !file_type.is_file() {
                continue;
            }
            if let Some(name) = entry.file_name().to_str() {
                if is_uranium_mod_filename(name) {
                    existing_mod_files.push(name.to_string());
                }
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

fn backup_root_directory() -> Result<PathBuf, String> {
    let root = std::env::var_os("LOCALAPPDATA")
        .map(PathBuf::from)
        .or_else(|| std::env::var_os("APPDATA").map(PathBuf::from))
        .ok_or_else(|| "Не удалось определить папку для резервных копий.".to_string())?;
    Ok(root.join("Uranium").join("Backups").join("ModInstaller"))
}

fn backup_directory() -> Result<PathBuf, String> {
    let timestamp = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_err(|_| "Системные часы вернули некорректное время.".to_string())?
        .as_nanos();
    Ok(backup_root_directory()?.join(timestamp.to_string()))
}

fn sha256_hex(bytes: &[u8]) -> String {
    Sha256::digest(bytes)
        .iter()
        .map(|byte| format!("{:02x}", byte))
        .collect::<String>()
}

fn write_backup_metadata(
    backup_dir: &Path,
    minecraft_dir: &str,
    files: &[String],
) -> Result<(), String> {
    let mut hashes = serde_json::Map::new();
    for name in files {
        let contents = fs::read(backup_dir.join(name))
            .map_err(|error| format!("Не удалось проверить резервный файл {name}: {error}"))?;
        hashes.insert(
            name.clone(),
            serde_json::Value::String(sha256_hex(&contents)),
        );
    }

    let canonical_minecraft_dir = PathBuf::from(minecraft_dir)
        .canonicalize()
        .map(|path| path.to_string_lossy().into_owned())
        .unwrap_or_else(|_| minecraft_dir.to_string());

    let metadata = serde_json::json!({
        "minecraftDir": canonical_minecraft_dir,
        "files": files,
        "sha256": hashes,
    });
    let encoded = serde_json::to_vec_pretty(&metadata)
        .map_err(|error| format!("Не удалось подготовить описание резервной копии: {error}"))?;
    fs::write(backup_dir.join("backup-info.json"), encoded)
        .map_err(|error| format!("Не удалось сохранить описание резервной копии: {error}"))
}

fn restore_backups(backup_dir: &Path, originals: &[PathBuf]) {
    for original in originals {
        if original.exists() {
            continue;
        }
        if let Some(name) = original.file_name() {
            let backup = backup_dir.join(name);
            if backup.is_file() {
                let _ = fs::copy(backup, original);
            }
        }
    }
}

fn running_java_processes() -> Result<Vec<String>, String> {
    #[cfg(windows)]
    {
        let system_root = std::env::var_os("SystemRoot")
            .map(PathBuf::from)
            .unwrap_or_else(|| PathBuf::from("C:\\Windows"));
        let tasklist = system_root.join("System32").join("tasklist.exe");
        let output = std::process::Command::new(tasklist)
            .args(["/FO", "CSV", "/NH"])
            .output()
            .map_err(|error| format!("Не удалось проверить запущенные Java-процессы: {error}"))?;

        if !output.status.success() {
            return Err(
                "Windows не смогла выполнить проверку запущенных процессов. Установка отменена."
                    .to_string(),
            );
        }

        let listing = String::from_utf8_lossy(&output.stdout);
        let mut matches = Vec::new();
        for line in listing.lines() {
            let image_name = line.split('"').nth(1).unwrap_or_default();
            if image_name.eq_ignore_ascii_case("java.exe")
                || image_name.eq_ignore_ascii_case("javaw.exe")
            {
                matches.push(image_name.to_string());
            }
        }
        Ok(matches)
    }

    #[cfg(not(windows))]
    {
        Ok(Vec::new())
    }
}

fn ensure_minecraft_closed() -> Result<(), String> {
    let processes = running_java_processes()?;
    if !processes.is_empty() {
        let count = processes.len();
        return Err(format!(
            "Обнаружено запущенных Java-процессов: {count} (java.exe/javaw.exe). Это может быть Minecraft. Закрой Minecraft и другие Java-приложения, затем повтори операцию."
        ));
    }
    Ok(())
}

fn validate_jar_archive(bytes: &[u8], expected_version: Option<&str>) -> Result<(), String> {
    const MAX_ARCHIVE_BYTES: u64 = 100 * 1024 * 1024;
    const MAX_TOTAL_UNCOMPRESSED: u64 = 256 * 1024 * 1024;
    const MAX_ENTRIES: usize = 10_000;
    const MAX_FABRIC_METADATA_BYTES: u64 = 256 * 1024;

    if bytes.is_empty() || bytes.len() as u64 > MAX_ARCHIVE_BYTES {
        return Err("JAR пуст или превышает безопасный лимит 100 МБ.".to_string());
    }

    let mut archive = zip::ZipArchive::new(Cursor::new(bytes))
        .map_err(|error| format!("JAR/ZIP имеет повреждённую структуру: {error}"))?;

    if archive.is_empty() || archive.len() > MAX_ENTRIES {
        return Err("JAR содержит недопустимое количество записей.".to_string());
    }
    if archive.has_duplicate_names() {
        return Err("JAR содержит повторяющиеся имена файлов. Установка отменена.".to_string());
    }
    if archive
        .has_overlapping_entries()
        .map_err(|error| format!("Не удалось проверить структуру JAR: {error}"))?
    {
        return Err("JAR содержит пересекающиеся ZIP-записи. Установка отменена.".to_string());
    }

    let mut total_uncompressed = 0u64;
    let mut fabric_metadata: Option<String> = None;

    for index in 0..archive.len() {
        let mut entry = archive
            .by_index(index)
            .map_err(|error| format!("Не удалось прочитать запись JAR: {error}"))?;
        if entry.is_dir() {
            continue;
        }

        let entry_name = entry
            .name()
            .map_err(|error| format!("В JAR обнаружено некорректное имя файла: {error}"))?
            .to_string();
        let entry_size = entry.size();
        total_uncompressed = total_uncompressed.saturating_add(entry_size);

        if total_uncompressed > MAX_TOTAL_UNCOMPRESSED {
            return Err("Распакованный размер JAR превышает безопасный лимит 256 МБ.".to_string());
        }

        if entry_name == "fabric.mod.json" {
            if entry_size > MAX_FABRIC_METADATA_BYTES {
                return Err("fabric.mod.json превышает лимит 256 КБ.".to_string());
            }
            if fabric_metadata.is_some() {
                return Err("JAR содержит несколько записей fabric.mod.json.".to_string());
            }

            let mut contents = String::new();
            entry.read_to_string(&mut contents).map_err(|error| {
                format!("fabric.mod.json повреждён или имеет неверную кодировку: {error}")
            })?;
            fabric_metadata = Some(contents);
        } else {
            std::io::copy(&mut entry, &mut std::io::sink())
                .map_err(|error| format!("Проверка содержимого JAR не пройдена: {error}"))?;
        }
    }

    let metadata_text = fabric_metadata
        .ok_or_else(|| "В JAR отсутствует fabric.mod.json. Установка отменена.".to_string())?;
    let metadata: serde_json::Value = serde_json::from_str(&metadata_text)
        .map_err(|error| format!("fabric.mod.json содержит некорректный JSON: {error}"))?;

    let mod_id = metadata.get("id").and_then(serde_json::Value::as_str);
    if mod_id != Some("uranium-client") {
        return Err("JAR содержит неожиданный mod ID. Ожидается uranium-client.".to_string());
    }

    if let Some(expected) = expected_version {
        let actual = metadata.get("version").and_then(serde_json::Value::as_str);
        if actual != Some(expected) {
            return Err(format!(
                "Версия внутри fabric.mod.json не совпадает с именем/манифестом. Ожидалась {expected}, получена {}.",
                actual.unwrap_or("<missing>")
            ));
        }
    }

    Ok(())
}

fn backup_source_minecraft_dir(backup_dir: &Path) -> Option<String> {
    let metadata_path = backup_dir.join("backup-info.json");
    let contents = fs::read_to_string(metadata_path).ok()?;
    let value: serde_json::Value = serde_json::from_str(&contents).ok()?;
    value
        .get("minecraftDir")?
        .as_str()
        .map(|text| text.to_string())
}

fn backup_expected_sha256(backup_dir: &Path, file_name: &str) -> Result<Option<String>, String> {
    let metadata_path = backup_dir.join("backup-info.json");
    if !metadata_path.exists() {
        return Ok(None);
    }

    let contents = fs::read_to_string(&metadata_path)
        .map_err(|error| format!("Не удалось прочитать описание резервной копии: {error}"))?;
    let value: serde_json::Value = serde_json::from_str(&contents)
        .map_err(|error| format!("Описание резервной копии повреждено: {error}"))?;
    let hashes = value
        .get("sha256")
        .and_then(serde_json::Value::as_object)
        .ok_or_else(|| "В описании резервной копии отсутствуют контрольные суммы.".to_string())?;
    let expected = hashes
        .get(file_name)
        .and_then(serde_json::Value::as_str)
        .ok_or_else(|| format!("Для резервного файла {file_name} отсутствует SHA-256."))?;

    if expected.len() != 64 || !expected.bytes().all(|byte| byte.is_ascii_hexdigit()) {
        return Err(format!(
            "Для резервного файла {file_name} указан некорректный SHA-256."
        ));
    }

    Ok(Some(expected.to_string()))
}

#[tauri::command]
fn list_mod_backups() -> Result<Vec<ModBackupInfo>, String> {
    let root = backup_root_directory()?;
    if !root.exists() {
        return Ok(Vec::new());
    }

    let root_canonical = root
        .canonicalize()
        .map_err(|error| format!("Не удалось открыть хранилище резервных копий: {error}"))?;
    let entries = fs::read_dir(&root_canonical)
        .map_err(|error| format!("Не удалось прочитать резервные копии: {error}"))?;
    let mut backups = Vec::new();

    for entry in entries {
        let entry = entry
            .map_err(|error| format!("Не удалось прочитать запись резервной копии: {error}"))?;
        let file_type = entry
            .file_type()
            .map_err(|error| format!("Не удалось определить тип резервной копии: {error}"))?;
        if !file_type.is_dir() {
            continue;
        }

        let backup_dir = entry
            .path()
            .canonicalize()
            .map_err(|error| format!("Не удалось проверить путь резервной копии: {error}"))?;
        if backup_dir.parent() != Some(root_canonical.as_path()) {
            continue;
        }

        let mut files = Vec::new();
        for backup_entry in fs::read_dir(&backup_dir)
            .map_err(|error| format!("Не удалось прочитать резервную копию: {error}"))?
        {
            let backup_entry = backup_entry
                .map_err(|error| format!("Не удалось прочитать файл резервной копии: {error}"))?;
            if !backup_entry
                .file_type()
                .map_err(|error| {
                    format!("Не удалось определить тип файла резервной копии: {error}")
                })?
                .is_file()
            {
                continue;
            }

            if let Some(name) = backup_entry.file_name().to_str() {
                if is_uranium_mod_filename(name) {
                    files.push(name.to_string());
                }
            }
        }

        if files.is_empty() {
            continue;
        }

        files.sort();
        let label = backup_dir
            .file_name()
            .and_then(|name| name.to_str())
            .unwrap_or("backup")
            .to_string();

        let created_value = label.parse::<u128>().ok();
        let created_at = created_value.map(|value| {
            let millis = if value > 1_000_000_000_000_000 {
                value / 1_000_000
            } else {
                value
            };
            millis.min(u64::MAX as u128) as u64
        });

        backups.push(ModBackupInfo {
            backup_dir: backup_dir.to_string_lossy().into_owned(),
            label,
            created_at,
            minecraft_dir: backup_source_minecraft_dir(&backup_dir),
            files,
        });
    }

    backups.sort_by(|left, right| right.label.cmp(&left.label));
    Ok(backups)
}

#[tauri::command]
fn restore_mod_backup(
    minecraft_dir: String,
    backup_dir: String,
) -> Result<ModRestoreResult, String> {
    ensure_minecraft_closed()?;

    let backup_root = backup_root_directory()?;
    let backup_root_canonical = backup_root
        .canonicalize()
        .map_err(|error| format!("Хранилище резервных копий не найдено: {error}"))?;
    let selected_backup = PathBuf::from(backup_dir.trim())
        .canonicalize()
        .map_err(|error| format!("Выбранная резервная копия не найдена: {error}"))?;

    if selected_backup.parent() != Some(backup_root_canonical.as_path())
        || !selected_backup.is_dir()
    {
        return Err(
            "Разрешено восстанавливать только резервные копии Uranium из штатного хранилища."
                .to_string(),
        );
    }

    let target_root = PathBuf::from(minecraft_dir.trim())
        .canonicalize()
        .map_err(|error| format!("Папка Minecraft не найдена: {error}"))?;
    let folder_status = inspect_minecraft_directory_inner(&minecraft_dir)?;
    if let Some(source_dir) = backup_source_minecraft_dir(&selected_backup) {
        let source_path = PathBuf::from(source_dir);
        let source_canonical = source_path.canonicalize().unwrap_or(source_path);
        let source_text = source_canonical.to_string_lossy().to_lowercase();
        let target_text = target_root.to_string_lossy().to_lowercase();
        if source_text != target_text {
            return Err(
                "Эта резервная копия создана для другой папки Minecraft. Выбери исходный каталог игры.".to_string(),
            );
        }
    }

    let mut backup_files: Vec<(String, Vec<u8>)> = Vec::new();
    let mut total_bytes: u64 = 0;
    for entry in fs::read_dir(&selected_backup)
        .map_err(|error| format!("Не удалось прочитать резервную копию: {error}"))?
    {
        let entry =
            entry.map_err(|error| format!("Не удалось прочитать файл резервной копии: {error}"))?;
        if !entry
            .file_type()
            .map_err(|error| format!("Не удалось определить тип файла резервной копии: {error}"))?
            .is_file()
        {
            continue;
        }

        let Some(name) = entry.file_name().to_str().map(|name| name.to_string()) else {
            continue;
        };
        if !is_uranium_mod_filename(&name) {
            continue;
        }

        let file_size = entry
            .metadata()
            .map_err(|error| format!("Не удалось получить размер резервной копии: {error}"))?
            .len();
        total_bytes = total_bytes.saturating_add(file_size);
        if file_size == 0 || total_bytes > 100 * 1024 * 1024 {
            return Err(
                "Размер резервной копии пуст или превышает безопасный лимит 100 МБ.".to_string(),
            );
        }

        let contents = fs::read(entry.path())
            .map_err(|error| format!("Не удалось прочитать резервный JAR {name}: {error}"))?;
        if let Some(expected_hash) = backup_expected_sha256(&selected_backup, &name)? {
            let actual_hash = sha256_hex(&contents);
            if !actual_hash.eq_ignore_ascii_case(&expected_hash) {
                return Err(format!(
                    "SHA-256 резервного файла {name} не совпадает. Восстановление отменено."
                ));
            }
        }
        let expected_version = name
            .strip_prefix("uranium-client-")
            .and_then(|value| value.strip_suffix(".jar"));
        validate_jar_archive(&contents, expected_version)?;
        backup_files.push((name, contents));
    }

    if backup_files.is_empty() {
        return Err("В выбранной резервной копии не найдено JAR-файлов Uranium.".to_string());
    }

    let mods_dir = PathBuf::from(&folder_status.mods_dir);
    fs::create_dir_all(&mods_dir)
        .map_err(|error| format!("Не удалось создать папку mods: {error}"))?;

    let nonce = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map_err(|_| "Системные часы вернули некорректное время.".to_string())?
        .as_nanos();
    let stage_dir = mods_dir.join(format!(".uranium-restore-stage-{nonce}"));
    fs::create_dir(&stage_dir)
        .map_err(|error| format!("Не удалось подготовить восстановление: {error}"))?;

    let restored_names: Vec<String> = backup_files.iter().map(|(name, _)| name.clone()).collect();
    for (name, contents) in &backup_files {
        if let Err(error) = fs::write(stage_dir.join(name), contents) {
            let _ = fs::remove_dir_all(&stage_dir);
            return Err(format!(
                "Не удалось подготовить восстановление файла {name}: {error}"
            ));
        }
    }

    let existing_paths: Vec<PathBuf> = folder_status
        .existing_mod_files
        .iter()
        .map(|name| mods_dir.join(name))
        .collect();
    let mut rollback_backup: Option<PathBuf> = None;

    if !existing_paths.is_empty() {
        let rollback_dir = match backup_directory() {
            Ok(path) => path,
            Err(error) => {
                let _ = fs::remove_dir_all(&stage_dir);
                return Err(error);
            }
        };

        if let Err(error) = fs::create_dir_all(&rollback_dir) {
            let _ = fs::remove_dir_all(&stage_dir);
            return Err(format!(
                "Не удалось создать страховочную копию текущей версии: {error}"
            ));
        }

        for original in &existing_paths {
            let Some(name) = original.file_name() else {
                let _ = fs::remove_dir_all(&rollback_dir);
                let _ = fs::remove_dir_all(&stage_dir);
                return Err("Не удалось определить имя текущего JAR-файла.".to_string());
            };

            if let Err(error) = fs::copy(original, rollback_dir.join(name)) {
                let _ = fs::remove_dir_all(&rollback_dir);
                let _ = fs::remove_dir_all(&stage_dir);
                return Err(format!(
                    "Не удалось сохранить текущую версию перед восстановлением: {error}"
                ));
            }
        }

        let current_names: Vec<String> = existing_paths
            .iter()
            .filter_map(|path| {
                path.file_name()
                    .and_then(|name| name.to_str())
                    .map(|name| name.to_string())
            })
            .collect();
        if let Err(error) =
            write_backup_metadata(&rollback_dir, &folder_status.minecraft_dir, &current_names)
        {
            let _ = fs::remove_dir_all(&rollback_dir);
            let _ = fs::remove_dir_all(&stage_dir);
            return Err(error);
        }

        rollback_backup = Some(rollback_dir);
    }

    for original in &existing_paths {
        if let Err(error) = fs::remove_file(original) {
            if let Some(rollback_dir) = &rollback_backup {
                restore_backups(rollback_dir, &existing_paths);
            }
            let _ = fs::remove_dir_all(&stage_dir);
            return Err(format!("Не удалось подготовить папку mods к восстановлению: {error}. Текущие файлы сохранены, где это возможно."));
        }
    }

    let mut installed_paths: Vec<PathBuf> = Vec::new();
    for name in &restored_names {
        let source = stage_dir.join(name);
        let destination = mods_dir.join(name);
        if let Err(error) = fs::rename(&source, &destination) {
            for installed in &installed_paths {
                let _ = fs::remove_file(installed);
            }
            if let Some(rollback_dir) = &rollback_backup {
                restore_backups(rollback_dir, &existing_paths);
            }
            let _ = fs::remove_dir_all(&stage_dir);
            return Err(format!("Не удалось восстановить {name}: {error}. Выполнен откат к предыдущим файлам, где это возможно."));
        }
        installed_paths.push(destination);
    }

    let _ = fs::remove_dir(&stage_dir);
    Ok(ModRestoreResult {
        minecraft_dir: folder_status.minecraft_dir,
        mods_dir: mods_dir.to_string_lossy().into_owned(),
        restored_files: restored_names,
        rollback_backup_dir: rollback_backup.map(|path| path.to_string_lossy().into_owned()),
    })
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
    if manifest.sha256.len() != 64 || !manifest.sha256.bytes().all(|byte| byte.is_ascii_hexdigit())
    {
        return Err("В манифесте указан некорректный SHA-256.".to_string());
    }
    let expected_download_url = format!(
        "https://github.com/Jijambae/Uranium-Client/releases/download/mod-v{0}/uranium-client-{0}.jar",
        manifest.version
    );
    if manifest.download_url != expected_download_url {
        return Err(
            "Ссылка должна вести на соответствующий официальный GitHub Release Uranium Client."
                .to_string(),
        );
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
        return Err(format!(
            "GitHub вернул HTTP {} при загрузке мода.",
            response.status()
        ));
    }
    let final_url = response.url();
    let allowed_final_host = matches!(
        final_url.host_str().unwrap_or_default(),
        "github.com" | "release-assets.githubusercontent.com" | "objects.githubusercontent.com"
    );
    if final_url.scheme() != "https" || !allowed_final_host {
        return Err(
            "GitHub перенаправил загрузку на неожиданный адрес. Установка отменена.".to_string(),
        );
    }
    if response
        .content_length()
        .is_some_and(|length| length > 100 * 1024 * 1024)
    {
        return Err("Размер файла превышает безопасный лимит 100 МБ.".to_string());
    }
    let downloaded = response
        .bytes()
        .await
        .map_err(|error| format!("Не удалось получить файл мода: {error}"))?;
    if downloaded.is_empty() || downloaded.len() as u64 > 100 * 1024 * 1024 {
        return Err("Загруженный файл пуст или превышает лимит 100 МБ.".to_string());
    }

    let actual_sha256 = Sha256::digest(&downloaded)
        .iter()
        .map(|byte| format!("{:02x}", byte))
        .collect::<String>();
    if !actual_sha256.eq_ignore_ascii_case(&manifest.sha256) {
        return Err(format!(
            "Проверка SHA-256 не пройдена. Ожидалось {}, получено {}. Файл не установлен.",
            manifest.sha256, actual_sha256
        ));
    }
    validate_jar_archive(&downloaded, Some(&manifest.version))?;
    ensure_minecraft_closed()?;

    let folder_status = inspect_minecraft_directory_inner(&minecraft_dir)?;
    let mods_dir = PathBuf::from(&folder_status.mods_dir);
    fs::create_dir_all(&mods_dir)
        .map_err(|error| format!("Не удалось создать папку mods: {error}"))?;
    let installed_name = format!("uranium-client-{}.jar", manifest.version);
    let installed_path = mods_dir.join(&installed_name);
    let temporary_path = mods_dir.join(format!(".{installed_name}.part"));
    if temporary_path.exists() {
        fs::remove_file(&temporary_path)
            .map_err(|error| format!("Не удалось очистить временный файл: {error}"))?;
    }
    if let Err(error) = fs::write(&temporary_path, &downloaded) {
        let _ = fs::remove_file(&temporary_path);
        return Err(format!("Не удалось сохранить временный JAR: {error}"));
    }

    let existing_paths: Vec<PathBuf> = folder_status
        .existing_mod_files
        .iter()
        .map(|name| mods_dir.join(name))
        .collect();
    let mut backup_path: Option<PathBuf> = None;
    if !existing_paths.is_empty() {
        let backup_dir = match backup_directory() {
            Ok(path) => path,
            Err(error) => {
                let _ = fs::remove_file(&temporary_path);
                return Err(error);
            }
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
                return Err(format!(
                    "Не удалось создать резервную копию {}: {error}",
                    name.to_string_lossy()
                ));
            }
        }
        let backup_names: Vec<String> = existing_paths
            .iter()
            .filter_map(|path| {
                path.file_name()
                    .and_then(|name| name.to_str())
                    .map(|name| name.to_string())
            })
            .collect();
        if let Err(error) =
            write_backup_metadata(&backup_dir, &folder_status.minecraft_dir, &backup_names)
        {
            let _ = fs::remove_dir_all(&backup_dir);
            let _ = fs::remove_file(&temporary_path);
            return Err(error);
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
        if let Some(backup_dir) = &backup_path {
            restore_backups(backup_dir, &existing_paths);
        }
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
        .plugin(tauri_plugin_autostart::init(
            tauri_plugin_autostart::MacosLauncher::LaunchAgent,
            Some(vec!["--background"]),
        ))
        .plugin(tauri_plugin_notification::init())
        .plugin(tauri_plugin_updater::Builder::new().build())
        .plugin(tauri_plugin_process::init())
        .setup(|app| {
            use tauri::menu::{Menu, MenuItem, PredefinedMenuItem};
            use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
            let show =
                MenuItem::with_id(app, "show", "Открыть Uranium Control", true, None::<&str>)?;
            let hide = MenuItem::with_id(app, "hide", "Свернуть в трей", true, None::<&str>)?;
            let separator = PredefinedMenuItem::separator(app)?;
            let quit = MenuItem::with_id(app, "quit", "Выход", true, None::<&str>)?;
            let menu = Menu::with_items(app, &[&show, &hide, &separator, &quit])?;
            let mut tray = TrayIconBuilder::with_id("uranium-tray")
                .menu(&menu)
                .tooltip("Uranium Control")
                .show_menu_on_left_click(false);
            if let Some(icon) = app.default_window_icon() {
                tray = tray.icon(icon.clone());
            }
            tray.on_menu_event(|app, event| match event.id().as_ref() {
                "show" => {
                    if let Some(window) = app.get_webview_window("main") {
                        let _ = window.unminimize();
                        let _ = window.show();
                        let _ = window.set_focus();
                    }
                }
                "hide" => {
                    if let Some(window) = app.get_webview_window("main") {
                        let _ = window.hide();
                    }
                }
                "quit" => app.exit(0),
                _ => {}
            })
            .on_tray_icon_event(|tray, event| {
                if let TrayIconEvent::Click {
                    button: MouseButton::Left,
                    button_state: MouseButtonState::Up,
                    ..
                } = event
                {
                    let app = tray.app_handle();
                    if let Some(window) = app.get_webview_window("main") {
                        let _ = window.unminimize();
                        let _ = window.show();
                        let _ = window.set_focus();
                    }
                }
            })
            .build(app)?;
            if std::env::args().any(|arg| arg == "--background") {
                if let Some(window) = app.get_webview_window("main") {
                    let _ = window.hide();
                }
            }
            Ok(())
        })
        .on_window_event(|window, event| {
            if let WindowEvent::CloseRequested { api, .. } = event {
                let should_hide = window
                    .app_handle()
                    .state::<CloseToTray>()
                    .0
                    .lock()
                    .map(|v| *v)
                    .unwrap_or(true);
                if should_hide {
                    api.prevent_close();
                    let _ = window.hide();
                }
            }
        })
        .invoke_handler(tauri::generate_handler![
            discover_minecraft_bridge,
            set_close_to_tray,
            set_tray_status,
            set_autostart,
            get_autostart,
            get_default_minecraft_dir,
            inspect_minecraft_directory,
            install_minecraft_mod,
            list_mod_backups,
            restore_mod_backup
        ])
        .run(tauri::generate_context!())
        .expect("error while running Uranium Control");
}
