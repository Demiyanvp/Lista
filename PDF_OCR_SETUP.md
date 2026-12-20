# PDF text extraction and PP-OCRv5 Mobile

The uploaded repository contains decompiled Java/WebView sources (`lista-code.zip`) and split APK binary data, rather than the original Android Studio project. The app sources are reconstructed in `code/`; this branch now includes a minimal Gradle app module and GitHub Actions workflow to assemble a debug APK. The PDF integration is implemented in `PdfTextReader`, `PpOcrV5Mobile`, `PdfHandler`, `BookEngine`, and `MainActivity`.

## Runtime behavior

1. For each PDF, `PdfTextReader` extracts selectable/embedded text page by page with PDFBox-Android.
2. A page with fewer than 24 meaningful characters is considered image-only and is sent through PP-OCRv5 Mobile if its model files are installed.
3. Extracted and recognized page text becomes normal reflow chapters, so existing search, progress, and TTS controls work without adding a second speech pipeline.
4. If there is no text and no installed OCR model, the existing rendered-PDF viewer remains the fallback. OCR errors do not prevent opening the PDF.

## Build integration

A minimal app module is included. Java 17 and Android SDK platform/build-tools 35 are needed for a local build:

```sh
bash scripts/prepare-android-build.sh
gradle --no-daemon :app:assembleDebug
```

The prepare script reassembles the checked-in binary parts, validates the ZIP, and restores the existing Web/TTS assets, icons, and arm64 ONNX Runtime library into the app module. It does not commit or retain the generated copies. PDFBox-Android is declared in `app/build.gradle`; `PpOcrV5Mobile` uses the ONNX Runtime Java classes reconstructed from the supplied code.

A GitHub Actions workflow (`.github/workflows/android-apk.yml`) runs on pushes to this branch and can also be started with **Actions → Android APK → Run workflow**. It uploads `lista-debug-apk` as a downloadable artifact for 30 days. This sandbox has no JDK, Gradle, or Android SDK, so I could validate the asset preparation and archive but cannot run the Android compile locally; the first Actions run is the build verification.

## PP-OCRv5 Mobile model files

This repository does not contain PaddleOCR weights or the character dictionary, so scanned PDFs cannot be OCR'd until the **official PP-OCRv5 mobile detection and recognition ONNX models** plus their matching dictionary are added. Do not substitute a dictionary from another recognizer: CTC character indices must match the recognizer exactly.

Place these three files in the Android app's assets directory before packaging:

```
app/src/main/assets/ocr/ppocrv5_mobile/det.onnx
app/src/main/assets/ocr/ppocrv5_mobile/rec.onnx
app/src/main/assets/ocr/ppocrv5_mobile/ppocrv5_mobile_dict.txt
```

`PpOcrV5Mobile.installBundledModels()` copies these to the app-private `files/ocr/ppocrv5_mobile/` directory on startup. Keep the model license/notice supplied by PaddleOCR with the redistributed model files. If the model archive uses different filenames, rename it to the names above and verify its input/output tensor shapes before release.

The adapter uses RGB NCHW normalized to [-1, 1], a DB-threshold connected-component detector post-process, and CTC greedy decoding. It is a baseline PP-OCRv5 Mobile integration, not a replacement for PaddleOCR's full polygon/unclip/angle-classifier post-processing. Test on representative Russian PDFs (small fonts, skew, columns, tables) and tune thresholds/line ordering before a production release. Current PDF text extraction is automatic; OCR remains automatic when model assets are present.

## Limitations of this checkout

The Gradle module is a reconstruction around JADX output, not the original source project, and has not yet been compiled. The first Actions build may expose additional decompiler/build issues that need adjustment. The supplied binary parts include Silero TTS data and the arm64 ONNX Runtime, but do **not** include PaddleOCR model weights. As checked in, the APK can extract embedded PDF text, but scanned-PDF OCR will stay unavailable until the three matching model files are added under `app/src/main/assets/ocr/ppocrv5_mobile/` and the APK is rebuilt.
