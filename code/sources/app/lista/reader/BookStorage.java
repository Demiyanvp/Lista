package app.lista.reader;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class BookStorage {
    private static final int MAX_COVER_DIM = 520;
    private static final int MAX_SCAN_DEPTH = 4;
    private static final int MAX_SCAN_FILES = 400;
    private static final int SCAN_THUMB_MAX_H = 300;
    private static final int SCAN_THUMB_WIDTH = 200;
    private final File booksDir;
    private final File cacheBooksDir;
    private final Context context;
    private final File coversDir;
    private final ListaDb db;
    private final Object scanPdfLock = new Object();

    public static class UriMeta {
        public String fileName;
        public long fileSize;
        public String mimeType;
    }

    public BookStorage(Context context, ListaDb listaDb) {
        Context applicationContext = context.getApplicationContext();
        this.context = applicationContext;
        this.db = listaDb;
        File file = new File(applicationContext.getFilesDir(), "books");
        this.booksDir = file;
        File file2 = new File(applicationContext.getFilesDir(), "covers");
        this.coversDir = file2;
        File file3 = new File(applicationContext.getCacheDir(), "book_temp");
        this.cacheBooksDir = file3;
        file.mkdirs();
        file2.mkdirs();
        file3.mkdirs();
    }

    public File getBooksDir() {
        return this.booksDir;
    }

    public File getCoversDir() {
        return this.coversDir;
    }

    public File getTranscriptsDir() {
        return TranscriptStore.dirFor(this.context.getFilesDir());
    }

    public File getTranscriptFile(String bookId) {
        return TranscriptStore.fileFor(this.context.getFilesDir(), bookId);
    }

    public File getCoverFile(String str) {
        JSONObject bookJson = this.db.getBookJson(str);
        if (bookJson == null) {
            return null;
        }
        String optString = bookJson.optString("coverPath", "");
        if (optString.isEmpty()) {
            return null;
        }
        File file = new File(this.coversDir, optString);
        if (file.exists()) {
            return file;
        }
        return null;
    }

    public String saveCoverBytes(String str, byte[] bArr) {
        if (bArr != null && bArr.length >= 32) {
            try {
                BitmapFactory.Options options = new BitmapFactory.Options();
                int i = 1;
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bArr, 0, bArr.length, options);
                if (options.outWidth > 0 && options.outHeight > 0) {
                    while (Math.max(options.outWidth, options.outHeight) / i > 1040) {
                        i *= 2;
                    }
                    BitmapFactory.Options options2 = new BitmapFactory.Options();
                    options2.inSampleSize = i;
                    Bitmap decodeByteArray = BitmapFactory.decodeByteArray(bArr, 0, bArr.length, options2);
                    return decodeByteArray == null ? "" : saveCoverBitmap(str, decodeByteArray);
                }
            } catch (Throwable unused) {
            }
        }
        return "";
    }

    public String saveCoverBitmap(String str, Bitmap bitmap) {
        Bitmap bitmap2;
        if (bitmap == null) {
            return "";
        }
        try {
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            int max = Math.max(width, height);
            if (max > MAX_COVER_DIM) {
                float f = 520.0f / max;
                bitmap2 = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(width * f)), Math.max(1, Math.round(height * f)), true);
            } else {
                bitmap2 = bitmap;
            }
        } catch (Throwable unused) {
            bitmap2 = bitmap;
        }
        try {
            String str2 = str + ".jpg";
            FileOutputStream fileOutputStream = new FileOutputStream(new File(this.coversDir, str2));
            try {
                bitmap2.compress(Bitmap.CompressFormat.JPEG, 86, fileOutputStream);
                if (bitmap2 != bitmap && bitmap2 != null) {
                    bitmap2.recycle();
                }
                bitmap.recycle();
                return str2;
            } finally {
                IoUtils.closeQuietly(fileOutputStream);
            }
        } catch (Throwable unused2) {
            if (bitmap2 != bitmap && bitmap2 != null) {
                bitmap2.recycle();
            }
            bitmap.recycle();
            return "";
        }
    }

    /* JADX DEBUG: Another duplicated slice has different insns count: {[IF]}, finally: {[IF, INVOKE] complete} */
    /* JADX WARN: Code restructure failed: missing block: B:22:0x0062, code lost:
    
        if (r3 != null) goto L28;
     */
    /* JADX WARN: Code restructure failed: missing block: B:40:0x006e, code lost:
    
        r3.close();
     */
    /* JADX WARN: Code restructure failed: missing block: B:41:0x006c, code lost:
    
        if (r3 != null) goto L28;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public UriMeta queryUriMeta(Uri uri) {
        String lastPathSegment;
        UriMeta uriMeta = new UriMeta();
        ContentResolver contentResolver = this.context.getContentResolver();
        uriMeta.mimeType = contentResolver.getType(uri);
        if (uriMeta.mimeType == null) {
            uriMeta.mimeType = "";
        }
        if ("content".equals(uri.getScheme())) {
            Cursor cursor = null;
            try {
                cursor = contentResolver.query(uri, new String[]{"_display_name", "_size"}, null, null, null);
                if (cursor != null && cursor.moveToFirst()) {
                    int columnIndex = cursor.getColumnIndex("_display_name");
                    int columnIndex2 = cursor.getColumnIndex("_size");
                    if (columnIndex >= 0 && !cursor.isNull(columnIndex)) {
                        uriMeta.fileName = cursor.getString(columnIndex);
                    }
                    if (columnIndex2 >= 0 && !cursor.isNull(columnIndex2)) {
                        uriMeta.fileSize = cursor.getLong(columnIndex2);
                    }
                }
            } catch (Exception unused) {
            } catch (Throwable th) {
                if (cursor != null) {
                    cursor.close();
                }
                throw th;
            }
        } else if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            File file = new File(uri.getPath());
            uriMeta.fileName = file.getName();
            uriMeta.fileSize = file.length();
        }
        if ((uriMeta.fileName == null || uriMeta.fileName.trim().isEmpty()) && (lastPathSegment = uri.getLastPathSegment()) != null) {
            int max = Math.max(lastPathSegment.lastIndexOf(47), lastPathSegment.lastIndexOf(58));
            if (max >= 0) {
                lastPathSegment = lastPathSegment.substring(max + 1);
            }
            uriMeta.fileName = lastPathSegment;
        }
        if (uriMeta.fileName == null || uriMeta.fileName.trim().isEmpty()) {
            uriMeta.fileName = "document";
        }
        return uriMeta;
    }

    public boolean tryPersistReadPermission(Uri uri, int i) {
        if (!"content".equals(uri.getScheme())) {
            return false;
        }
        int i2 = i & 1;
        if (i2 == 0) {
            i2 = 1;
        }
        try {
            this.context.getContentResolver().takePersistableUriPermission(uri, i2);
            return true;
        } catch (Exception unused) {
            return false;
        }
    }

    /* JADX DEBUG: Another duplicated slice has different insns count: {[IF]}, finally: {[IF, INVOKE, MOVE_EXCEPTION, INVOKE, MOVE_EXCEPTION] complete} */
    public File resolveReadableFile(String str) throws IOException {
        InputStream openInputStream;
        JSONObject bookJson = this.db.getBookJson(str);
        if (bookJson == null) {
            throw new IOException("Книга не найдена");
        }
        String optString = bookJson.optString("localPath", "");
        if (!optString.isEmpty()) {
            File file = new File(this.booksDir, optString);
            if (file.exists() && file.length() > 0) {
                clearMissing(str, bookJson.optBoolean("isMissing"));
                return file;
            }
        }
        String optString2 = bookJson.optString("sourceUri", "");
        if (!optString2.isEmpty()) {
            Uri parse = Uri.parse(optString2);
            if ("file".equals(parse.getScheme()) && parse.getPath() != null) {
                File file2 = new File(parse.getPath());
                if (file2.exists() && file2.canRead()) {
                    clearMissing(str, bookJson.optBoolean("isMissing"));
                    return file2;
                }
            } else {
                String safeExt = safeExt(bookJson.optString("format", "bin"));
                File file3 = new File(this.cacheBooksDir, str + "." + safeExt);
                if (file3.exists() && file3.length() > 0) {
                    try {
                        openInputStream = this.context.getContentResolver().openInputStream(parse);
                        if (openInputStream != null) {
                            try {
                                clearMissing(str, bookJson.optBoolean("isMissing"));
                                if (openInputStream != null) {
                                    openInputStream.close();
                                }
                                return file3;
                            } finally {
                            }
                        }
                        if (openInputStream != null) {
                            openInputStream.close();
                        }
                    } catch (Exception unused) {
                    }
                }
                try {
                    openInputStream = this.context.getContentResolver().openInputStream(parse);
                    if (openInputStream != null) {
                        try {
                            FileOutputStream fileOutputStream = new FileOutputStream(file3);
                            try {
                                IoUtils.copy(openInputStream, fileOutputStream);
                                IoUtils.closeQuietly(fileOutputStream);
                                clearMissing(str, bookJson.optBoolean("isMissing"));
                                if (openInputStream != null) {
                                    openInputStream.close();
                                }
                                return file3;
                            } catch (Throwable th) {
                                IoUtils.closeQuietly(fileOutputStream);
                                throw th;
                            }
                        } finally {
                            if (openInputStream != null) {
                                try {
                                    openInputStream.close();
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                    }
                    if (openInputStream != null) {
                        openInputStream.close();
                    }
                } catch (Exception e) {
                    markMissing(str);
                    throw new IOException("Исходный файл недоступен. Выберите его заново.", e);
                }
            }
        }
        markMissing(str);
        throw new IOException("Файл книги недоступен или перемещён.");
    }

    public ParcelFileDescriptor openPdfDescriptor(String str) throws IOException {
        return ParcelFileDescriptor.open(resolveReadableFile(str), 268435456);
    }

    private void clearMissing(String str, boolean z) {
        if (z) {
            ContentValues contentValues = new ContentValues();
            contentValues.put("is_missing", (Integer) 0);
            this.db.updateBookFields(str, contentValues);
        }
    }

    private void markMissing(String str) {
        ContentValues contentValues = new ContentValues();
        contentValues.put("is_missing", (Integer) 1);
        this.db.updateBookFields(str, contentValues);
    }

    public void deleteBookFiles(String str) {
        JSONObject bookJson = this.db.getBookJson(str);
        if (bookJson != null) {
            String optString = bookJson.optString("localPath", "");
            if (!optString.isEmpty()) {
                new File(this.booksDir, optString).delete();
            }
            String optString2 = bookJson.optString("coverPath", "");
            if (!optString2.isEmpty()) {
                new File(this.coversDir, optString2).delete();
            }
            String safeExt = safeExt(bookJson.optString("format", "bin"));
            new File(this.cacheBooksDir, str + "." + safeExt).delete();
            IoUtils.deleteRecursive(new File(this.cacheBooksDir, str + "_assets"));
        }
    }

    public File copyUriToBookFile(Uri uri, String str, String str2) throws IOException {
        File file = new File(this.booksDir, str + "." + safeExt(str2));
        InputStream openInputStream = this.context.getContentResolver().openInputStream(uri);
        if (openInputStream == null) {
            throw new IOException("Не удалось открыть файл");
        }
        FileOutputStream fileOutputStream = new FileOutputStream(file);
        try {
            IoUtils.copy(openInputStream, fileOutputStream);
            return file;
        } finally {
            IoUtils.closeQuietly(openInputStream);
            IoUtils.closeQuietly(fileOutputStream);
        }
    }

    public File copyUriToTempFile(Uri uri, String str) throws IOException {
        File file = new File(this.cacheBooksDir, str);
        InputStream openInputStream = this.context.getContentResolver().openInputStream(uri);
        if (openInputStream == null) {
            throw new IOException("Не удалось открыть файл");
        }
        FileOutputStream fileOutputStream = new FileOutputStream(file);
        try {
            IoUtils.copy(openInputStream, fileOutputStream);
            return file;
        } finally {
            IoUtils.closeQuietly(openInputStream);
            IoUtils.closeQuietly(fileOutputStream);
        }
    }

    public String getStorageMode() {
        String setting = this.db.getSetting("storageMode", "hybrid");
        return ("copy".equals(setting) || "link".equals(setting)) ? setting : "hybrid";
    }

    public long calculateAppStorageBytes() {
        return dirSize(this.booksDir) + dirSize(this.coversDir);
    }

    private long dirSize(File file) {
        File[] listFiles;
        long j = 0;
        if (file != null && file.exists() && (listFiles = file.listFiles()) != null) {
            for (File file2 : listFiles) {
                j += file2.isDirectory() ? dirSize(file2) : file2.length();
            }
        }
        return j;
    }

    public void clearTempCache() {
        IoUtils.deleteRecursive(this.cacheBooksDir);
        this.cacheBooksDir.mkdirs();
    }

    public void deleteAllBookFiles() {
        IoUtils.deleteRecursive(this.booksDir);
        IoUtils.deleteRecursive(this.coversDir);
        IoUtils.deleteRecursive(this.cacheBooksDir);
        this.booksDir.mkdirs();
        this.coversDir.mkdirs();
        this.cacheBooksDir.mkdirs();
    }

    public static String safeExt(String str) {
        return (str == null || str.isEmpty()) ? "bin" : "fb2.zip".equals(str) ? "fb2.zip" : str.replaceAll("[^a-z0-9]", "");
    }

    public static class ScannedFile {
        public final String folder;
        public final String mime;
        public final String name;
        public final long size;
        public final Uri uri;

        public ScannedFile(Uri uri, String str, String str2, long j, String str3) {
            this.uri = uri;
            this.name = str;
            this.mime = str2;
            this.size = j;
            this.folder = str3;
        }
    }

    public List<ScannedFile> scanDocumentTree(Uri uri) {
        ArrayList arrayList = new ArrayList();
        try {
            String treeDocumentId = DocumentsContract.getTreeDocumentId(uri);
            scanNode(uri, treeDocumentId, extractFolderLabel(treeDocumentId), 0, arrayList);
        } catch (Exception e) {
            this.db.logDiag("warn", "folder_scan_error", e.getClass().getSimpleName());
        }
        return arrayList;
    }

    /* JADX DEBUG: Another duplicated slice has different insns count: {[IF]}, finally: {[IF, INVOKE] complete} */
    private void scanNode(Uri uri, String str, String str2, int i, List<ScannedFile> list) {
        if (i > MAX_SCAN_DEPTH || list.size() >= MAX_SCAN_FILES) {
            return;
        }
        Cursor cursor = null;
        try {
            cursor = this.context.getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(uri, str), new String[]{"document_id", "_display_name", "mime_type", "_size"}, null, null, null);
        } catch (Exception unused) {
            if (0 == 0) {
                return;
            }
        } catch (Throwable th) {
            if (0 != 0) {
                cursor.close();
            }
            throw th;
        }
        if (cursor == null) {
            if (cursor != null) {
                cursor.close();
                return;
            }
            return;
        }
        while (cursor.moveToNext() && list.size() < MAX_SCAN_FILES) {
            String string = cursor.getString(0);
            String str3 = "";
            String string2 = cursor.isNull(1) ? "" : cursor.getString(1);
            if (!cursor.isNull(2)) {
                str3 = cursor.getString(2);
            }
            long j = cursor.isNull(3) ? 0L : cursor.getLong(3);
            if (!string2.startsWith(".")) {
                if ("vnd.android.document/directory".equals(str3)) {
                    scanNode(uri, string, string2, i + 1, list);
                } else {
                    String detectFormat = IoUtils.detectFormat(string2, str3);
                    if (!detectFormat.isEmpty() && !"image".equals(detectFormat)) {
                        list.add(new ScannedFile(DocumentsContract.buildDocumentUriUsingTree(uri, string), string2, str3, j, str2));
                    }
                }
            }
        }
        if (cursor == null) {
            return;
        }
        cursor.close();
    }

    public String extractTreeFolderLabel(Uri uri) {
        if (uri == null) {
            return "Папка";
        }
        try {
            return extractFolderLabel(DocumentsContract.getTreeDocumentId(uri));
        } catch (Exception unused) {
            return "Папка";
        }
    }

    private String extractFolderLabel(String str) {
        if (str == null || str.isEmpty()) {
            return "Папка";
        }
        int max = Math.max(str.lastIndexOf(47), str.lastIndexOf(58));
        if (max >= 0) {
            str = str.substring(max + 1);
        }
        return str.isEmpty() ? "Память" : str;
    }

    public byte[] renderPreviewThumbJpeg(Uri uri, String str) {
        if (uri != null && str != null) {
            String lowerCase = str.toLowerCase(Locale.ROOT);
            try {
                if ("pdf".equals(lowerCase)) {
                    return renderPdfFirstPageThumb(uri);
                }
                if ("image".equals(lowerCase)) {
                    InputStream openInputStream = this.context.getContentResolver().openInputStream(uri);
                    if (openInputStream == null) {
                        return null;
                    }
                    try {
                        return encodeDownsampledThumb(IoUtils.readBytes(openInputStream, 10485760));
                    } finally {
                        IoUtils.closeQuietly(openInputStream);
                    }
                }
                if (!"epub".equals(lowerCase) && !"cbz".equals(lowerCase)) {
                    if ("fb2".equals(lowerCase) || "fb2.zip".equals(lowerCase)) {
                        return renderFb2CoverThumb(uri, "fb2.zip".equals(lowerCase));
                    }
                }
                return renderZipCoverThumb(uri, "epub".equals(lowerCase));
            } catch (Throwable unused) {
            }
        }
        return null;
    }

    /* JADX DEBUG: Don't trust debug lines info. Repeating lines: [498=4] */
    /* JADX DEBUG: Failed to insert an additional move for type inference into block B:40:0x00a5 */
    /* JADX DEBUG: Multi-variable search result rejected for r4v0, resolved type: android.graphics.Bitmap */
    /* JADX DEBUG: Multi-variable search result rejected for r4v1, resolved type: android.graphics.Bitmap */
    /* JADX DEBUG: Multi-variable search result rejected for r4v10, resolved type: android.graphics.Bitmap */
    /* JADX DEBUG: Multi-variable search result rejected for r4v2, resolved type: android.graphics.Bitmap */
    /* JADX DEBUG: Multi-variable search result rejected for r4v5, resolved type: android.graphics.Bitmap */
    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Removed duplicated region for block: B:42:0x00a7 A[Catch: all -> 0x00ab, TRY_ENTER, TRY_LEAVE, TryCatch #7 {, blocks: (B:8:0x0012, B:9:0x0015, B:63:0x0022, B:31:0x0086, B:33:0x0089, B:34:0x008c, B:35:0x008f, B:42:0x00a7, B:48:0x00af, B:44:0x00b2, B:45:0x00b5, B:64:0x0025, B:65:0x0028), top: B:4:0x0004 }] */
    /* JADX WARN: Removed duplicated region for block: B:47:0x00af A[EXC_TOP_SPLITTER, SYNTHETIC] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private byte[] renderPdfFirstPageThumb(Uri uri) {
        synchronized (this.scanPdfLock) {
            ParcelFileDescriptor descriptor = null;
            PdfRenderer renderer = null;
            PdfRenderer.Page page = null;
            Bitmap bitmap = null;
            try {
                descriptor = this.context.getContentResolver().openFileDescriptor(uri, "r");
                if (descriptor == null) return null;
                renderer = new PdfRenderer(descriptor);
                if (renderer.getPageCount() <= 0) return null;
                page = renderer.openPage(0);
                int pageWidth = Math.max(1, page.getWidth());
                int pageHeight = Math.max(1, page.getHeight());
                float scale = Math.min(SCAN_THUMB_WIDTH / (float) pageWidth,
                        SCAN_THUMB_MAX_H / (float) pageHeight);
                int width = Math.max(1, Math.round(pageWidth * scale));
                int height = Math.max(1, Math.round(pageHeight * scale));
                bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                new Canvas(bitmap).drawColor(0xFFFFFFFF);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.JPEG, 74, output);
                return output.toByteArray();
            } catch (Exception ignored) {
                return null;
            } finally {
                if (page != null) {
                    try { page.close(); } catch (Exception ignored) { }
                }
                if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                if (renderer != null) {
                    try { renderer.close(); } catch (Exception ignored) { }
                }
                IoUtils.closeQuietly(descriptor);
            }
        }
    }

    private byte[] renderZipCoverThumb(Uri uri, boolean preferNamedCover) {
        InputStream input = null;
        ZipInputStream zip = null;
        byte[] fallback = null;
        try {
            input = this.context.getContentResolver().openInputStream(uri);
            if (input == null) return null;
            zip = new ZipInputStream(input);
            int examined = 0;
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null && examined++ < 80) {
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (name == null) continue;
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.startsWith("__macosx/") || lower.contains("/.")
                        || !(lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                        || lower.endsWith(".png") || lower.endsWith(".webp"))) continue;
                if (entry.getSize() > 5 * 1024 * 1024) continue;
                byte[] image = readBoundedStream(zip, 4 * 1024 * 1024);
                if (image == null || image.length <= 512) continue;
                boolean namedCover = lower.contains("cover") || lower.contains("oblozh");
                if (namedCover || fallback == null) {
                    byte[] thumbnail = encodeDownsampledThumb(image);
                    if (thumbnail != null && thumbnail.length > 0) {
                        if (namedCover || !preferNamedCover) return thumbnail;
                        fallback = thumbnail;
                    }
                }
            }
            return fallback;
        } catch (Exception ignored) {
            return fallback;
        } finally {
            IoUtils.closeQuietly(zip);
            IoUtils.closeQuietly(input);
        }
    }

    private byte[] renderFb2CoverThumb(Uri uri, boolean zipped) {
        InputStream input = null;
        ZipInputStream zip = null;
        try {
            input = this.context.getContentResolver().openInputStream(uri);
            if (input == null) return null;
            byte[] fb2 = null;
            if (zipped) {
                zip = new ZipInputStream(input);
                ZipEntry entry;
                int count = 0;
                while ((entry = zip.getNextEntry()) != null && count++ < 10) {
                    if (!entry.isDirectory() && entry.getName() != null
                            && entry.getName().toLowerCase(Locale.ROOT).endsWith(".fb2")
                            && entry.getSize() <= 8 * 1024 * 1024) {
                        fb2 = readBoundedStream(zip, 6 * 1024 * 1024);
                        if (fb2 != null) break;
                    }
                }
            } else {
                fb2 = readBoundedStream(input, 6 * 1024 * 1024);
            }
            if (fb2 == null || fb2.length < SCAN_THUMB_WIDTH) return null;
            String xml = new String(fb2, StandardCharsets.ISO_8859_1);
            String encodedCover = null;
            int from = 0;
            for (int i = 0; i < 6; i++) {
                int start = xml.indexOf("<binary", from);
                if (start < 0) break;
                int openEnd = xml.indexOf('>', start);
                int close = openEnd < 0 ? -1 : xml.indexOf("</binary>", openEnd + 1);
                if (openEnd < 0 || close < 0) break;
                String tag = xml.substring(start, openEnd).toLowerCase(Locale.ROOT);
                if (tag.contains("image/")) {
                    String value = xml.substring(openEnd + 1, close).replaceAll("\\s+", "");
                    if (tag.contains("cover") || encodedCover == null) encodedCover = value;
                    if (tag.contains("cover")) break;
                }
                from = close + 9;
            }
            if (encodedCover == null || encodedCover.length() > 4 * 1024 * 1024) return null;
            byte[] image = android.util.Base64.decode(encodedCover, android.util.Base64.DEFAULT);
            return encodeDownsampledThumb(image);
        } catch (Exception ignored) {
            return null;
        } finally {
            IoUtils.closeQuietly(zip);
            IoUtils.closeQuietly(input);
        }
    }

    private byte[] readBoundedStream(InputStream inputStream, int i) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        byte[] bArr = new byte[16384];
        int i2 = 0;
        while (true) {
            int read = inputStream.read(bArr);
            if (read <= 0) {
                return byteArrayOutputStream.toByteArray();
            }
            i2 += read;
            if (i2 > i) {
                return null;
            }
            byteArrayOutputStream.write(bArr, 0, read);
        }
    }

    private byte[] encodeDownsampledThumb(byte[] bArr) {
        Bitmap bitmap;
        Bitmap bitmap2;
        if (bArr != null && bArr.length >= 128) {
            try {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bArr, 0, bArr.length, options);
                if (options.outWidth > 0 && options.outHeight > 0) {
                    int i = 1;
                    while (true) {
                        int i2 = i * 2;
                        if (options.outWidth / i2 < SCAN_THUMB_WIDTH || options.outHeight / i2 < SCAN_THUMB_MAX_H) {
                            break;
                        }
                        i = i2;
                    }
                    BitmapFactory.Options options2 = new BitmapFactory.Options();
                    options2.inSampleSize = i;
                    options2.inPreferredConfig = Bitmap.Config.RGB_565;
                    bitmap = BitmapFactory.decodeByteArray(bArr, 0, bArr.length, options2);
                    if (bitmap == null) {
                        if (bitmap != null) {
                            bitmap.recycle();
                        }
                        return null;
                    }
                    try {
                        float min = Math.min(200.0f / bitmap.getWidth(), 300.0f / bitmap.getHeight());
                        bitmap2 = min < 0.95f ? Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(bitmap.getWidth() * min)), Math.max(1, Math.round(bitmap.getHeight() * min)), true) : bitmap;
                    } catch (Throwable unused) {
                        bitmap2 = null;
                    }
                    try {
                        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                        bitmap2.compress(Bitmap.CompressFormat.JPEG, 76, byteArrayOutputStream);
                        byte[] byteArray = byteArrayOutputStream.toByteArray();
                        if (bitmap2 != null && bitmap2 != bitmap) {
                            bitmap2.recycle();
                        }
                        if (bitmap != null) {
                            bitmap.recycle();
                        }
                        return byteArray;
                    } catch (Throwable unused2) {
                        if (bitmap2 != null && bitmap2 != bitmap) {
                            bitmap2.recycle();
                        }
                        if (bitmap != null) {
                            bitmap.recycle();
                        }
                        return null;
                    }
                }
                return null;
            } catch (Throwable unused3) {
                bitmap = null;
                bitmap2 = null;
            }
        }
        return null;
    }

    public byte[] readBookBytesForBackup(String str, int i) throws IOException {
        File resolveReadableFile = resolveReadableFile(str);
        if (resolveReadableFile.length() > i) {
            throw new IOException("Файл слишком велик для встроенной копии");
        }
        FileInputStream fileInputStream = new FileInputStream(resolveReadableFile);
        try {
            return IoUtils.readBytes(fileInputStream, i);
        } finally {
            IoUtils.closeQuietly(fileInputStream);
        }
    }

    public String writeBookBytesFromBackup(String str, String str2, byte[] bArr) throws IOException {
        String str3 = str + "." + safeExt(str2);
        IoUtils.writeFileBytes(new File(this.booksDir, str3), bArr);
        return str3;
    }

    public File getAssetCacheDir(String str) {
        File file = new File(this.cacheBooksDir, str + "_assets");
        if (!file.exists()) {
            file.mkdirs();
        }
        return file;
    }

    public boolean verifyBookAvailable(String str) {
        JSONObject bookJson = this.db.getBookJson(str);
        if (bookJson == null) {
            return false;
        }
        if ("sample".equals(bookJson.optString("storageMode"))) {
            return true;
        }
        String optString = bookJson.optString("localPath", "");
        if (!optString.isEmpty() && new File(this.booksDir, optString).exists()) {
            clearMissing(str, bookJson.optBoolean("isMissing"));
            return true;
        }
        String optString2 = bookJson.optString("sourceUri", "");
        if (!optString2.isEmpty()) {
            try {
                InputStream openInputStream = this.context.getContentResolver().openInputStream(Uri.parse(optString2));
                if (openInputStream != null) {
                    try {
                        clearMissing(str, bookJson.optBoolean("isMissing"));
                        if (openInputStream != null) {
                            openInputStream.close();
                        }
                        return true;
                    } finally {
                    }
                }
                if (openInputStream != null) {
                    openInputStream.close();
                }
            } catch (Exception unused) {
            }
        }
        markMissing(str);
        return false;
    }
}
