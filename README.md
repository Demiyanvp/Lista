# Lista (reconstructed source drop)

This checkout contains split APK binary data and decompiled application sources, rather than the original Android Studio project. A minimal Gradle app module and GitHub Actions build workflow are included on this branch.

## Reconstructing the supplied files

```sh
unzip -q lista-code.zip -d code
cat lista-binaries.zip.part-* > /tmp/lista-binaries.zip
unzip -t /tmp/lista-binaries.zip
unzip -q /tmp/lista-binaries.zip -d /tmp/lista-binaries
```

The source archive is already unpacked under `code/`.

To reconstruct the **original v1.6.0 APK** from its checked-in binary parts locally, run:

```sh
bash scripts/reassemble-original-apk.sh
```

The script saves the reassembled APK payload as `Lista-v1.6.0-original.apk`. The split parts do not contain the original v2/v3 signing block or private signing key, so this payload must be signed before installation. GitHub Actions has a **Reassemble original APK** workflow that reassembles it, aligns it, signs it with a temporary debug key, and uploads `Lista-v1.6.0-repacked-debug.apk` as an artifact. This is the original v1.6.0 app payload, not a newly compiled build, so it does not include the PDF/OCR source changes. Because it has a different debug signature, it cannot update the official signed install; back up app data before uninstalling an existing copy.

The separate **Android APK** workflow tries to compile the reconstructed/decompiled source and uploads a debug APK only if compilation succeeds. It includes added PDF text extraction and bundled PP-OCRv5 Mobile Cyrillic OCR weights; check the Actions run before treating a compiled APK as available. See [`PDF_OCR_SETUP.md`](PDF_OCR_SETUP.md) for build caveats, model provenance, and OCR limitations. A self-built/debug-signed APK cannot update the official install without its original signing key.

## Integrity check and part assembly

`SHA256SUMS` contains SHA-256 digests for every split part, for the assembled `lista-binaries.zip`, for `lista-code.zip`, and for the original `Lista-v1.6.0-Neural.apk` (provenance; the APK itself is not stored in the repo). Verify the parts and reassemble:

```sh
sha256sum -c SHA256SUMS --ignore-missing   # verify the checked-in parts
bash assemble.sh                            # cat parts -> lista-binaries.zip -> binaries/
```

On Windows (PowerShell): `powershell -ExecutionPolicy Bypass -File assemble.ps1`.

## Release: Lista v1.6.5-pdf-tts

Готовый APK — в [`releases/1.6.5/`](releases/1.6.5/): RAR-тома
`Lista-v1.6.5-pdf-tts.apk.part1.rar` … (по ≤20 МБ) + `SHA256SUMS`,
собираются приложением RAR прямо на телефоне (открыть `part1.rar` → «Извлечь»).

Что сделано в этой версии (поверх v1.6.4):

- **Распознавание по выбору с оценкой времени**: при открытии PDF-скана
  диалог показывает, сколько страниц без текста и сколько займёт
  распознавание (≈3 с/стр.), с кнопками «Распознать / Не сейчас / Больше не
  спрашивать». Режим в настройках: спрашивать / распознавать всегда / не
  распознавать (`ocrMode`).
- **Текстовая расшифровка сохраняется** рядом с книгой (JSON в
  `filesDir/transcripts/`): повторное открытие мгновенно читает готовый
  текст, OCR не выполняется заново. Удаление расшифровки — отдельным
  действием из карточки книги («Текст PDF»); сам PDF не затрагивается.
- **Озвучка PDF-книг (кнопка «Вслух»)**: страница читается построчно из
  расшифровки; постраничное листание вручную отключать не нужно — конец
  страницы сам переходит к следующей.
- **Подсветка строк поверх страницы**: во время озвучки читаемая строка
  подсвечивается прямо на изображении PDF (координаты из распознавания /
  встроенного текста). Включается/выключается переключателем
  «Плавно листать за диктором при озвучке» в настройках чтения; без него
  страница остаётся неподвижной для свободного осмотра.

Тесты (Robolectric): **14/14** — прежние 9 (бэкап, импорт форматов,
фоновое извлечение PDF, маршрутизация всех 46 действий моста) + 5 новых
(круговой цикл расшифровки, сериализация строк-боксов, getTranscriptInfo /
getPdfPageText / deleteTranscript, ошибки отсутствующей книги, полный
конвейер extract→assemble→transcript).

Сборка этой версии: versionCode 14, versionName `1.6.5-pdf-tts`, arm64-v8a.

## Release: Lista v1.6.4-pdf-ocr

Готовый APK — в [`releases/1.6.4/`](releases/1.6.4/): RAR-тома
`Lista-v1.6.4-pdf-ocr.apk.part1.rar` … `part6.rar` (по ≤20 МБ) + `SHA256SUMS`.
Тома собираются **приложением RAR прямо на телефоне** (открыть `part1.rar` →
«Извлечь»); на компьютере — тем же RAR/7-Zip.

Что сделано в этой версии:

- **PDF открывается как PDF** — сразу постраничный режим, документ не
  подменяется текстовым представлением. Извлечение встроенного текста (и
  OCR сканов, PP-OCRv5 Mobile) идёт **в фоне** и готовит текст для поиска —
  без задержки открытия.
- **Устранена «вечная загрузка»**: открытие больше не ждёт извлечения
  текста/OCR; у PDF-движка — тайм-аут ожидания (вместо вечного зависания
  теперь понятная ошибка); импорт выполняется в двух потоках.
- **Диагностика пишет реальные тексты ошибок** (`js_error`, `bridge_*`,
  `import_failed`) — экспорт журнала из приложения стал информативным.
- Починен импорт резервной копии (переписанный `applyManifest`); постоянная
  подпись — установка обновлением поверх предыдущих сборок.

Тесты (`gradle :app:testDebugUnitTest`, Robolectric): **9/9** —
бэкап ZIP/JSON; импорт+открытие TXT/PDF/EPUB/FB2/DOCX; открытие PDF < 10 с
и нахождение извлечённого текста поиском; маршрутизация всех 42 действий
JavaScript-моста.

Подпись APK: SHA-256 сертификата `eee8ecc4432da51f1e5e606c3a19883199637740a06699e5c728d4d72e4ac72e`.
Сборка этой версии: versionCode 13, versionName `1.6.4-pdf-ocr`, arm64-v8a.
(Предыдущие: v1.6.2 — [`releases/1.6.2/`](releases/1.6.2/), cat-сборка.)
