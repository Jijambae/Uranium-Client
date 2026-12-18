# Uranium Control — Desktop Controller

Отдельное Windows-приложение на Tauri 2 + React + TypeScript для управления Fabric-клиентом Uranium.

## Требования для Windows

- Node.js LTS (20 или новее)
- Rust stable через rustup
- Microsoft C++ Build Tools (MSVC)
- WebView2 Runtime

## Установка и запуск

Открой PowerShell в папке `desktop-controller`:

```powershell
npm install
npm run tauri dev
```

Для production-сборки установщика:

```powershell
npm run tauri build
```

Установщики появятся в `src-tauri/target/release/bundle/`.

## Установка как обычной Windows-программы (Stage23)

Для создания установщика открой PowerShell в `desktop-controller` и выполни:

```powershell
npm install
npm run tauri build
```

Tauri соберёт production-приложение и установщики. Ищи их в:

```text
src-tauri\target\release\bundle\nsis\
src-tauri\target\release\bundle\msi\
```

- `.exe` из папки `nsis` — рекомендуемый установщик для обычной установки.
- `.msi` из папки `msi` — альтернативный пакет Windows Installer.

По умолчанию NSIS настроен на установку для текущего пользователя Windows, поэтому права администратора обычно не требуются. Установщик создаёт запись удаления в Windows. Ярлыки и параметры установки управляются Tauri/NSIS.

После установки запускай **Uranium Control** через меню «Пуск» или созданный установщиком ярлык. Для подключения Minecraft должен быть запущен с модом Uranium. Сам Minecraft продолжает запускаться привычным лаунчером.

При обновлении устанавливай новую версию поверх предыдущей. Не удаляй `%LOCALAPPDATA%\Uranium`, пока нужна текущая конфигурация обнаружения/сессии. Файл `bridge.json` является временным дескриптором работающей игровой сессии, а не пользовательским профилем.

### Разработка

Для запуска dev-версии по-прежнему используй `npm run tauri dev`. Production-установщик создаётся только командой `npm run tauri build`.

## Подключение (Stage21–22)

1. Запусти Minecraft через привычный лаунчер с установленным Fabric-модом Uranium.
2. Запусти Uranium Control.
3. Приложение автоматически обнаружит локальный мост и выполнит авторизацию.
4. Если игра ещё не запущена, приложение продолжит поиск; кнопку «Повторить поиск Minecraft» можно использовать для немедленной проверки.

Ручной ввод WebSocket URL и токена больше не требуется. Токен генерируется заново при каждом запуске Minecraft, передаётся через временный discovery descriptor в `%LOCALAPPDATA%/Uranium/bridge.json`, используется только для текущего соединения и не сохраняется в `localStorage`.

## Безопасность

- WebSocket слушает только `127.0.0.1:8765`.
- Используется случайный 256-битный токен на одну игровую сессию.
- Старый постоянный `control-token.txt` больше не используется и удаляется при запуске моста, если это возможно.
- Discovery descriptor создаётся атомарно; права файла ограничиваются текущим владельцем ОС там, где платформа это поддерживает.
- Desktop Controller проверяет версию протокола, loopback URL, порт и формат токена до подключения.
- Пять неудачных попыток авторизации в течение минуты приводят к временному блокированию новых соединений на 60 секунд.
- Токен находится в памяти приложения только на время активной сессии. Не публикуй `%LOCALAPPDATA%/Uranium/bridge.json`, пока Minecraft запущен.

## Возможности

- список модулей, фильтры категорий и поиск;
- включение/выключение модулей;
- динамическая загрузка и изменение настроек;
- Xray block picker;
- Keybind Editor;
- синхронизация по WebSocket-событиям;
- журнал событий;
- автоматическое обнаружение, подключение и повторное подключение.

## Важное ограничение

Автоматическая авторизация защищает локальный канал от случайного доступа и посторонних локальных клиентов, но не является защитой от вредоносной программы, уже запущенной от имени того же пользователя Windows, или от администратора.

## Stage 24 — Background & Connection Monitor

Stage 24 adds the system tray menu, close-to-tray behavior, optional Windows autostart (disabled by default), authenticated five-second heartbeat, reconnect backoff, connection diagnostics, and configurable Windows/in-app notifications. See `../docs/STAGE24_BACKGROUND_CONNECTION_MONITOR.md` for details.
