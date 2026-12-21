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
