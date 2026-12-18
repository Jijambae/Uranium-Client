# Uranium Stage25.1 — загрузка исправлений

В архиве находятся три файла с путями относительно корня репозитория:

1. `desktop-controller/src/updateService.ts`
2. `.github/workflows/build.yml`
3. `docs/STAGE25_1_UPDATE_CORE.md`

Загружай их в репозиторий `Jijambae/Uranium-Client` через **Add file → Upload files**.
При загрузке сохраняй исходные пути. Файлы с теми же путями заменят текущие версии; старые версии останутся в истории Git.

Для `.github/workflows/build.yml`:
- В Проводнике включи **Вид → Скрытые элементы**.
- Перейди в корень распакованного архива.
- Перетащи папку `.github` целиком в GitHub Upload files.
- Проверь перед коммитом, что путь отображается как `.github/workflows/build.yml`, а не `workflows/build.yml`.

После загрузки создай коммит:
`Stage25.1: stabilize independent update checks and add desktop CI`

Не загружай сам ZIP в репозиторий.
