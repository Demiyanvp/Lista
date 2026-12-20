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
        String str;
        HashMap hashMap;
        String str2;
        String str3;
        String str4;
        String str5;
        int i;
        int i2;
        String str6;
        HashMap hashMap2;
        int i3;
        int i4;
        int i5;
        JSONArray jSONArray;
        String str7;
        int i6;
        String str8;
        JSONArray jSONArray2;
        int i7;
        HashMap hashMap3;
        int i8;
        String str9;
        String str10;
        int i9;
        String str11;
        String str12 = "";
        String str13 = "";
        String str14 = "";
        boolean z;
        String str15;
        JSONArray optJSONArray;
        HashMap hashMap4;
        JSONArray jSONArray3;
        BackupManager backupManager = this;
        Map<String, File> map3 = map;
        Map<String, File> map4 = map2;
        HashMap hashMap5 = new HashMap();
        JSONArray listCollectionsJson = backupManager.db.listCollectionsJson();
        HashMap hashMap6 = new HashMap();
        int i10 = 0;
        while (true) {
            str = "id";
            if (i10 >= listCollectionsJson.length()) {
                break;
            }
            JSONObject jSONObject2 = listCollectionsJson.getJSONObject(i10);
            hashMap6.put(jSONObject2.optString("name").toLowerCase(), jSONObject2.optString("id"));
            i10++;
        }
        JSONArray optJSONArray2 = jSONObject.optJSONArray("collections");
        String str16 = "sage";
        String str17 = "color";
        if (optJSONArray2 != null) {
            int i11 = 0;
            while (i11 < optJSONArray2.length()) {
                JSONObject jSONObject3 = optJSONArray2.getJSONObject(i11);
                String optString = jSONObject3.optString("id");
                String trim = jSONObject3.optString("name", "").trim();
                if (trim.isEmpty()) {
                    jSONArray3 = optJSONArray2;
                } else {
                    jSONArray3 = optJSONArray2;
                    String str18 = (String) hashMap6.get(trim.toLowerCase());
                    if (str18 != null) {
                        hashMap5.put(optString, str18);
                    } else {
                        JSONObject createCollection = backupManager.db.createCollection(trim, jSONObject3.optString("color", "sage"));
                        if (createCollection != null) {
                            hashMap5.put(optString, createCollection.optString("id"));
                            hashMap6.put(trim.toLowerCase(), createCollection.optString("id"));
                        }
                    }
                }
                i11++;
                optJSONArray2 = jSONArray3;
            }
        }
        HashMap hashMap7 = new HashMap();
        JSONArray optJSONArray3 = jSONObject.optJSONArray("books");
        String str19 = "overallProgress";
        if (optJSONArray3 != null) {
            int i12 = 0;
            int i13 = 0;
            while (i12 < optJSONArray3.length()) {
                JSONObject jSONObject4 = optJSONArray3.getJSONObject(i12);
                String optString2 = jSONObject4.optString(str, IoUtils.uuid());
                JSONArray jSONArray4 = optJSONArray3;
                String str20 = str16;
                String optString3 = jSONObject4.optString("fingerprint", "");
                String str21 = str17;
                String findBookIdByFingerprint = backupManager.db.findBookIdByFingerprint(optString3);
                boolean z2 = findBookIdByFingerprint != null;
                if (!z2) {
                    findBookIdByFingerprint = backupManager.db.getBookJson(optString2) == null ? optString2 : IoUtils.uuid();
                }
                hashMap7.put(optString2, findBookIdByFingerprint);
                String optString4 = jSONObject4.optString("format", "txt");
                HashMap hashMap8 = hashMap7;
                if (z2) {
                    i8 = i12;
                    JSONObject bookJson = backupManager.db.getBookJson(findBookIdByFingerprint);
                    hashMap3 = hashMap5;
                    if (bookJson != null) {
                        String optString5 = bookJson.optString("localPath", "");
                        String optString6 = bookJson.optString("storageMode", "link");
                        i9 = bookJson.optBoolean("isMissing", true) ? 1 : 0;
                        str10 = optString5;
                        str9 = optString6;
                        String optString7 = jSONObject4.optString("zipFile", "");
                        if (map3 == null && !optString7.isEmpty() && map3.containsKey(optString7) && str10.isEmpty()) {
                            str10 = backupManager.storage.writeBookBytesFromBackup(findBookIdByFingerprint, optString4, IoUtils.readFileBytes(map3.get(optString7), 31458304));
                            str11 = "copy";
                            i9 = 0;
                        } else {
                            str11 = str9;
                        }
                        String optString8 = jSONObject4.optString("zipCover", "");
                        String saveCoverBytes = (map4 == null && !optString8.isEmpty() && map4.containsKey(optString8)) ? backupManager.storage.saveCoverBytes(findBookIdByFingerprint, IoUtils.readFileBytes(map4.get(optString8), 4194304)) : "";
                        if (z2) {
                            ContentValues contentValues = new ContentValues();
                            contentValues.put(str, findBookIdByFingerprint);
                            contentValues.put("fingerprint", optString3);
                            contentValues.put("title", jSONObject4.optString("title", "Без названия"));
                            str13 = str;
                            contentValues.put("author", jSONObject4.optString("author", ""));
                            contentValues.put("series", jSONObject4.optString("series", ""));
                            str12 = findBookIdByFingerprint;
                            str14 = str19;
                            contentValues.put("series_index", Double.valueOf(jSONObject4.optDouble("seriesIndex", 0.0d)));
                            contentValues.put("genres", jSONObject4.optString("genresText", ""));
                            contentValues.put("description", jSONObject4.optString("description", ""));
                            contentValues.put("language", jSONObject4.optString("language", "ru"));
                            contentValues.put("publisher", jSONObject4.optString("publisher", ""));
                            contentValues.put("pub_year", jSONObject4.optString("pubYear", ""));
                            contentValues.put("format", optString4);
                            contentValues.put("file_name", jSONObject4.optString("fileName", "book." + optString4));
                            contentValues.put("file_size", Long.valueOf(jSONObject4.optLong("fileSize", 0L)));
                            contentValues.put("mime_type", jSONObject4.optString("mimeType", ""));
                            contentValues.put("storage_mode", str11);
                            contentValues.put("local_path", str10);
                            contentValues.put("source_uri", "");
                            contentValues.put("source_folder", jSONObject4.optString("sourceFolder", ""));
                            contentValues.put("cover_path", saveCoverBytes);
                            contentValues.put("cover_color", jSONObject4.optString("coverColor", IoUtils.pickCoverColor(jSONObject4.optString("title"))));
                            contentValues.put("total_units", Integer.valueOf(Math.max(1, jSONObject4.optInt("totalUnits", 1))));
                            contentValues.put("char_count", Integer.valueOf(jSONObject4.optInt("charCount", 0)));
                            contentValues.put("current_unit", Integer.valueOf(jSONObject4.optInt("currentUnit", 0)));
                            contentValues.put("unit_progress", Double.valueOf(jSONObject4.optDouble("unitProgress", 0.0d)));
                            contentValues.put("overall_progress", Double.valueOf(jSONObject4.optDouble(str14, 0.0d)));
                            contentValues.put("status", jSONObject4.optString("status", "unread"));
                            contentValues.put("favorite", Integer.valueOf(jSONObject4.optBoolean("favorite", false) ? 1 : 0));
                            contentValues.put("rating", Integer.valueOf(jSONObject4.optInt("rating", 0)));
                            contentValues.put("markdown_enabled", Integer.valueOf(jSONObject4.optBoolean("markdownEnabled", false) ? 1 : 0));
                            contentValues.put("rtl_mode", Integer.valueOf(jSONObject4.optBoolean("rtlMode", false) ? 1 : 0));
                            contentValues.put("added_at", Long.valueOf(jSONObject4.optLong("addedAt", System.currentTimeMillis())));
                            contentValues.put("last_opened_at", Long.valueOf(jSONObject4.optLong("lastOpenedAt", 0L)));
                            contentValues.put("finished_at", Long.valueOf(jSONObject4.optLong("finishedAt", 0L)));
                            contentValues.put("total_read_sec", Integer.valueOf(jSONObject4.optInt("totalReadSec", 0)));
                            contentValues.put("is_missing", Integer.valueOf(i9));
                            backupManager = this;
                            backupManager.db.upsertBook(contentValues);
                            i13++;
                        } else {
                            str12 = findBookIdByFingerprint;
                            str13 = str;
                            str14 = str19;
                            ContentValues contentValues2 = new ContentValues();
                            if (str10.isEmpty()) {
                                z = false;
                            } else {
                                contentValues2.put("local_path", str10);
                                contentValues2.put("storage_mode", str11);
                                z = false;
                                contentValues2.put("is_missing", (Integer) 0);
                            }
                            if (!saveCoverBytes.isEmpty()) {
                                contentValues2.put("cover_path", saveCoverBytes);
                            }
                            if (jSONObject4.optBoolean("favorite", z)) {
                                contentValues2.put("favorite", (Integer) 1);
                            }
                            if (contentValues2.size() > 0) {
                                str15 = str12;
                                backupManager.db.updateBookFields(str15, contentValues2);
                                optJSONArray = jSONObject4.optJSONArray("collectionIds");
                                if (optJSONArray != null || optJSONArray.length() <= 0) {
                                    hashMap4 = hashMap3;
                                } else {
                                    ArrayList arrayList = new ArrayList();
                                    int i14 = 0;
                                    while (i14 < optJSONArray.length()) {
                                        HashMap hashMap9 = hashMap3;
                                        String str22 = (String) hashMap9.get(optJSONArray.optString(i14));
                                        if (str22 != null) {
                                            arrayList.add(str22);
                                        }
                                        i14++;
                                        hashMap3 = hashMap9;
                                    }
                                    hashMap4 = hashMap3;
                                    if (!arrayList.isEmpty()) {
                                        backupManager.db.setBookCollections(str15, arrayList);
                                    }
                                }
                                i12 = i8 + 1;
                                map3 = map;
                                map4 = map2;
                                hashMap5 = hashMap4;
                                str19 = str14;
                                optJSONArray3 = jSONArray4;
                                str16 = str20;
                                str17 = str21;
                                str = str13;
                                hashMap7 = hashMap8;
                            }
                        }
                        str15 = str12;
                        optJSONArray = jSONObject4.optJSONArray("collectionIds");
                        if (optJSONArray != null) {
                        }
                        hashMap4 = hashMap3;
                        i12 = i8 + 1;
                        map3 = map;
                        map4 = map2;
                        hashMap5 = hashMap4;
                        str19 = str14;
                        optJSONArray3 = jSONArray4;
                        str16 = str20;
                        str17 = str21;
                        str = str13;
                        hashMap7 = hashMap8;
                    }
                } else {
                    hashMap3 = hashMap5;
                    i8 = i12;
                }
                str9 = "link";
                str10 = "";
                i9 = 1;
                String optString72 = jSONObject4.optString("zipFile", "");
                if (map3 == null) {
                }
                str11 = str9;
                String optString82 = jSONObject4.optString("zipCover", "");
                if (map4 == null) {
                }
                if (z2) {
                }
                str15 = str12;
                optJSONArray = jSONObject4.optJSONArray("collectionIds");
                if (optJSONArray != null) {
                }
                hashMap4 = hashMap3;
                i12 = i8 + 1;
                map3 = map;
                map4 = map2;
                hashMap5 = hashMap4;
                str19 = str14;
                optJSONArray3 = jSONArray4;
                str16 = str20;
                str17 = str21;
                str = str13;
                hashMap7 = hashMap8;
            }
            hashMap = hashMap7;
            str2 = str16;
            str3 = str17;
            str4 = str;
            str5 = str19;
            i = i13;
        } else {
            hashMap = hashMap7;
            str2 = "sage";
            str3 = "color";
            str4 = "id";
            str5 = "overallProgress";
            i = 0;
        }
        JSONArray optJSONArray4 = jSONObject.optJSONArray("bookmarks");
        if (optJSONArray4 != null) {
            int i15 = 0;
            int i16 = 0;
            while (i15 < optJSONArray4.length()) {
                JSONObject jSONObject5 = optJSONArray4.getJSONObject(i15);
                HashMap hashMap10 = hashMap;
                String str23 = (String) hashMap10.get(jSONObject5.optString("bookId"));
                if (str23 == null) {
                    i7 = i;
                    jSONArray2 = optJSONArray4;
                    str8 = str4;
                } else {
                    str8 = str4;
                    jSONArray2 = optJSONArray4;
                    i7 = i;
                    backupManager.db.addBookmark(jSONObject5.optString(str8), str23, jSONObject5.optInt("unitIndex", 0), jSONObject5.optDouble("unitProgress", 0.0d), jSONObject5.optDouble(str5, 0.0d), jSONObject5.optString("label", ""), jSONObject5.optString("excerpt", ""), jSONObject5.optLong("createdAt", System.currentTimeMillis()));
                    i16++;
                }
                i15++;
                optJSONArray4 = jSONArray2;
                hashMap = hashMap10;
                str4 = str8;
                i = i7;
            }
            i2 = i;
            str6 = str4;
            hashMap2 = hashMap;
            i3 = i16;
        } else {
            i2 = i;
            str6 = str4;
            hashMap2 = hashMap;
            i3 = 0;
        }
        JSONArray optJSONArray5 = jSONObject.optJSONArray("highlights");
        if (optJSONArray5 != null) {
            int i17 = 0;
            int i18 = 0;
            while (i17 < optJSONArray5.length()) {
                JSONObject jSONObject6 = optJSONArray5.getJSONObject(i17);
                String str24 = (String) hashMap2.get(jSONObject6.optString("bookId"));
                if (str24 == null) {
                    jSONArray = optJSONArray5;
                    i6 = i3;
                    str7 = str2;
                } else {
                    jSONArray = optJSONArray5;
                    str7 = str2;
                    i6 = i3;
                    backupManager.db.saveHighlight(jSONObject6.optString(str6), str24, jSONObject6.optInt("unitIndex", 0), jSONObject6.optString("unitTitle", ""), jSONObject6.optString("quote", ""), jSONObject6.optString("contextPrefix", ""), jSONObject6.optString("contextSuffix", ""), jSONObject6.optString("note", ""), jSONObject6.optString(str3, str7), jSONObject6.optDouble(str5, 0.0d), jSONObject6.optLong("createdAt", System.currentTimeMillis()));
                    i18++;
                }
                i17++;
                optJSONArray5 = jSONArray;
                str2 = str7;
                i3 = i6;
            }
            i4 = i3;
            i5 = i18;
        } else {
            i4 = i3;
            i5 = 0;
        }
        JSONArray optJSONArray6 = jSONObject.optJSONArray("sessions");
        if (optJSONArray6 != null) {
            for (int i19 = 0; i19 < optJSONArray6.length(); i19++) {
                JSONObject jSONObject7 = optJSONArray6.getJSONObject(i19);
                String str25 = (String) hashMap2.get(jSONObject7.optString("bookId"));
                if (str25 == null) {
                    str25 = jSONObject7.optString("bookId");
                }
                backupManager.db.importSessionRow(jSONObject7.optString("dayKey"), str25, jSONObject7.optInt("seconds", 0), jSONObject7.optInt("pagesTurned", 0), jSONObject7.optLong("updatedAt", System.currentTimeMillis()));
            }
        }
        JSONObject optJSONObject = jSONObject.optJSONObject("settings");
        if (optJSONObject != null) {
            Iterator<String> keys = optJSONObject.keys();
            while (keys.hasNext()) {
                String next = keys.next();
                backupManager.db.setSetting(next, optJSONObject.optString(next, ""));
            }
        }
        JSONObject jSONObject8 = new JSONObject();
        int i20 = i2;
        jSONObject8.put("booksImported", i20);
        jSONObject8.put("bookmarksImported", i4);
        jSONObject8.put("highlightsImported", i5);
        backupManager.db.logDiag("info", "backup_imported", "books=" + i20);
        return jSONObject8;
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
