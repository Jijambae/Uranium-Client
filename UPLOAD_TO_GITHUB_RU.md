# Загрузка Stage25 в GitHub через браузер

1. Открой https://github.com/Jijambae/Uranium-Client
2. Нажми **Add file → Upload files**.
3. Распакуй архив `Uranium_Stage25_GitHub_Upload.zip` на компьютере.
4. Перетащи в окно GitHub содержимое распакованной папки, а не сам ZIP.
5. Проверь, что GitHub показывает правильную структуру: `README.md`, `docs/`, `updates/`.
6. Внизу страницы в поле commit message укажи `Add Stage25 update repository metadata`.
7. Выбери **Commit directly to the main branch** и нажми **Commit changes**.

Не загружай сюда полный проектный ZIP. Это отдельный пакет метаданных репозитория обновлений.

Файлы `updates/stable/desktop.json` и `updates/stable/mod.json` пока не создаются: для них сначала нужны реальные опубликованные installer/JAR и их SHA-256.
