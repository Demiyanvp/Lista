package app.lista.reader;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class BackupManager {
    private static final int MAX_EMBED_BOOK_BYTES = 31457280;
    private final Context context;
    private final ListaDb db;
    private final BookStorage storage;

    public BackupManager(Context context, ListaDb listaDb, BookStorage bookStorage) {
        this.context = context.getApplicationContext();
        this.db = listaDb;
        this.storage = bookStorage;
    }

    public JSONObject estimateBackupSize() {
        JSONObject jSONObject = new JSONObject();
        try {
            JSONArray listBooksJson = this.db.listBooksJson();
            long j = 0;
            int i = 0;
            int i2 = 0;
            for (int i3 = 0; i3 < listBooksJson.length(); i3++) {
                JSONObject jSONObject2 = listBooksJson.getJSONObject(i3);
                long optLong = jSONObject2.optLong("fileSize", 0L);
                if (!jSONObject2.optBoolean("isMissing")) {
                    if (optLong <= 31457280) {
                        j += optLong;
                        i++;
                    } else {
                        i2++;
                    }
                }
            }
            jSONObject.put("bookCount", listBooksJson.length());
            jSONObject.put("embeddableCount", i);
            jSONObject.put("skippedLargeCount", i2);
            jSONObject.put("estimatedZipBytes", j + 32768);
            jSONObject.put("estimatedJsonBytes", Math.max(2048L, listBooksJson.length() * 900));
        } catch (Exception unused) {
        }
        return jSONObject;
    }

    private JSONObject buildManifest(boolean z, Map<String, String> map, Map<String, String> map2) throws Exception {
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("app", "lista-android");
        jSONObject.put("schemaVersion", 2);
        jSONObject.put("exportedAt", System.currentTimeMillis());
        jSONObject.put("includesFiles", z);
        JSONArray listBooksJson = this.db.listBooksJson();
        if (z) {
            for (int i = 0; i < listBooksJson.length(); i++) {
                JSONObject jSONObject2 = listBooksJson.getJSONObject(i);
                String optString = jSONObject2.optString("id");
                if (map.containsKey(optString)) {
                    jSONObject2.put("zipFile", map.get(optString));
                }
                if (map2.containsKey(optString)) {
                    jSONObject2.put("zipCover", map2.get(optString));
                }
            }
        }
        jSONObject.put("books", listBooksJson);
        jSONObject.put("collections", this.db.listCollectionsJson());
        jSONObject.put("bookmarks", this.db.listBookmarks(null));
        jSONObject.put("highlights", this.db.listHighlights(null));
        jSONObject.put("sessions", this.db.dumpAllSessions());
        jSONObject.put("settings", this.db.getAllSettings());
        return jSONObject;
    }

    public JSONObject exportBackup(Uri uri, boolean z) throws IOException {
        JSONObject jSONObject = new JSONObject();
        try {
            OutputStream openOutputStream = this.context.getContentResolver().openOutputStream(uri, "wt");
            if (openOutputStream == null) {
                throw new IOException("Не удалось открыть файл для записи");
            }
            int length = this.db.listBooksJson().length();
            int i = 0;
            if (!z) {
                try {
                    byte[] bytes = buildManifest(false, null, null).toString(2).getBytes(StandardCharsets.UTF_8);
                    openOutputStream.write(bytes);
                    openOutputStream.flush();
                    jSONObject.put("bytes", bytes.length);
                    IoUtils.closeQuietly(openOutputStream);
                } catch (Throwable th) {
                    IoUtils.closeQuietly(openOutputStream);
                    throw th;
                }
            } else {
                HashMap hashMap = new HashMap();
                HashMap hashMap2 = new HashMap();
                JSONArray listBooksJson = this.db.listBooksJson();
                ZipOutputStream zipOutputStream = new ZipOutputStream(openOutputStream);
                int i2 = 0;
                while (i < listBooksJson.length()) {
                    try {
                        JSONObject jSONObject2 = listBooksJson.getJSONObject(i);
                        String optString = jSONObject2.optString("id");
                        String optString2 = jSONObject2.optString("format", "bin");
                        try {
                            byte[] readBookBytesForBackup = this.storage.readBookBytesForBackup(optString, MAX_EMBED_BOOK_BYTES);
                            String str = "books/" + optString + "." + BookStorage.safeExt(optString2);
                            zipOutputStream.putNextEntry(new ZipEntry(str));
                            zipOutputStream.write(readBookBytesForBackup);
                            zipOutputStream.closeEntry();
                            hashMap.put(optString, str);
                            i2++;
                        } catch (Exception unused) {
                        }
                        File coverFile = this.storage.getCoverFile(optString);
                        if (coverFile != null && coverFile.exists()) {
                            try {
                                FileInputStream fileInputStream = new FileInputStream(coverFile);
                                try {
                                    String str2 = "covers/" + optString + ".jpg";
                                    zipOutputStream.putNextEntry(new ZipEntry(str2));
                                    IoUtils.copy(fileInputStream, zipOutputStream);
                                    zipOutputStream.closeEntry();
                                    hashMap2.put(optString, str2);
                                    fileInputStream.close();
                                } catch (Throwable th2) {
                                    try {
                                        fileInputStream.close();
                                    } catch (Throwable th3) {
                                        th2.addSuppressed(th3);
                                    }
                                    throw th2;
                                }
                            } catch (Exception unused2) {
                                continue;
                            }
                        }
                        i++;
                    } catch (Throwable th4) {
                        IoUtils.closeQuietly(zipOutputStream);
                        throw th4;
                    }
                }
                JSONObject buildManifest = buildManifest(true, hashMap, hashMap2);
                zipOutputStream.putNextEntry(new ZipEntry("manifest.json"));
                zipOutputStream.write(buildManifest.toString(2).getBytes(StandardCharsets.UTF_8));
                zipOutputStream.closeEntry();
                zipOutputStream.finish();
                IoUtils.closeQuietly(zipOutputStream);
                i = i2;
            }
            jSONObject.put("books", length);
            jSONObject.put("filesEmbedded", i);
            jSONObject.put("includeFiles", z);
            this.db.logDiag("info", "backup_exported", "books=" + length + " files=" + i);
            return jSONObject;
        } catch (IOException e) {
            throw e;
        } catch (Exception e2) {
            throw new IOException("Ошибка создания резервной копии: " + e2.getMessage(), e2);
        }
    }

    /* JADX DEBUG: Another duplicated slice has different insns count: {[IF]}, finally: {[IF, INVOKE, MOVE_EXCEPTION, INVOKE, MOVE_EXCEPTION] complete} */
    public JSONObject importBackup(Uri uri) throws IOException {
        try {
            InputStream openInputStream = this.context.getContentResolver().openInputStream(uri);
            try {
                if (openInputStream == null) {
                    throw new IOException("Не удалось открыть файл резервной копии");
                }
                byte[] readBytes = IoUtils.readBytes(openInputStream, 4);
                if (openInputStream != null) {
                    openInputStream.close();
                }
                boolean z = true;
                if (readBytes.length < 2 || readBytes[0] != 80 || readBytes[1] != 75) {
                    z = false;
                }
                if (z) {
                    return importZipBackup(uri);
                }
                openInputStream = this.context.getContentResolver().openInputStream(uri);
                try {
                    byte[] readBytes2 = IoUtils.readBytes(openInputStream, 67108864);
                    if (openInputStream != null) {
                        openInputStream.close();
                    }
                    JSONObject jSONObject = new JSONObject(new String(readBytes2, StandardCharsets.UTF_8));
                    if (!"lista-android".equals(jSONObject.optString("app")) && !jSONObject.has("schemaVersion")) {
                        return importLegacyWebListaJson(jSONObject);
                    }
                    return applyManifest(jSONObject, null, null);
                } finally {
                }
            } finally {
            }
        } catch (IOException e) {
            throw e;
        } catch (Exception e2) {
            throw new IOException("Некорректный файл резервной копии: " + e2.getMessage(), e2);
        }
    }

    /* JADX DEBUG: Another duplicated slice has different insns count: {[]}, finally: {[INVOKE, MOVE_EXCEPTION, INVOKE, MOVE_EXCEPTION] complete} */
    private JSONObject importZipBackup(Uri uri) throws Exception {
        File file = new File(this.context.getCacheDir(), "restore_" + System.currentTimeMillis());
        file.mkdirs();
        HashMap hashMap = new HashMap();
        HashMap hashMap2 = new HashMap();
        try {
            InputStream openInputStream = this.context.getContentResolver().openInputStream(uri);
            try {
                ZipInputStream zipInputStream = new ZipInputStream(openInputStream);
                JSONObject jSONObject = null;
                while (true) {
                    try {
                        ZipEntry nextEntry = zipInputStream.getNextEntry();
                        if (nextEntry == null) {
                            break;
                        }
                        String name = nextEntry.getName();
                        if (!nextEntry.isDirectory() && !name.contains("..")) {
                            if ("manifest.json".equals(name)) {
                                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                                IoUtils.copy(zipInputStream, byteArrayOutputStream);
                                jSONObject = new JSONObject(new String(byteArrayOutputStream.toByteArray(), StandardCharsets.UTF_8));
                            } else if (name.startsWith("books/")) {
                                File file2 = new File(file, "b_" + hashMap.size() + ".bin");
                                IoUtils.writeFileBytes(file2, IoUtils.readBytes(zipInputStream, 31458304));
                                hashMap.put(name, file2);
                            } else if (name.startsWith("covers/")) {
                                File file3 = new File(file, "c_" + hashMap2.size() + ".jpg");
                                IoUtils.writeFileBytes(file3, IoUtils.readBytes(zipInputStream, 4194304));
                                hashMap2.put(name, file3);
                            }
                            zipInputStream.closeEntry();
                        }
                    } finally {
                    }
                }
                if (jSONObject == null) {
                    throw new IOException("В ZIP-архиве не найден manifest.json");
                }
                JSONObject applyManifest = applyManifest(jSONObject, hashMap, hashMap2);
                zipInputStream.close();
                if (openInputStream != null) {
                    openInputStream.close();
                }
                return applyManifest;
            } finally {
            }
        } finally {
            IoUtils.deleteRecursive(file);
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:62:0x018c  */
    /* JADX WARN: Removed duplicated region for block: B:66:0x03ae  */
    /* JADX WARN: Removed duplicated region for block: B:86:0x035a  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private JSONObject applyManifest(JSONObject jSONObject, Map<String, File> map, Map<String, File> map2) throws Exception {
        // --- collections: old id -> new id (reuse by name, else create) ---
        HashMap<String, String> collectionIdMap = new HashMap<>();
        HashMap<String, String> collectionsByName = new HashMap<>();
        JSONArray existingCollections = this.db.listCollectionsJson();
        for (int i = 0; i < existingCollections.length(); i++) {
            JSONObject c = existingCollections.getJSONObject(i);
            collectionsByName.put(c.optString("name").toLowerCase(), c.optString("id"));
        }
        JSONArray incomingCollections = jSONObject.optJSONArray("collections");
        if (incomingCollections != null) {
            for (int i = 0; i < incomingCollections.length(); i++) {
                JSONObject c = incomingCollections.getJSONObject(i);
                String oldId = c.optString("id");
                String name = c.optString("name", "").trim();
                if (name.isEmpty()) continue;
                String mapped = collectionsByName.get(name.toLowerCase());
                if (mapped == null) {
                    JSONObject created = this.db.createCollection(name, c.optString("color", "sage"));
                    if (created == null) continue;
                    mapped = created.optString("id");
                    collectionsByName.put(name.toLowerCase(), mapped);
                }
                collectionIdMap.put(oldId, mapped);
            }
        }

        // --- books: insert new ones, refresh existing ones (fingerprint-aware) ---
        HashMap<String, String> bookIdMap = new HashMap<>();
        int booksImported = 0;
        JSONArray incomingBooks = jSONObject.optJSONArray("books");
        if (incomingBooks != null) {
            for (int i = 0; i < incomingBooks.length(); i++) {
                JSONObject b = incomingBooks.getJSONObject(i);
                String oldId = b.optString("id", IoUtils.uuid());
                String fingerprint = b.optString("fingerprint", "");
                String newId = null;
                boolean existingByFingerprint = false;
                if (!fingerprint.isEmpty()) {
                    String byFp = this.db.findBookIdByFingerprint(fingerprint);
                    if (byFp != null) {
                        newId = byFp;
                        existingByFingerprint = true;
                    }
                }
                if (newId == null) {
                    newId = this.db.getBookJson(oldId) == null ? oldId : IoUtils.uuid();
                }
                bookIdMap.put(oldId, newId);

                String format = b.optString("format", "txt");
                String localPath = "";
                String storageMode = "link";
                int isMissing = 1;
                if (existingByFingerprint) {
                    JSONObject current = this.db.getBookJson(newId);
                    if (current != null) {
                        localPath = current.optString("localPath", "");
                        storageMode = current.optString("storageMode", "link");
                        isMissing = current.optBoolean("isMissing", true) ? 1 : 0;
                    }
                }

                String zipFile = b.optString("zipFile", "");
                if (map != null && !zipFile.isEmpty() && localPath.isEmpty()) {
                    File packed = map.get(zipFile);
                    if (packed != null) {
                        localPath = this.storage.writeBookBytesFromBackup(newId, format, IoUtils.readFileBytes(packed, 31458304));
                        storageMode = "copy";
                        isMissing = 0;
                    }
                }

                String coverPath = "";
                String zipCover = b.optString("zipCover", "");
                if (map2 != null && !zipCover.isEmpty()) {
                    File packedCover = map2.get(zipCover);
                    if (packedCover != null) {
                        coverPath = this.storage.saveCoverBytes(newId, IoUtils.readFileBytes(packedCover, 4194304));
                    }
                }

                ContentValues cv = new ContentValues();
                cv.put("id", newId);
                cv.put("fingerprint", fingerprint);
                cv.put("title", b.optString("title", "Без названия"));
                cv.put("author", b.optString("author", ""));
                cv.put("series", b.optString("series", ""));
                cv.put("series_index", b.optDouble("seriesIndex", 0.0d));
                cv.put("genres", b.optString("genresText", ""));
                cv.put("description", b.optString("description", ""));
                cv.put("language", b.optString("language", "ru"));
                cv.put("publisher", b.optString("publisher", ""));
                cv.put("pub_year", b.optString("pubYear", ""));
                cv.put("format", format);
                cv.put("file_name", b.optString("fileName", "book." + format));
                cv.put("file_size", b.optLong("fileSize", 0L));
                cv.put("mime_type", b.optString("mimeType", ""));
                cv.put("storage_mode", storageMode);
                cv.put("local_path", localPath);
                cv.put("source_uri", "");
                cv.put("source_folder", b.optString("sourceFolder", ""));
                cv.put("cover_path", coverPath);
                cv.put("cover_color", b.optString("coverColor", IoUtils.pickCoverColor(b.optString("title"))));
                cv.put("total_units", Math.max(1, b.optInt("totalUnits", 1)));
                cv.put("char_count", b.optInt("charCount", 0));
                cv.put("current_unit", b.optInt("currentUnit", 0));
                cv.put("unit_progress", b.optDouble("unitProgress", 0.0d));
                cv.put("overall_progress", b.optDouble("overallProgress", 0.0d));
                cv.put("status", b.optString("status", "unread"));
                cv.put("favorite", b.optBoolean("favorite", false) ? 1 : 0);
                cv.put("rating", b.optInt("rating", 0));
                cv.put("markdown_enabled", b.optBoolean("markdownEnabled", false) ? 1 : 0);
                cv.put("rtl_mode", b.optBoolean("rtlMode", false) ? 1 : 0);
                cv.put("added_at", b.optLong("addedAt", System.currentTimeMillis()));
                cv.put("last_opened_at", b.optLong("lastOpenedAt", 0L));
                cv.put("finished_at", b.optLong("finishedAt", 0L));
                cv.put("total_read_sec", b.optInt("totalReadSec", 0));
                cv.put("is_missing", isMissing);
                this.db.upsertBook(cv);
                booksImported++;

                JSONArray collectionIds = b.optJSONArray("collectionIds");
                if (collectionIds != null && collectionIds.length() > 0) {
                    ArrayList<String> mapped = new ArrayList<>();
                    for (int k = 0; k < collectionIds.length(); k++) {
                        String mappedId = collectionIdMap.get(collectionIds.optString(k));
                        if (mappedId != null) mapped.add(mappedId);
                    }
                    if (!mapped.isEmpty()) this.db.setBookCollections(newId, mapped);
                }
            }
        }

        // --- bookmarks ---
        int bookmarksImported = 0;
        JSONArray incomingBookmarks = jSONObject.optJSONArray("bookmarks");
        if (incomingBookmarks != null) {
            for (int i = 0; i < incomingBookmarks.length(); i++) {
                JSONObject bm = incomingBookmarks.getJSONObject(i);
                String bookId = bookIdMap.get(bm.optString("bookId"));
                if (bookId == null) continue;
                this.db.addBookmark(bm.optString("id"), bookId, bm.optInt("unitIndex", 0),
                        bm.optDouble("unitProgress", 0.0d), bm.optDouble("overallProgress", 0.0d),
                        bm.optString("label", ""), bm.optString("excerpt", ""),
                        bm.optLong("createdAt", System.currentTimeMillis()));
                bookmarksImported++;
            }
        }

        // --- highlights ---
        int highlightsImported = 0;
        JSONArray incomingHighlights = jSONObject.optJSONArray("highlights");
        if (incomingHighlights != null) {
            for (int i = 0; i < incomingHighlights.length(); i++) {
                JSONObject h = incomingHighlights.getJSONObject(i);
                String bookId = bookIdMap.get(h.optString("bookId"));
                if (bookId == null) continue;
                this.db.saveHighlight(h.optString("id"), bookId, h.optInt("unitIndex", 0),
                        h.optString("unitTitle", ""), h.optString("quote", ""),
                        h.optString("contextPrefix", ""), h.optString("contextSuffix", ""),
                        h.optString("note", ""), h.optString("color", "sage"),
                        h.optDouble("overallProgress", 0.0d),
                        h.optLong("createdAt", System.currentTimeMillis()));
                highlightsImported++;
            }
        }

        // --- reading sessions ---
        JSONArray incomingSessions = jSONObject.optJSONArray("sessions");
        if (incomingSessions != null) {
            for (int i = 0; i < incomingSessions.length(); i++) {
                JSONObject s = incomingSessions.getJSONObject(i);
                String rawBookId = s.optString("bookId");
                String bookId = bookIdMap.get(rawBookId);
                if (bookId == null) bookId = rawBookId;
                this.db.importSessionRow(s.optString("dayKey"), bookId, s.optInt("seconds", 0),
                        s.optInt("pagesTurned", 0), s.optLong("updatedAt", System.currentTimeMillis()));
            }
        }

        // --- settings ---
        JSONObject settings = jSONObject.optJSONObject("settings");
        if (settings != null) {
            Iterator<String> keys = settings.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                this.db.setSetting(key, settings.optString(key, ""));
            }
        }

        JSONObject result = new JSONObject();
        result.put("booksImported", booksImported);
        result.put("bookmarksImported", bookmarksImported);
        result.put("highlightsImported", highlightsImported);
        this.db.logDiag("info", "backup_imported", "books=" + booksImported);
        return result;
    }

    /* JADX WARN: Removed duplicated region for block: B:25:0x00d8  */
    /* JADX WARN: Removed duplicated region for block: B:28:0x0140  */
    /* JADX WARN: Removed duplicated region for block: B:34:0x017e A[SYNTHETIC] */
    /* JADX WARN: Removed duplicated region for block: B:35:0x00db  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private JSONObject importLegacyWebListaJson(JSONObject jSONObject) throws Exception {
        String str;
        int i;
        JSONArray optJSONArray;
        JSONArray optJSONArray2 = jSONObject.optJSONArray("records");
        if (optJSONArray2 == null) {
            optJSONArray2 = jSONObject.optJSONArray("library");
        }
        if (optJSONArray2 == null) {
            optJSONArray2 = jSONObject.optJSONArray("books");
        }
        if (optJSONArray2 == null) {
            throw new IOException("Неизвестный формат JSON-копии");
        }
        int i2 = 0;
        int i3 = 0;
        for (int i4 = 0; i4 < optJSONArray2.length(); i4++) {
            JSONObject jSONObject2 = optJSONArray2.getJSONObject(i4);
            String optString = jSONObject2.optString("name", jSONObject2.optString("fileName", "Документ"));
            String optString2 = jSONObject2.optString("type", jSONObject2.optString("mimeType", ""));
            String detectFormat = IoUtils.detectFormat(optString, optString2);
            if (detectFormat.isEmpty()) {
                detectFormat = "txt";
            }
            String uuid = IoUtils.uuid();
            String optString3 = jSONObject2.optString("dataBase64", jSONObject2.optString("contentBase64", jSONObject2.optString("data", "")));
            if (!optString3.isEmpty()) {
                int indexOf = optString3.indexOf(44);
                if (indexOf >= 0 && optString3.startsWith("data:")) {
                    optString3 = optString3.substring(indexOf + 1);
                }
                byte[] decodeBase64 = Fb2Parser.decodeBase64(optString3);
                if (decodeBase64.length > 0) {
                    str = this.storage.writeBookBytesFromBackup(uuid, detectFormat, decodeBase64);
                    i = 0;
                    ContentValues contentValues = new ContentValues();
                    contentValues.put("id", uuid);
                    contentValues.put("fingerprint", jSONObject2.optString("fingerprint", jSONObject2.optString("key", "")));
                    contentValues.put("title", IoUtils.stripExtension(optString));
                    contentValues.put("format", detectFormat);
                    contentValues.put("file_name", optString);
                    contentValues.put("file_size", Long.valueOf(jSONObject2.optLong("size", 0L)));
                    contentValues.put("mime_type", optString2);
                    contentValues.put("storage_mode", i == 0 ? "link" : "copy");
                    contentValues.put("local_path", str);
                    contentValues.put("cover_color", IoUtils.pickCoverColor(optString));
                    contentValues.put("added_at", Long.valueOf(jSONObject2.optLong("addedAt", System.currentTimeMillis())));
                    contentValues.put("last_opened_at", Long.valueOf(jSONObject2.optLong("lastOpenedAt", 0L)));
                    contentValues.put("is_missing", Integer.valueOf(i));
                    contentValues.put("current_unit", Integer.valueOf(Math.max(0, jSONObject2.optInt("page", 1) - 1)));
                    this.db.upsertBook(contentValues);
                    i2++;
                    optJSONArray = jSONObject2.optJSONArray("bookmarks");
                    if (optJSONArray == null) {
                        int i5 = 0;
                        while (i5 < optJSONArray.length()) {
                            JSONObject jSONObject3 = optJSONArray.getJSONObject(i5);
                            this.db.addBookmark(null, uuid, Math.max(0, jSONObject3.optInt("page", 1) - 1), 0.0d, 0.0d, jSONObject3.optString("label", "Закладка"), "", jSONObject3.optLong("createdAt", System.currentTimeMillis()));
                            i3++;
                            i5++;
                            uuid = uuid;
                        }
                    }
                }
            }
            str = "";
            i = 1;
            ContentValues contentValues2 = new ContentValues();
            contentValues2.put("id", uuid);
            contentValues2.put("fingerprint", jSONObject2.optString("fingerprint", jSONObject2.optString("key", "")));
            contentValues2.put("title", IoUtils.stripExtension(optString));
            contentValues2.put("format", detectFormat);
            contentValues2.put("file_name", optString);
            contentValues2.put("file_size", Long.valueOf(jSONObject2.optLong("size", 0L)));
            contentValues2.put("mime_type", optString2);
            contentValues2.put("storage_mode", i == 0 ? "link" : "copy");
            contentValues2.put("local_path", str);
            contentValues2.put("cover_color", IoUtils.pickCoverColor(optString));
            contentValues2.put("added_at", Long.valueOf(jSONObject2.optLong("addedAt", System.currentTimeMillis())));
            contentValues2.put("last_opened_at", Long.valueOf(jSONObject2.optLong("lastOpenedAt", 0L)));
            contentValues2.put("is_missing", Integer.valueOf(i));
            contentValues2.put("current_unit", Integer.valueOf(Math.max(0, jSONObject2.optInt("page", 1) - 1)));
            this.db.upsertBook(contentValues2);
            i2++;
            optJSONArray = jSONObject2.optJSONArray("bookmarks");
            if (optJSONArray == null) {
            }
        }
        JSONObject jSONObject4 = new JSONObject();
        jSONObject4.put("booksImported", i2);
        jSONObject4.put("bookmarksImported", i3);
        jSONObject4.put("highlightsImported", 0);
        jSONObject4.put("legacyWebFormat", true);
        return jSONObject4;
    }

    public void exportDiagnostics(Uri uri) throws IOException {
        try {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("app", "lista-android");
            jSONObject.put("version", "1.0.0");
            jSONObject.put("androidSdk", Build.VERSION.SDK_INT);
            jSONObject.put("exportedAt", System.currentTimeMillis());
            jSONObject.put("note", "Privacy-safe diagnostics: file names and contents are never recorded.");
            jSONObject.put("events", this.db.listDiag());
            OutputStream openOutputStream = this.context.getContentResolver().openOutputStream(uri, "wt");
            if (openOutputStream == null) {
                throw new IOException("Не удалось открыть файл");
            }
            try {
                openOutputStream.write(jSONObject.toString(2).getBytes(StandardCharsets.UTF_8));
                openOutputStream.flush();
            } finally {
                IoUtils.closeQuietly(openOutputStream);
            }
        } catch (IOException e) {
            throw e;
        } catch (Exception e2) {
            throw new IOException("Ошибка экспорта журнала", e2);
        }
    }
}
