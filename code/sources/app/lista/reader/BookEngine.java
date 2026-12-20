package app.lista.reader;

import android.content.ContentValues;
import android.net.Uri;
import app.lista.reader.BookModel;
import app.lista.reader.BookStorage;
import app.lista.reader.PdfHandler;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.Iterator;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class BookEngine {
    private static final String SAMPLE_BOOK_ID = "sample-chekhov-lista";
    private static final String SAMPLE_FINGERPRINT_V3 = "lista-builtin-sample-v3";
    private final ListaDb db;
    private final PdfHandler pdfHandler;
    private final PdfTextReader pdfTextReader;
    private final BookStorage storage;
    private final Object cacheLock = new Object();
    private String cachedBookId = null;
    private boolean cachedMarkdownFlag = false;
    private BookModel cachedModel = null;
    private File cachedFile = null;

    public static class ImportOutcome {
        public String bookId;
        public boolean duplicate;
        public String error;
        public boolean skipped;
        public String title;
    }

    public BookEngine(ListaDb listaDb, BookStorage bookStorage, PdfHandler pdfHandler, PdfTextReader pdfTextReader) {
        this.db = listaDb;
        this.storage = bookStorage;
        this.pdfHandler = pdfHandler;
        this.pdfTextReader = pdfTextReader;
    }

    /* JADX DEBUG: Another duplicated slice has different insns count: {[]}, finally: {[THROW, INVOKE, MOVE_EXCEPTION, THROW, INVOKE, MOVE_EXCEPTION] complete} */
    /* JADX DEBUG: Don't trust debug lines info. Repeating lines: [236=4] */
    /* JADX DEBUG: Failed to insert an additional move for type inference into block B:192:0x04fb */
    /* JADX DEBUG: Finally have unexpected throw blocks count: 2, expect 1 */
    /* JADX DEBUG: Multi-variable search result rejected for r2v2, resolved type: app.lista.reader.BookEngine$ImportOutcome */
    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Removed duplicated region for block: B:125:0x043f  */
    /* JADX WARN: Removed duplicated region for block: B:128:0x0482  */
    /* JADX WARN: Removed duplicated region for block: B:134:0x04c0  */
    /* JADX WARN: Removed duplicated region for block: B:141:0x04dd A[Catch: all -> 0x04fb, TryCatch #5 {all -> 0x04fb, blocks: (B:139:0x04d7, B:141:0x04dd, B:146:0x04f1, B:148:0x04f7, B:149:0x04fa), top: B:51:0x0163 }] */
    /* JADX WARN: Removed duplicated region for block: B:148:0x04f7 A[Catch: all -> 0x04fb, TryCatch #5 {all -> 0x04fb, blocks: (B:139:0x04d7, B:141:0x04dd, B:146:0x04f1, B:148:0x04f7, B:149:0x04fa), top: B:51:0x0163 }] */
    /* JADX WARN: Removed duplicated region for block: B:151:0x04c3  */
    /* JADX WARN: Removed duplicated region for block: B:156:0x0484  */
    /* JADX WARN: Removed duplicated region for block: B:157:0x0442  */
    /* JADX WARN: Type inference failed for: r2v1 */
    /* JADX WARN: Type inference failed for: r2v29 */
    /* JADX WARN: Type inference failed for: r2v3, types: [boolean] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public ImportOutcome importUri(Uri uri, int i, String str, String str2) {
        ImportOutcome importErrorOutcome;
        Throwable importFailure = null;
        BookStorage.UriMeta queryUriMeta;
        String detectFormat;
        int i2;
        File file;
        String str3;
        String str4;
        String str5;
        String str6;
        long j;
        String str7;
        File file2;
        String str8;
        int unitCount;
        int i3;
        String str9;
        String str10;
        String str11;
        String str12;
        String str13;
        ImportOutcome importOutcome2;
        String str14;
        int i4;
        String str15;
        String str16;
        String str17;
        String str18;
        String str19;
        double d;
        String uri2;
        String str20;
        BookStorage.UriMeta uriMeta;
        ImportOutcome importOutcome3 = new ImportOutcome();
        importErrorOutcome = importOutcome3;
        try {
            queryUriMeta = this.storage.queryUriMeta(uri);
            detectFormat = IoUtils.detectFormat(queryUriMeta.fileName, queryUriMeta.mimeType);
        } catch (Throwable th) {
            this.db.logDiag("error", "import_failed", th.getClass().getSimpleName());
            importOutcome3.error = th.getMessage() != null ? th.getMessage() : "Не удалось импортировать файл";
            return importOutcome3;
        }
        if (detectFormat.isEmpty()) {
            importOutcome3.skipped = true;
            importOutcome3.error = "Формат файла не поддерживается";
            return importOutcome3;
        }
        if (str2 == null || str2.isEmpty()) {
            String findBookIdBySourceUri = this.db.findBookIdBySourceUri(uri.toString());
            if (findBookIdBySourceUri != null) {
                JSONObject bookJson = this.db.getBookJson(findBookIdBySourceUri);
                importOutcome3.bookId = findBookIdBySourceUri;
                importOutcome3.duplicate = true;
                importOutcome3.title = bookJson != null ? bookJson.optString("title") : queryUriMeta.fileName;
                return importOutcome3;
            }
            String storageMode = this.storage.getStorageMode();
            boolean importOutcome = this.storage.tryPersistReadPermission(uri, i);
            if ("copy".equals(storageMode)) {
                i2 = 1;
            } else if (!"link".equals(storageMode)) {
                i2 = importOutcome ? 0 : 1;
            } else {
                if (!importOutcome && "content".equals(uri.getScheme())) {
                    importOutcome3.error = "Источник не поддерживает постоянный доступ Android. Переключите режим хранения на «Гибридный» или «Копия».";
                    this.db.logDiag("warn", "import_link_rejected", "fmt=" + detectFormat);
                    return importOutcome3;
                }
                i2 = 0;
            }
            try {
                String uuid = IoUtils.uuid();
                File copyUriToTempFile = this.storage.copyUriToTempFile(uri, "imp_" + uuid + ".tmp");
                try {
                    if ("zip".equals(detectFormat)) {
                        detectFormat = OfficeAndTextParsers.sniffZipFormat(copyUriToTempFile);
                        if (detectFormat.isEmpty()) {
                            importOutcome3.skipped = true;
                            importOutcome3.error = "ZIP-архив не содержит FB2, EPUB или изображений (CBZ)";
                            if (copyUriToTempFile.exists()) {
                                copyUriToTempFile.delete();
                            }
                            return importOutcome3;
                        }
                    }
                    long length = copyUriToTempFile.length();
                    if (length <= 0) {
                        importOutcome3.error = "Файл пуст";
                        if (copyUriToTempFile.exists()) {
                            copyUriToTempFile.delete();
                        }
                        return importOutcome3;
                    }
                    String fastFileFingerprint = IoUtils.fastFileFingerprint(copyUriToTempFile);
                    String findBookIdByFingerprint = this.db.findBookIdByFingerprint(fastFileFingerprint);
                    if (findBookIdByFingerprint != null) {
                        JSONObject bookJson2 = this.db.getBookJson(findBookIdByFingerprint);
                        if (bookJson2 == null || !bookJson2.optBoolean("isMissing")) {
                            uriMeta = queryUriMeta;
                        } else {
                            ContentValues contentValues = new ContentValues();
                            uriMeta = queryUriMeta;
                            contentValues.put("source_uri", uri.toString());
                            contentValues.put("is_missing", (Integer) 0);
                            if (i2 != 0) {
                                File file3 = new File(this.storage.getBooksDir(), findBookIdByFingerprint + "." + BookStorage.safeExt(detectFormat));
                                if (copyUriToTempFile.renameTo(file3)) {
                                    contentValues.put("local_path", file3.getName());
                                    contentValues.put("storage_mode", "copy");
                                }
                            }
                            this.db.updateBookFields(findBookIdByFingerprint, contentValues);
                        }
                        importOutcome3.bookId = findBookIdByFingerprint;
                        importOutcome3.duplicate = true;
                        importOutcome3.title = bookJson2 != null ? bookJson2.optString("title") : uriMeta.fileName;
                        if (copyUriToTempFile.exists()) {
                            copyUriToTempFile.delete();
                        }
                        return importOutcome3;
                    }
                    if (i2 != 0) {
                        String str21 = uuid + "." + BookStorage.safeExt(detectFormat);
                        str3 = "copy";
                        file2 = new File(this.storage.getBooksDir(), str21);
                        if (copyUriToTempFile.renameTo(file2)) {
                            str4 = "";
                            str20 = str21;
                            str5 = "local_path";
                            str6 = "source_uri";
                            j = length;
                        } else {
                            FileInputStream fileInputStream = new FileInputStream(copyUriToTempFile);
                            str4 = "";
                            str20 = str21;
                            str5 = "local_path";
                            str6 = "source_uri";
                            j = length;
                            try {
                                IoUtils.writeFileBytes(file2, IoUtils.readBytes(fileInputStream, (int) Math.min(j, 2147483647L)));
                                fileInputStream.close();
                            } finally {
                            }
                        }
                        str7 = str20;
                    } else {
                        str3 = "copy";
                        str4 = "";
                        str5 = "local_path";
                        str6 = "source_uri";
                        j = length;
                        str7 = str4;
                        file2 = copyUriToTempFile;
                    }
                    String stripExtension = IoUtils.stripExtension(queryUriMeta.fileName);
                    try {
                        if ("pdf".equals(detectFormat)) {
                            PdfHandler.PdfMeta inspectFile = this.pdfHandler.inspectFile(file2);
                            file = copyUriToTempFile;
                            int max = Math.max(1, inspectFile.pageCount);
                            String saveCoverBitmap = inspectFile.coverBitmap != null ? this.storage.saveCoverBitmap(uuid, inspectFile.coverBitmap) : str4;
                            str12 = str4;
                            str15 = str7;
                            i4 = i2;
                            unitCount = max;
                            str16 = "storage_mode";
                            i3 = 0;
                            str17 = "ru";
                            str10 = stripExtension;
                            str19 = str12;
                            str18 = str19;
                            str13 = saveCoverBitmap;
                            d = 0.0d;
                            str9 = str18;
                            importOutcome2 = importOutcome3;
                            str8 = "md";
                            str14 = str9;
                            str11 = str14;
                        } else {
                            file = copyUriToTempFile;
                            BookModel parseByFormat = parseByFormat(file2, uuid, detectFormat, queryUriMeta.fileName, "md".equals(detectFormat), true);
                            String str22 = !parseByFormat.title.isEmpty() ? parseByFormat.title : stripExtension;
                            String str23 = parseByFormat.author;
                            String str24 = str22;
                            String str25 = parseByFormat.series;
                            str8 = "md";
                            double d2 = parseByFormat.seriesIndex;
                            String str26 = parseByFormat.genres;
                            String str27 = parseByFormat.description;
                            String str28 = parseByFormat.language;
                            String str29 = parseByFormat.publisher;
                            String str30 = parseByFormat.pubYear;
                            unitCount = parseByFormat.getUnitCount();
                            i3 = parseByFormat.totalChars;
                            if (parseByFormat.coverBytes == null || parseByFormat.coverBytes.length <= 0) {
                                str9 = str27;
                                str10 = str24;
                                str11 = str25;
                                str12 = str30;
                                str13 = str4;
                                importOutcome2 = importOutcome3;
                                str14 = str29;
                                i4 = i2;
                                str15 = str7;
                                str16 = "storage_mode";
                                str17 = str28;
                                str18 = str23;
                                str19 = str26;
                                d = d2;
                            } else {
                                str10 = str24;
                                str12 = str30;
                                importOutcome2 = importOutcome3;
                                str14 = str29;
                                i4 = i2;
                                str13 = this.storage.saveCoverBytes(uuid, parseByFormat.coverBytes);
                                str9 = str27;
                                str11 = str25;
                                str15 = str7;
                                str16 = "storage_mode";
                                str17 = str28;
                                str18 = str23;
                                str19 = str26;
                                d = d2;
                            }
                        }
                        try {
                            ContentValues contentValues2 = new ContentValues();
                            contentValues2.put("id", uuid);
                            contentValues2.put("fingerprint", fastFileFingerprint);
                            contentValues2.put("title", str10);
                            contentValues2.put("author", str18);
                            contentValues2.put("series", str11);
                            contentValues2.put("series_index", Double.valueOf(d));
                            contentValues2.put("genres", str19);
                            contentValues2.put("description", str9);
                            contentValues2.put("language", str17);
                            contentValues2.put("publisher", str14);
                            contentValues2.put("pub_year", str12);
                            contentValues2.put("format", detectFormat);
                            contentValues2.put("file_name", queryUriMeta.fileName);
                            contentValues2.put("file_size", Long.valueOf(j));
                            contentValues2.put("mime_type", queryUriMeta.mimeType);
                            contentValues2.put(str16, i4 != 0 ? str3 : "link");
                            contentValues2.put(str5, str15);
                            try {
                                try {
                                    ImportOutcome importOutcome4 = importOutcome2;
                                    if (!importOutcome && !"file".equals(uri.getScheme())) {
                                        uri2 = str4;
                                        contentValues2.put(str6, uri2);
                                        contentValues2.put("source_folder", str != null ? str4 : str);
                                        contentValues2.put("cover_path", str13);
                                        contentValues2.put("cover_color", IoUtils.pickCoverColor(str10 + str18));
                                        contentValues2.put("total_units", Integer.valueOf(unitCount));
                                        contentValues2.put("char_count", Integer.valueOf(i3));
                                        contentValues2.put("markdown_enabled", Integer.valueOf(!str8.equals(detectFormat) ? 1 : 0));
                                        contentValues2.put("status", "unread");
                                        contentValues2.put("added_at", Long.valueOf(System.currentTimeMillis()));
                                        this.db.upsertBook(contentValues2);
                                        ListaDb listaDb = this.db;
                                        StringBuilder sb = new StringBuilder();
                                        sb.append("fmt=");
                                        sb.append(detectFormat);
                                        sb.append(" mode=");
                                        sb.append(i4 == 0 ? str3 : "link");
                                        listaDb.logDiag("info", "book_imported", sb.toString());
                                        importOutcome4.bookId = uuid;
                                        importOutcome4.title = str10;
                                        if (file.exists()) {
                                            file.delete();
                                        }
                                        return importOutcome4;
                                    }
                                    importOutcome4.bookId = uuid;
                                    importOutcome4.title = str10;
                                    if (file.exists()) {
                                    }
                                    return importOutcome4;
                                } catch (Throwable th2) {
                                    importFailure = th2;
                                    if (file.exists()) {
                                        file.delete();
                                    }
                                    throw new RuntimeException(th2);
                                }
                                this.db.upsertBook(contentValues2);
                                ListaDb listaDb2 = this.db;
                                StringBuilder sb2 = new StringBuilder();
                                sb2.append("fmt=");
                                sb2.append(detectFormat);
                                sb2.append(" mode=");
                                sb2.append(i4 == 0 ? str3 : "link");
                                listaDb2.logDiag("info", "book_imported", sb2.toString());
                                ImportOutcome importOutcome42 = importOutcome2;
                            } catch (Throwable th3) {
                                importFailure = th3;
                                throw new RuntimeException(th3);
                            }
                            uri2 = uri.toString();
                            contentValues2.put(str6, uri2);
                            contentValues2.put("source_folder", str != null ? str4 : str);
                            contentValues2.put("cover_path", str13);
                            contentValues2.put("cover_color", IoUtils.pickCoverColor(str10 + str18));
                            contentValues2.put("total_units", Integer.valueOf(unitCount));
                            contentValues2.put("char_count", Integer.valueOf(i3));
                            contentValues2.put("markdown_enabled", Integer.valueOf(!str8.equals(detectFormat) ? 1 : 0));
                            contentValues2.put("status", "unread");
                            contentValues2.put("added_at", Long.valueOf(System.currentTimeMillis()));
                        } catch (Throwable th4) {
                            importFailure = th4;
                        }
                    } catch (Throwable th5) {
                        importFailure = th5;
                        throw new RuntimeException(th5);
                    }
                } catch (Throwable th6) {
                    importFailure = th6;
                    file = copyUriToTempFile;
                    if (file.exists()) file.delete();
                    throw new RuntimeException(th6);
                }
            } catch (Throwable th7) {
                importFailure = th7;
            }
        } else {
            JSONObject bookJson3 = this.db.getBookJson(str2);
            if (bookJson3 == null) {
                importOutcome3.error = "Запись книги не найдена";
                return importOutcome3;
            }
            String storageMode2 = this.storage.getStorageMode();
            try {
                boolean tryPersistReadPermission = this.storage.tryPersistReadPermission(uri, i);
                ContentValues contentValues3 = new ContentValues();
                contentValues3.put("source_uri", uri.toString());
                contentValues3.put("is_missing", (Integer) 0);
                if (!"copy".equals(storageMode2) && (!"hybrid".equals(storageMode2) || tryPersistReadPermission)) {
                    contentValues3.put("storage_mode", "link");
                    this.db.updateBookFields(str2, contentValues3);
                    invalidateCache(str2);
                    importOutcome3.bookId = str2;
                    importOutcome3.title = bookJson3.optString("title");
                    this.db.logDiag("info", "book_relinked", "fmt=" + detectFormat);
                    return importOutcome3;
                }
                File copyUriToBookFile = this.storage.copyUriToBookFile(uri, str2, bookJson3.optString("format", detectFormat));
                contentValues3.put("local_path", copyUriToBookFile.getName());
                contentValues3.put("storage_mode", "copy");
                contentValues3.put("file_size", Long.valueOf(copyUriToBookFile.length()));
                this.db.updateBookFields(str2, contentValues3);
                invalidateCache(str2);
                importOutcome3.bookId = str2;
                importOutcome3.title = bookJson3.optString("title");
                this.db.logDiag("info", "book_relinked", "fmt=" + detectFormat);
                return importOutcome3;
            } catch (Throwable th8) {
                importFailure = th8;
                importErrorOutcome = importOutcome3;
            }
        }
        this.db.logDiag("error", "import_failed", importFailure == null ? "ImportError" : importFailure.getClass().getSimpleName());
        importErrorOutcome.error = importFailure != null && importFailure.getMessage() != null
                ? importFailure.getMessage() : "Не удалось импортировать файл";
        return importErrorOutcome;
    }

    public void upgradeSampleBookIfLegacy() {
        JSONObject bookJson;
        try {
            String findBookIdByFingerprint = this.db.findBookIdByFingerprint("lista-builtin-sample-v1");
            if (findBookIdByFingerprint == null) {
                findBookIdByFingerprint = this.db.findBookIdByFingerprint("lista-builtin-sample-v2");
            }
            if (findBookIdByFingerprint == null || (bookJson = this.db.getBookJson(findBookIdByFingerprint)) == null) {
                return;
            }
            byte[] buildSampleFb2Bytes = SampleBookProvider.buildSampleFb2Bytes();
            String optString = bookJson.optString("localPath", findBookIdByFingerprint + ".fb2");
            if (optString.isEmpty()) {
                optString = findBookIdByFingerprint + ".fb2";
            }
            IoUtils.writeFileBytes(new File(this.storage.getBooksDir(), optString), buildSampleFb2Bytes);
            BookModel parseBytes = Fb2Parser.parseBytes(buildSampleFb2Bytes, findBookIdByFingerprint, "fb2", false);
            ContentValues contentValues = new ContentValues();
            contentValues.put("fingerprint", SAMPLE_FINGERPRINT_V3);
            contentValues.put("title", parseBytes.title);
            contentValues.put("author", parseBytes.author);
            contentValues.put("series", parseBytes.series);
            contentValues.put("series_index", Double.valueOf(parseBytes.seriesIndex));
            contentValues.put("genres", parseBytes.genres);
            contentValues.put("description", parseBytes.description);
            contentValues.put("publisher", parseBytes.publisher);
            contentValues.put("pub_year", parseBytes.pubYear);
            contentValues.put("file_size", Integer.valueOf(buildSampleFb2Bytes.length));
            contentValues.put("total_units", Integer.valueOf(parseBytes.getUnitCount()));
            contentValues.put("char_count", Integer.valueOf(parseBytes.totalChars));
            if (bookJson.optInt("currentUnit", 0) >= parseBytes.getUnitCount()) {
                contentValues.put("current_unit", (Integer) 0);
                contentValues.put("unit_progress", Double.valueOf(0.0d));
            }
            this.db.updateBookFields(findBookIdByFingerprint, contentValues);
            invalidateCache(findBookIdByFingerprint);
        } catch (Throwable unused) {
        }
    }

    public JSONObject ensureSampleBook() throws IOException {
        JSONObject bookJson;
        upgradeSampleBookIfLegacy();
        String findBookIdByFingerprint = this.db.findBookIdByFingerprint(SAMPLE_FINGERPRINT_V3);
        if (findBookIdByFingerprint != null && (bookJson = this.db.getBookJson(findBookIdByFingerprint)) != null) {
            return bookJson;
        }
        byte[] buildSampleFb2Bytes = SampleBookProvider.buildSampleFb2Bytes();
        String str = SAMPLE_BOOK_ID + ".fb2";
        IoUtils.writeFileBytes(new File(this.storage.getBooksDir(), str), buildSampleFb2Bytes);
        BookModel parseBytes = Fb2Parser.parseBytes(buildSampleFb2Bytes, SAMPLE_BOOK_ID, "fb2", false);
        ContentValues contentValues = new ContentValues();
        contentValues.put("id", SAMPLE_BOOK_ID);
        contentValues.put("fingerprint", SAMPLE_FINGERPRINT_V3);
        contentValues.put("title", parseBytes.title);
        contentValues.put("author", parseBytes.author);
        contentValues.put("series", parseBytes.series);
        contentValues.put("series_index", Double.valueOf(parseBytes.seriesIndex));
        contentValues.put("genres", parseBytes.genres);
        contentValues.put("description", parseBytes.description);
        contentValues.put("language", parseBytes.language);
        contentValues.put("publisher", parseBytes.publisher);
        contentValues.put("pub_year", parseBytes.pubYear);
        contentValues.put("format", "fb2");
        contentValues.put("file_name", "Chekhov_Lista_Demo.fb2");
        contentValues.put("file_size", Integer.valueOf(buildSampleFb2Bytes.length));
        contentValues.put("mime_type", "application/x-fictionbook+xml");
        contentValues.put("storage_mode", "copy");
        contentValues.put("local_path", str);
        contentValues.put("source_uri", "");
        contentValues.put("source_folder", "Встроенная");
        contentValues.put("cover_path", "");
        contentValues.put("cover_color", "pine");
        contentValues.put("total_units", Integer.valueOf(parseBytes.getUnitCount()));
        contentValues.put("char_count", Integer.valueOf(parseBytes.totalChars));
        contentValues.put("status", "unread");
        contentValues.put("added_at", Long.valueOf(System.currentTimeMillis()));
        this.db.upsertBook(contentValues);
        return this.db.getBookJson(SAMPLE_BOOK_ID);
    }

    public JSONObject openBookDescriptor(String str) throws IOException {
        String str2;
        JSONObject bookJson = this.db.getBookJson(str);
        if (bookJson == null) {
            throw new IOException("Книга не найдена");
        }
        String optString = bookJson.optString("format", "txt");
        File resolveReadableFile = this.storage.resolveReadableFile(str);
        JSONObject jSONObject = new JSONObject();
        try {
            if ("pdf".equals(optString)) {
                JSONObject openBook = this.pdfHandler.openBook(str, resolveReadableFile);
                int pageCount = openBook.optInt("pageCount", 1);
                str2 = "status";
                BookModel readablePdf = getPdfTextModel(str, resolveReadableFile, bookJson.optString("fileName", "PDF"));
                if (readablePdf != null) {
                    if (readablePdf.getUnitCount() != bookJson.optInt("totalUnits") || readablePdf.totalChars != bookJson.optInt("charCount")) {
                        ContentValues contentValues = new ContentValues();
                        contentValues.put("total_units", Integer.valueOf(readablePdf.getUnitCount()));
                        contentValues.put("char_count", Integer.valueOf(readablePdf.totalChars));
                        this.db.updateBookFields(str, contentValues);
                        bookJson.put("totalUnits", readablePdf.getUnitCount());
                        bookJson.put("charCount", readablePdf.totalChars);
                    }
                    jSONObject.put("book", bookJson);
                    jSONObject.put("renderKind", "reflow");
                    jSONObject.put("toc", readablePdf.tocToJson());
                    jSONObject.put("totalChars", readablePdf.totalChars);
                    jSONObject.put("chapters", readablePdf.chapterMetaToJson());
                    jSONObject.put("footnoteCount", 0);
                } else {
                    if (pageCount != bookJson.optInt("totalUnits")) {
                        ContentValues contentValues = new ContentValues();
                        contentValues.put("total_units", Integer.valueOf(pageCount));
                        this.db.updateBookFields(str, contentValues);
                        bookJson.put("totalUnits", pageCount);
                    }
                    jSONObject.put("book", bookJson);
                    jSONObject.put("renderKind", "pdf");
                    jSONObject.put("pageCount", pageCount);
                    jSONObject.put("pageRatios", openBook.optJSONArray("ratios"));
                    jSONObject.put("toc", new JSONArray());
                    jSONObject.put("chapters", new JSONArray());
                }
            } else {
                str2 = "status";
                BookModel orParseBook = getOrParseBook(str, resolveReadableFile, optString, bookJson.optString("fileName"), bookJson.optBoolean("markdownEnabled", "md".equals(optString)));
                if (orParseBook.getUnitCount() != bookJson.optInt("totalUnits") || (orParseBook.totalChars > 0 && orParseBook.totalChars != bookJson.optInt("charCount"))) {
                    ContentValues contentValues2 = new ContentValues();
                    contentValues2.put("total_units", Integer.valueOf(orParseBook.getUnitCount()));
                    if (orParseBook.totalChars > 0) {
                        contentValues2.put("char_count", Integer.valueOf(orParseBook.totalChars));
                    }
                    this.db.updateBookFields(str, contentValues2);
                    bookJson.put("totalUnits", orParseBook.getUnitCount());
                    bookJson.put("charCount", orParseBook.totalChars);
                }
                jSONObject.put("book", bookJson);
                jSONObject.put("renderKind", orParseBook.renderKind);
                jSONObject.put("toc", orParseBook.tocToJson());
                jSONObject.put("totalChars", orParseBook.totalChars);
                if ("images".equals(orParseBook.renderKind)) {
                    JSONArray jSONArray = new JSONArray();
                    for (BookModel.ImagePage imagePage : orParseBook.imagePages) {
                        JSONObject jSONObject2 = new JSONObject();
                        jSONObject2.put("index", imagePage.index);
                        jSONObject2.put("label", imagePage.label);
                        jSONObject2.put("url", "https://appassets.lista.app/asset/" + str + "/" + encodePath(imagePage.entryPath));
                        jSONArray.put(jSONObject2);
                    }
                    jSONObject.put("imagePages", jSONArray);
                    jSONObject.put("pageCount", orParseBook.imagePages.size());
                } else {
                    jSONObject.put("chapters", orParseBook.chapterMetaToJson());
                    jSONObject.put("footnoteCount", orParseBook.footnotes.size());
                }
            }
            ContentValues contentValues3 = new ContentValues();
            contentValues3.put("last_opened_at", Long.valueOf(System.currentTimeMillis()));
            String str3 = str2;
            if ("unread".equals(bookJson.optString(str3))) {
                contentValues3.put(str3, "reading");
            }
            this.db.updateBookFields(str, contentValues3);
            jSONObject.put("bookmarks", this.db.listBookmarks(str));
            jSONObject.put("highlights", this.db.listHighlights(str));
            return jSONObject;
        } catch (IOException e) {
            throw e;
        } catch (Exception e2) {
            throw new IOException("Ошибка открытия книги: " + e2.getMessage(), e2);
        }
    }

    public JSONObject getChapterHtml(String str, int i) throws IOException {
        JSONObject bookJson = this.db.getBookJson(str);
        BookModel ensureReflowLoaded = bookJson != null && "pdf".equals(bookJson.optString("format"))
                ? getPdfTextModel(str, this.storage.resolveReadableFile(str), bookJson.optString("fileName", "PDF"))
                : ensureReflowLoaded(str);
        if (ensureReflowLoaded == null || ensureReflowLoaded.chapters.isEmpty()) {
            throw new IOException("В PDF не найден текст. Установите PP-OCRv5 Mobile для распознавания сканов.");
        }
        BookModel.Chapter chapter = ensureReflowLoaded.chapters.get(Math.max(0, Math.min(i, ensureReflowLoaded.chapters.size() - 1)));
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("index", chapter.index);
            jSONObject.put("title", chapter.title);
            jSONObject.put("html", chapter.html);
            jSONObject.put("charCount", chapter.charCount);
            jSONObject.put("totalChapters", ensureReflowLoaded.chapters.size());
        } catch (Exception unused) {
        }
        return jSONObject;
    }

    public JSONObject getFootnote(String str, String str2) throws IOException {
        BookModel ensureReflowLoaded = ensureReflowLoaded(str);
        JSONObject jSONObject = new JSONObject();
        try {
            String str3 = ensureReflowLoaded.footnotes.get(str2);
            if (str3 == null && str2 != null) {
                Iterator<String> it = ensureReflowLoaded.footnotes.keySet().iterator();
                while (true) {
                    if (!it.hasNext()) {
                        break;
                    }
                    String next = it.next();
                    if (next.equalsIgnoreCase(str2)) {
                        str3 = ensureReflowLoaded.footnotes.get(next);
                        break;
                    }
                }
            }
            if (str3 != null) {
                jSONObject.put("found", true);
                jSONObject.put("html", str3);
            } else {
                String str4 = ensureReflowLoaded.anchorToChapter.get(str2);
                jSONObject.put("found", false);
                if (str4 != null) {
                    jSONObject.put("jumpChapter", Integer.parseInt(str4));
                    jSONObject.put("jumpAnchor", str2);
                }
            }
        } catch (Exception unused) {
        }
        return jSONObject;
    }

    public JSONArray searchInBook(String str, String str2) throws IOException {
        JSONObject bookJson = this.db.getBookJson(str);
        BookModel model = bookJson != null && "pdf".equals(bookJson.optString("format"))
                ? getPdfTextModel(str, this.storage.resolveReadableFile(str), bookJson.optString("fileName", "PDF"))
                : ensureReflowLoaded(str);
        return model == null ? new JSONArray() : model.search(str2, 80);
    }

    public static class AssetStream {
        public final String mime;
        public final InputStream stream;

        public AssetStream(String str, InputStream inputStream) {
            this.mime = str;
            this.stream = inputStream;
        }
    }

    public AssetStream openBookAsset(String str, String str2) throws IOException {
        String decode = URLDecoder.decode(str2.replace("+", "%2B"), "UTF-8");
        JSONObject bookJson = this.db.getBookJson(str);
        if (bookJson == null) {
            throw new IOException("Book not found");
        }
        String optString = bookJson.optString("format", "");
        if ("__self__".equals(decode) || "image".equals(optString)) {
            return new AssetStream(OfficeAndTextParsers.guessImageMime(bookJson.optString("fileName")), new FileInputStream(this.storage.resolveReadableFile(str)));
        }
        if ("fb2".equals(optString) || "fb2.zip".equals(optString)) {
            BookModel ensureReflowLoaded = ensureReflowLoaded(str);
            BookModel.BinaryAsset binaryAsset = ensureReflowLoaded.binaries.get(decode);
            if (binaryAsset == null) {
                Iterator<BookModel.BinaryAsset> it = ensureReflowLoaded.binaries.values().iterator();
                while (true) {
                    if (!it.hasNext()) {
                        break;
                    }
                    BookModel.BinaryAsset next = it.next();
                    if (next.id.equalsIgnoreCase(decode)) {
                        binaryAsset = next;
                        break;
                    }
                }
            }
            if (binaryAsset != null && binaryAsset.data != null) {
                return new AssetStream((binaryAsset.contentType == null || binaryAsset.contentType.isEmpty()) ? OfficeAndTextParsers.guessImageMime(decode) : binaryAsset.contentType, new ByteArrayInputStream(binaryAsset.data));
            }
            throw new IOException("FB2 binary not found");
        }
        if ("epub".equals(optString) || "docx".equals(optString) || "cbz".equals(optString)) {
            byte[] readAssetBytes = EpubParser.readAssetBytes(this.storage.resolveReadableFile(str), decode);
            if (readAssetBytes != null) {
                return new AssetStream(MainActivity.guessMime(decode), new ByteArrayInputStream(readAssetBytes));
            }
            throw new IOException("ZIP entry not found: " + decode);
        }
        throw new IOException("Unsupported asset route");
    }

    public byte[] renderPdfPage(String str, int i, int i2, boolean z) throws IOException {
        return this.pdfHandler.renderPageJpeg(str, this.storage.resolveReadableFile(str), i, i2, z);
    }

    /* JADX WARN: Code restructure failed: missing block: B:18:0x000b, code lost:
    
        if (r3.equals(r2.cachedBookId) != false) goto L7;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public void invalidateCache(String str) {
        synchronized (this.cacheLock) {
            if (str != null) {
            }
            this.cachedBookId = null;
            this.cachedModel = null;
            this.cachedFile = null;
        }
        if (str != null) {
            this.pdfHandler.closeIfMatches(str);
        } else {
            this.pdfHandler.close();
        }
    }

    private BookModel getPdfTextModel(String bookId, File file, String fileName) {
        synchronized (this.cacheLock) {
            if (bookId.equals(this.cachedBookId) && this.cachedModel != null && file.equals(this.cachedFile)) {
                return this.cachedModel;
            }
        }
        if (this.pdfTextReader == null) return null;
        BookModel model = this.pdfTextReader.createBook(file, bookId, IoUtils.stripExtension(fileName));
        if (model != null) {
            synchronized (this.cacheLock) {
                this.cachedBookId = bookId;
                this.cachedMarkdownFlag = false;
                this.cachedModel = model;
                this.cachedFile = file;
            }
        }
        return model;
    }

    private BookModel ensureReflowLoaded(String str) throws IOException {
        BookModel bookModel;
        JSONObject bookJson = this.db.getBookJson(str);
        if (bookJson == null) {
            throw new IOException("Книга не найдена");
        }
        String optString = bookJson.optString("format", "txt");
        boolean optBoolean = bookJson.optBoolean("markdownEnabled", "md".equals(optString));
        synchronized (this.cacheLock) {
            return (str.equals(this.cachedBookId) && (bookModel = this.cachedModel) != null && this.cachedMarkdownFlag == optBoolean) ? bookModel : getOrParseBook(str, this.storage.resolveReadableFile(str), optString, bookJson.optString("fileName"), optBoolean);
        }
    }

    private BookModel getOrParseBook(String str, File file, String str2, String str3, boolean z) throws IOException {
        File file2;
        synchronized (this.cacheLock) {
            if (str.equals(this.cachedBookId) && this.cachedModel != null && this.cachedMarkdownFlag == z && (file2 = this.cachedFile) != null && file2.equals(file)) {
                return this.cachedModel;
            }
            BookModel parseByFormat = parseByFormat(file, str, str2, str3, z, false);
            synchronized (this.cacheLock) {
                this.cachedBookId = str;
                this.cachedMarkdownFlag = z;
                this.cachedModel = parseByFormat;
                this.cachedFile = file;
            }
            return parseByFormat;
        }
    }

    public static BookModel parseByFormat(File file, String str, String str2, String str3, boolean z, boolean z2) throws IOException {
        String lowerCase = str2.toLowerCase(Locale.ROOT);
        return "fb2".equals(lowerCase) ? Fb2Parser.parseFile(file, str, false, z2) : "fb2.zip".equals(lowerCase) ? Fb2Parser.parseFile(file, str, true, z2) : "epub".equals(lowerCase) ? EpubParser.parseFile(file, str, z2) : "docx".equals(lowerCase) ? OfficeAndTextParsers.parseDocx(file, str, z2) : "xlsx".equals(lowerCase) ? OfficeAndTextParsers.parseXlsx(file, z2) : "rtf".equals(lowerCase) ? OfficeAndTextParsers.parseRtf(file, str3, z2) : "csv".equals(lowerCase) ? OfficeAndTextParsers.parseCsv(file, str3, z2) : "html".equals(lowerCase) ? OfficeAndTextParsers.parseHtml(file, str3, z2) : "cbz".equals(lowerCase) ? OfficeAndTextParsers.parseCbz(file, str3, z2) : "image".equals(lowerCase) ? OfficeAndTextParsers.parseSingleImage(file, str3, z2) : OfficeAndTextParsers.parseTextOrMarkdown(file, str3, z, z2);
    }

    private static String encodePath(String str) {
        try {
            return URLEncoder.encode(str, "UTF-8").replace("+", "%20");
        } catch (Exception unused) {
            return str;
        }
    }
}
