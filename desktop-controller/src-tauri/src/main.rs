#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use serde::{Deserialize, Serialize};
use std::{fs, net::{SocketAddr, TcpStream}, path::PathBuf, sync::Mutex, time::Duration};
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
        .invoke_handler(tauri::generate_handler![discover_minecraft_bridge, set_close_to_tray, set_tray_status, set_autostart, get_autostart])
        .run(tauri::generate_context!())
        .expect("error while running Uranium Control");
}
