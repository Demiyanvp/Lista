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

## Release: Lista v1.6.2-pdf-ocr

Готовый APK со всеми исправлениями и функциями — в [`releases/1.6.2/`](releases/1.6.2/)
(6 частей по ≤20 МБ + `SHA256SUMS`; сборка `cat part-* > apk`).

Что сделано в этой версии:

- **PDF со встроенным текстом** → текстовый режим (чтение/поиск/озвучка).
- **PDF-сканы** → офлайн-OCR **PP-OCRv5 Mobile** (кириллица; PP-OCRv6 кириллицу
  не поддерживает, поэтому v5 — корректный выбор), с откатом на постраничный
  режим при недоступности распознавания.
- **Починен импорт резервной копии** — в декомпилированном `applyManifest`
  была потеряна ветка вставки новых книг (`upsertBook` оказывался только в
  ветке существующих книг, новые лишь «обновлялись» несуществующей строкой).
  Метод переписан; покрыт тестами (ZIP и JSON круговорот).
- **OCR не блокирует открытие PDF** — все исключения/ошибки распознавания
  гасятся, работает откат на image-режим.
- **Постоянная подпись** (`app/keystore/lista-debug.keystore`, CN=Lista
  Rebuild): раньше каждый CI-ран получал свежий случайный debug-ключ, и
  установить поверх нельзя было в принципе. Теперь все сборки совместимы
  между собой; с предыдущими случайными подписями — одно удаление перед
  первой установкой (системное ограничение Android).

Тесты (`gradle :app:testDebugUnitTest`, Robolectric): 5/5 —
бэкап ZIP/JSON (экспорт → удаление → импорт), PDF с текстом → рефлоу-главы
с русским текстом, скан → fallback, отсутствующий файл → аккуратная ошибка.

Подпись APK: SHA-256 сертификата `eee8ecc4432da51f1e5e606c3a19883199637740a06699e5c728d4d72e4ac72e`.
Сборка этой версии: versionCode 11, versionName `1.6.2-pdf-ocr`, arm64-v8a.
