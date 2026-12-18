# Stage18 — Desktop Application Foundation

Добавлен отдельный проект `desktop-controller` на Tauri 2 + React + TypeScript. Он напрямую подключается к локальному WebSocket API Stage17, не меняя Fabric-мод.

## Реализовано
- WebSocket-подключение к `127.0.0.1:8765` и авторизация токеном.
- Запрос состояния и отображение 16 модулей.
- Фильтры категорий, поиск, переключение модулей.
- Загрузка настроек выбранного модуля и UI для boolean/number/mode/color/multiselect/string.
- Keybind отображается read-only, поскольку протокол Stage17 не содержит отдельного механизма записи keybind кроме `set_setting`; UI пока не предоставляет изменение.
- Обработка `MODULE_ENABLED_CHANGED` и `SETTING_VALUE_CHANGED`.
- Журнал событий и статус соединения.

## Запуск в Windows
См. `desktop-controller/README.md`. Кратко: открыть PowerShell в `desktop-controller`, выполнить `npm install`, затем `npm run tauri dev`. Для установщика — `npm run tauri build`.

## Ограничения
- Сборка Tauri не запускалась в среде подготовки архива. Проверить на Windows с установленными Node.js, Rust/MSVC и WebView2.
- Значение Color протоколом передаётся как signed integer; редактор сейчас меняет RGB-компоненты и не сохраняет отдельное управление alpha.
- Списки Mode/MultiSelect зависят от `options` в ответе Stage17.
- Токен хранится в localStorage приложения; в следующем hardening-этапе желательно перенести секрет в безопасное системное хранилище.
