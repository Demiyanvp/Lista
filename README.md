# Lista (reconstructed source drop)

This checkout contains split APK binary data and decompiled application sources, rather than the original Android Studio project. A minimal Gradle app module and GitHub Actions build workflow are included on this branch.

## Reconstructing the supplied files

```sh
unzip -q lista-code.zip -d code
cat lista-binaries.zip.part-* > /tmp/lista-binaries.zip
unzip -t /tmp/lista-binaries.zip
unzip -q /tmp/lista-binaries.zip -d /tmp/lista-binaries
```

The source archive is already unpacked under `code/`. The build script restores the 80+ MB binary assets from the tracked parts before compiling. A debug APK is uploaded by the **Android APK** GitHub Actions workflow after a successful run. See [`PDF_OCR_SETUP.md`](PDF_OCR_SETUP.md) for local/online build steps and OCR setup. OCR model weights are not present in the supplied parts and must be added separately before scanned PDFs can be recognized.
