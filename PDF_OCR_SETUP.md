# PDF text extraction and PP-OCRv5 Mobile OCR

This checkout contains reconstructed/decompiled Android sources rather than the
original Android Studio project. It now includes a minimal Gradle app module and
an Actions workflow, but a locally installable APK is not claimed until the
Android build succeeds. See the repository README for signing constraints: an
APK signed with a new/debug key cannot update the official signed application.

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

## Android build

The app module declares PDFBox-Android and relies on the ONNX Runtime Java/JNI
library restored by `scripts/prepare-android-build.sh` from the supplied binary
parts. A local build requires Java 17, Gradle 8.9, and Android SDK platform and
build-tools 35:

```sh
bash scripts/prepare-android-build.sh
gradle --no-daemon :app:assembleDebug
```

The `.github/workflows/android-apk.yml` workflow builds a debug APK on push or
manual dispatch and uploads it as `lista-debug-apk` for 30 days, if compilation
succeeds. This reconstructed/decompiled source tree has known Java build risks;
workflow configuration is not proof of a successful compile. Check the Actions
run before treating the APK as built or installable.

## OCR implementation notes and limitations

The Android adapter uses ONNX Runtime with RGB NCHW `[-1,1]` preprocessing, a
DB probability-map connected-component detector pass, and CTC greedy decoding.
It is intentionally a compact baseline: it does not include PaddleOCR's full
polygon scoring, unclip, perspective rectification, angle classifier, or
advanced multi-column reading order. PDFs with rotated pages, tiny text,
columns, tables, handwriting, or unusual fonts may produce incomplete or
misordered output. Validate on representative documents before relying on it.

The OCR work does not alter package signing keys. Because the original private
signing key is not present in this source/binary archive, a self-built or
GitHub Actions debug-signed APK cannot update an existing official installation.
