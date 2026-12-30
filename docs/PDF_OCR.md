# PDF, извлечение текста и PP-OCRv5 Mobile OCR

Этот документ описывает обработку PDF и офлайн OCR в «Листе». Все модели и нативные
библиотеки включены в репозиторий; сборка выполняется напрямую через Gradle (см. README).

## PDF behavior

- `PdfTextReader` extracts the PDF's selectable text page by page with
  PDFBox-Android. This works without OCR and preserves text already embedded in
  ordinary digital PDFs.
- Pages with fewer than 24 letters or digits are treated as likely scans. For
  those pages, the bundled OCR models render the PDF page and attempt recognition.
- Text pages and recognized scan pages become regular reflow chapters and use
  the app's existing search, progress, and TTS paths. If neither extraction nor
  OCR yields text, the existing rendered-page PDF viewer remains the fallback.
- OCR is offline. The models are copied from the APK assets to the app-private
  files directory on first use; no network access or model download at runtime
  is needed.

## Bundled model assets

`app/src/main/assets/ocr/ppocrv5_mobile/` contains:

```
det.onnx                       PP-OCRv5 Mobile text detector (4.6 MB)
rec.onnx                       PP-OCRv5 Mobile Cyrillic recognizer (7.8 MB)
ppocrv5_mobile_dict.txt        matching Cyrillic CTC dictionary
NOTICE.txt                    pinned source revision, hashes, attribution
LICENSE-Apache-2.0.txt        Apache 2.0 license text
```

The recognizer's output has 852 classes; the dictionary's 850 characters map
its non-blank/non-space classes. The dictionary was checked against the
character metadata embedded in this exact recognizer. Do not substitute a
recognizer or dictionary independently. Source revision and file checksums are
recorded in the adjacent `NOTICE.txt`.

## Сборка

Модуль использует `com.tom-roush:pdfbox-android:2.0.27.0` и ONNX Runtime из
`app/src/main/jniLibs/arm64-v8a/`. Для сборки нужны JDK 17, Gradle 8.9, Android SDK
platform 35 и build-tools 35.0.0:

```sh
gradle --no-daemon :app:assembleRelease
```

Workflow `.github/workflows/android-apk.yml` запускает тесты, собирает APK и
публикует его в GitHub Releases.

## OCR implementation notes and limitations

The Android adapter uses ONNX Runtime with RGB NCHW `[-1,1]` preprocessing, a
DB probability-map connected-component detector pass, and CTC greedy decoding.
It is intentionally a compact baseline: it does not include PaddleOCR's full
polygon scoring, unclip, perspective rectification, angle classifier, or
advanced multi-column reading order. PDFs with rotated pages, tiny text,
columns, tables, handwriting, or unusual fonts may produce incomplete or
misordered output. Validate on representative documents before relying on it.

Подпись не изменяется: сборки подписываются постоянным ключом из
`app/keystore/lista-debug.keystore` и устанавливаются обновлением поверх предыдущих
версий.

## Режимы и ограничения интерфейса

- PDF открывается постранично сразу; извлечение встроенного текста и OCR идут в фоне, не блокируя чтение.
- Для сканов доступен диалог с оценкой времени (≈3 с/страницу) и режим `ocrMode`: спрашивать / распознавать всегда / не распознавать.
- Расшифровка сохраняется в `filesDir/transcripts/` и переиспользуется; удаление выполняется из карточки книги («Текст PDF»), сам PDF не затрагивается.
- Во время озвучки читаемая строка подсвечивается поверх страницы; прозрачность настраивается ползунком 0–100% с живым примером.
