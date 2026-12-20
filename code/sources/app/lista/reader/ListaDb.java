package app.lista.reader;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class ListaDb extends SQLiteOpenHelper {
    private static final String DB_NAME = "lista_library.db";
    private static final int DB_VERSION = 1;
    private static final int MAX_DIAGNOSTICS = 500;

    @Override // android.database.sqlite.SQLiteOpenHelper
    public void onUpgrade(SQLiteDatabase sQLiteDatabase, int i, int i2) {
    }

    public ListaDb(Context context) {
        super(context.getApplicationContext(), DB_NAME, (SQLiteDatabase.CursorFactory) null, DB_VERSION);
    }

    @Override // android.database.sqlite.SQLiteOpenHelper
    public void onConfigure(SQLiteDatabase sQLiteDatabase) {
        super.onConfigure(sQLiteDatabase);
        sQLiteDatabase.setForeignKeyConstraintsEnabled(true);
        sQLiteDatabase.enableWriteAheadLogging();
    }

    @Override // android.database.sqlite.SQLiteOpenHelper
    public void onCreate(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE books (id TEXT PRIMARY KEY,fingerprint TEXT DEFAULT '',title TEXT NOT NULL,author TEXT DEFAULT '',series TEXT DEFAULT '',series_index REAL DEFAULT 0,genres TEXT DEFAULT '',description TEXT DEFAULT '',language TEXT DEFAULT 'ru',publisher TEXT DEFAULT '',pub_year TEXT DEFAULT '',format TEXT NOT NULL,file_name TEXT NOT NULL,file_size INTEGER DEFAULT 0,mime_type TEXT DEFAULT '',storage_mode TEXT NOT NULL DEFAULT 'copy',local_path TEXT DEFAULT '',source_uri TEXT DEFAULT '',source_folder TEXT DEFAULT '',cover_path TEXT DEFAULT '',cover_color TEXT DEFAULT 'pine',total_units INTEGER DEFAULT 1,char_count INTEGER DEFAULT 0,current_unit INTEGER DEFAULT 0,unit_progress REAL DEFAULT 0,overall_progress REAL DEFAULT 0,status TEXT DEFAULT 'unread',favorite INTEGER DEFAULT 0,rating INTEGER DEFAULT 0,markdown_enabled INTEGER DEFAULT 0,rtl_mode INTEGER DEFAULT 0,added_at INTEGER NOT NULL,last_opened_at INTEGER DEFAULT 0,finished_at INTEGER DEFAULT 0,total_read_sec INTEGER DEFAULT 0,is_missing INTEGER DEFAULT 0)");
        sQLiteDatabase.execSQL("CREATE INDEX idx_books_fp ON books(fingerprint)");
        sQLiteDatabase.execSQL("CREATE INDEX idx_books_recent ON books(last_opened_at DESC, added_at DESC)");
        sQLiteDatabase.execSQL("CREATE TABLE collections (id TEXT PRIMARY KEY,name TEXT NOT NULL UNIQUE,color TEXT DEFAULT 'sage',created_at INTEGER NOT NULL)");
        sQLiteDatabase.execSQL("CREATE TABLE book_collections (book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,collection_id TEXT NOT NULL REFERENCES collections(id) ON DELETE CASCADE,PRIMARY KEY (book_id, collection_id))");
        sQLiteDatabase.execSQL("CREATE TABLE bookmarks (id TEXT PRIMARY KEY,book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,unit_index INTEGER NOT NULL,unit_progress REAL DEFAULT 0,overall_progress REAL DEFAULT 0,label TEXT DEFAULT '',excerpt TEXT DEFAULT '',created_at INTEGER NOT NULL)");
        sQLiteDatabase.execSQL("CREATE INDEX idx_bm_book ON bookmarks(book_id, unit_index)");
        sQLiteDatabase.execSQL("CREATE TABLE highlights (id TEXT PRIMARY KEY,book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,unit_index INTEGER NOT NULL,unit_title TEXT DEFAULT '',quote TEXT NOT NULL,context_prefix TEXT DEFAULT '',context_suffix TEXT DEFAULT '',note TEXT DEFAULT '',color TEXT DEFAULT 'sage',overall_progress REAL DEFAULT 0,created_at INTEGER NOT NULL)");
        sQLiteDatabase.execSQL("CREATE INDEX idx_hl_book ON highlights(book_id, unit_index)");
        sQLiteDatabase.execSQL("CREATE TABLE reading_sessions (day_key TEXT NOT NULL,book_id TEXT NOT NULL,seconds INTEGER DEFAULT 0,pages_turned INTEGER DEFAULT 0,updated_at INTEGER NOT NULL,PRIMARY KEY (day_key, book_id))");
        sQLiteDatabase.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY,value TEXT NOT NULL)");
        sQLiteDatabase.execSQL("CREATE TABLE diagnostics (id INTEGER PRIMARY KEY AUTOINCREMENT,ts INTEGER NOT NULL,level TEXT NOT NULL,event TEXT NOT NULL,detail TEXT DEFAULT '')");
        long currentTimeMillis = System.currentTimeMillis();
        insertDefaultCollection(sQLiteDatabase, "col-want", "Хочу прочитать", "sage", currentTimeMillis);
        insertDefaultCollection(sQLiteDatabase, "col-classics", "Классика", "ochre", currentTimeMillis + 1);
    }

    private void insertDefaultCollection(SQLiteDatabase sQLiteDatabase, String str, String str2, String str3, long j) {
        ContentValues contentValues = new ContentValues();
        contentValues.put("id", str);
        contentValues.put("name", str2);
        contentValues.put("color", str3);
        contentValues.put("created_at", Long.valueOf(j));
        sQLiteDatabase.insertWithOnConflict("collections", null, contentValues, 4);
    }

    public synchronized String getSetting(String str, String str2) {
        Cursor rawQuery = getReadableDatabase().rawQuery("SELECT value FROM settings WHERE key=?", new String[]{str});
        try {
            if (!rawQuery.moveToFirst()) {
                return str2;
            }
            return rawQuery.getString(0);
        } finally {
            rawQuery.close();
        }
    }

    public synchronized void setSetting(String str, String str2) {
        SQLiteDatabase writableDatabase = getWritableDatabase();
        ContentValues contentValues = new ContentValues();
        contentValues.put("key", str);
        if (str2 == null) {
            str2 = "";
        }
        contentValues.put("value", str2);
        writableDatabase.insertWithOnConflict("settings", null, contentValues, 5);
    }

    public synchronized JSONObject getAllSettings() {
        JSONObject jSONObject;
        jSONObject = new JSONObject();
        Cursor rawQuery = getReadableDatabase().rawQuery("SELECT key, value FROM settings", null);
        while (rawQuery.moveToNext()) {
            try {
                jSONObject.put(rawQuery.getString(0), rawQuery.getString(DB_VERSION));
            } catch (JSONException unused) {
            } catch (Throwable th) {
                rawQuery.close();
                throw th;
            }
        }
        rawQuery.close();
        return jSONObject;
    }

    public synchronized String findBookIdByFingerprint(String str) {
        if (str != null) {
            if (!str.isEmpty()) {
                Cursor rawQuery = getReadableDatabase().rawQuery("SELECT id FROM books WHERE fingerprint=? LIMIT 1", new String[]{str});
                try {
                    return rawQuery.moveToFirst() ? rawQuery.getString(0) : null;
                } finally {
                    rawQuery.close();
                }
            }
        }
        return null;
    }

    public synchronized String findBookIdBySourceUri(String str) {
        if (str != null) {
            if (!str.isEmpty()) {
                Cursor rawQuery = getReadableDatabase().rawQuery("SELECT id FROM books WHERE source_uri=? LIMIT 1", new String[]{str});
                try {
                    return rawQuery.moveToFirst() ? rawQuery.getString(0) : null;
                } finally {
                    rawQuery.close();
                }
            }
        }
        return null;
    }

    public synchronized String findBookIdByFileNameAndSize(String str, long j) {
        if (str != null) {
            if (!str.isEmpty() && j > 0) {
                Cursor rawQuery = getReadableDatabase().rawQuery("SELECT id FROM books WHERE LOWER(file_name)=LOWER(?) AND file_size=? LIMIT 1", new String[]{str, String.valueOf(j)});
                try {
                    return rawQuery.moveToFirst() ? rawQuery.getString(0) : null;
                } finally {
                    rawQuery.close();
                }
            }
        }
        return null;
    }

    public synchronized void upsertBook(ContentValues contentValues) {
        getWritableDatabase().insertWithOnConflict("books", null, contentValues, 5);
    }

    public synchronized void updateBookFields(String str, ContentValues contentValues) {
        getWritableDatabase().update("books", contentValues, "id=?", new String[]{str});
    }

    public synchronized void deleteBook(String str) {
        getWritableDatabase().delete("books", "id=?", new String[]{str});
    }

    public synchronized int batchDeleteBooks(List<String> list) {
        if (list != null) {
            if (!list.isEmpty()) {
                SQLiteDatabase writableDatabase = getWritableDatabase();
                writableDatabase.beginTransaction();
                try {
                    int i = 0;
                    for (String str : list) {
                        if (str != null && !str.isEmpty()) {
                            i += writableDatabase.delete("books", "id=?", new String[]{str});
                        }
                    }
                    writableDatabase.setTransactionSuccessful();
                    return i;
                } finally {
                    writableDatabase.endTransaction();
                }
            }
        }
        return 0;
    }

    public synchronized int deleteAllBookmarks() {
        return getWritableDatabase().delete("bookmarks", null, null);
    }

    public synchronized void deleteAllBooksAndBookmarks(boolean z) {
        SQLiteDatabase writableDatabase = getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            writableDatabase.delete("bookmarks", null, null);
            writableDatabase.delete("highlights", null, null);
            writableDatabase.delete("book_collections", null, null);
            writableDatabase.delete("books", null, null);
            if (z) {
                writableDatabase.delete("reading_sessions", null, null);
            }
            writableDatabase.setTransactionSuccessful();
        } finally {
            writableDatabase.endTransaction();
        }
    }

    public synchronized JSONObject getBookJson(String str) {
        SQLiteDatabase readableDatabase = getReadableDatabase();
        Cursor rawQuery = readableDatabase.rawQuery("SELECT * FROM books WHERE id=? LIMIT 1", new String[]{str});
        try {
            if (!rawQuery.moveToFirst()) {
                return null;
            }
            JSONObject cursorToBookJson = cursorToBookJson(rawQuery);
            attachBookCounts(readableDatabase, cursorToBookJson, str);
            return cursorToBookJson;
        } finally {
            rawQuery.close();
        }
    }

    public synchronized JSONArray listBooksJson() {
        JSONArray jSONArray;
        jSONArray = new JSONArray();
        SQLiteDatabase readableDatabase = getReadableDatabase();
        HashMap hashMap = new HashMap();
        Cursor rawQuery = readableDatabase.rawQuery("SELECT book_id, collection_id FROM book_collections", null);
        while (rawQuery.moveToNext()) {
            try {
                String string = rawQuery.getString(0);
                String string2 = rawQuery.getString(DB_VERSION);
                List list = (List) hashMap.get(string);
                if (list == null) {
                    list = new ArrayList();
                    hashMap.put(string, list);
                }
                list.add(string2);
            } finally {
            }
        }
        rawQuery.close();
        Map<String, Integer> queryCounts = queryCounts(readableDatabase, "SELECT book_id, COUNT(*) FROM bookmarks GROUP BY book_id");
        Map<String, Integer> queryCounts2 = queryCounts(readableDatabase, "SELECT book_id, COUNT(*) FROM highlights GROUP BY book_id");
        rawQuery = readableDatabase.rawQuery("SELECT * FROM books ORDER BY CASE WHEN last_opened_at > 0 THEN last_opened_at ELSE added_at END DESC", null);
        while (rawQuery.moveToNext()) {
            try {
                JSONObject cursorToBookJson = cursorToBookJson(rawQuery);
                String optString = cursorToBookJson.optString("id");
                JSONArray jSONArray2 = new JSONArray();
                List list2 = (List) hashMap.get(optString);
                if (list2 != null) {
                    Iterator it = list2.iterator();
                    while (it.hasNext()) {
                        jSONArray2.put((String) it.next());
                    }
                }
                try {
                    cursorToBookJson.put("collectionIds", jSONArray2);
                    cursorToBookJson.put("bookmarkCount", queryCounts.containsKey(optString) ? queryCounts.get(optString).intValue() : 0);
                    cursorToBookJson.put("highlightCount", queryCounts2.containsKey(optString) ? queryCounts2.get(optString).intValue() : 0);
                } catch (JSONException unused) {
                }
                jSONArray.put(cursorToBookJson);
            } finally {
            }
        }
        return jSONArray;
    }

    private Map<String, Integer> queryCounts(SQLiteDatabase sQLiteDatabase, String str) {
        HashMap hashMap = new HashMap();
        Cursor rawQuery = sQLiteDatabase.rawQuery(str, null);
        while (rawQuery.moveToNext()) {
            try {
                hashMap.put(rawQuery.getString(0), Integer.valueOf(rawQuery.getInt(DB_VERSION)));
            } finally {
                rawQuery.close();
            }
        }
        return hashMap;
    }

    private void attachBookCounts(SQLiteDatabase sQLiteDatabase, JSONObject jSONObject, String str) {
        try {
            JSONArray jSONArray = new JSONArray();
            Cursor rawQuery = sQLiteDatabase.rawQuery("SELECT collection_id FROM book_collections WHERE book_id=?", new String[]{str});
            while (rawQuery.moveToNext()) {
                try {
                    jSONArray.put(rawQuery.getString(0));
                } catch (Throwable th) {
                    rawQuery.close();
                    throw th;
                }
            }
            rawQuery.close();
            jSONObject.put("collectionIds", jSONArray);
            jSONObject.put("bookmarkCount", scalarInt(sQLiteDatabase, "SELECT COUNT(*) FROM bookmarks WHERE book_id=?", str));
            jSONObject.put("highlightCount", scalarInt(sQLiteDatabase, "SELECT COUNT(*) FROM highlights WHERE book_id=?", str));
        } catch (JSONException unused) {
        }
    }

    private int scalarInt(SQLiteDatabase sQLiteDatabase, String str, String str2) {
        Cursor rawQuery = str2 == null ? sQLiteDatabase.rawQuery(str, null) : sQLiteDatabase.rawQuery(str, new String[]{str2});
        try {
            return rawQuery.moveToFirst() ? rawQuery.getInt(0) : 0;
        } finally {
            rawQuery.close();
        }
    }

    private JSONObject cursorToBookJson(Cursor cursor) {
        String str;
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("id", getStr(cursor, "id"));
            jSONObject.put("fingerprint", getStr(cursor, "fingerprint"));
            jSONObject.put("title", getStr(cursor, "title"));
            jSONObject.put("author", getStr(cursor, "author"));
            jSONObject.put("series", getStr(cursor, "series"));
            jSONObject.put("seriesIndex", getDouble(cursor, "series_index"));
            jSONObject.put("genres", IoUtils.parseStringArray(getStr(cursor, "genres")));
            jSONObject.put("genresText", getStr(cursor, "genres"));
            jSONObject.put("description", getStr(cursor, "description"));
            jSONObject.put("language", getStr(cursor, "language"));
            jSONObject.put("publisher", getStr(cursor, "publisher"));
            jSONObject.put("pubYear", getStr(cursor, "pub_year"));
            jSONObject.put("format", getStr(cursor, "format"));
            jSONObject.put("fileName", getStr(cursor, "file_name"));
            jSONObject.put("fileSize", getLong(cursor, "file_size"));
            jSONObject.put("mimeType", getStr(cursor, "mime_type"));
            jSONObject.put("storageMode", getStr(cursor, "storage_mode"));
            jSONObject.put("localPath", getStr(cursor, "local_path"));
            jSONObject.put("sourceUri", getStr(cursor, "source_uri"));
            jSONObject.put("sourceFolder", getStr(cursor, "source_folder"));
            String str2 = getStr(cursor, "cover_path");
            jSONObject.put("coverPath", str2);
            if (str2.isEmpty()) {
                str = "";
            } else {
                str = "https://appassets.lista.app/cover/" + getStr(cursor, "id") + "?v=" + str2.hashCode();
            }
            jSONObject.put("coverUrl", str);
            jSONObject.put("coverColor", getStr(cursor, "cover_color"));
            jSONObject.put("totalUnits", getInt(cursor, "total_units"));
            jSONObject.put("charCount", getInt(cursor, "char_count"));
            jSONObject.put("currentUnit", getInt(cursor, "current_unit"));
            jSONObject.put("unitProgress", getDouble(cursor, "unit_progress"));
            jSONObject.put("overallProgress", getDouble(cursor, "overall_progress"));
            jSONObject.put("status", getStr(cursor, "status"));
            jSONObject.put("favorite", getInt(cursor, "favorite") == DB_VERSION ? DB_VERSION : false);
            jSONObject.put("rating", getInt(cursor, "rating"));
            jSONObject.put("markdownEnabled", getInt(cursor, "markdown_enabled") == DB_VERSION ? DB_VERSION : false);
            jSONObject.put("rtlMode", getInt(cursor, "rtl_mode") == DB_VERSION ? DB_VERSION : false);
            jSONObject.put("addedAt", getLong(cursor, "added_at"));
            jSONObject.put("lastOpenedAt", getLong(cursor, "last_opened_at"));
            jSONObject.put("finishedAt", getLong(cursor, "finished_at"));
            jSONObject.put("totalReadSec", getInt(cursor, "total_read_sec"));
            jSONObject.put("isMissing", getInt(cursor, "is_missing") == DB_VERSION ? DB_VERSION : false);
        } catch (JSONException unused) {
        }
        return jSONObject;
    }

    public synchronized void saveProgress(String str, int i, double d, double d2, boolean z) {
        SQLiteDatabase writableDatabase = getWritableDatabase();
        long currentTimeMillis = System.currentTimeMillis();
        double max = Math.max(0.0d, Math.min(1.0d, d));
        double max2 = Math.max(0.0d, Math.min(1.0d, d2));
        Cursor rawQuery = writableDatabase.rawQuery("SELECT status FROM books WHERE id=?", new String[]{str});
        try {
            String string = rawQuery.moveToFirst() ? rawQuery.getString(0) : "unread";
            rawQuery.close();
            ContentValues contentValues = new ContentValues();
            contentValues.put("current_unit", Integer.valueOf(Math.max(0, i)));
            contentValues.put("unit_progress", Double.valueOf(max));
            contentValues.put("overall_progress", Double.valueOf(max2));
            if (z) {
                contentValues.put("last_opened_at", Long.valueOf(currentTimeMillis));
            }
            if (max2 >= 0.985d && !"finished".equals(string)) {
                contentValues.put("status", "finished");
                contentValues.put("finished_at", Long.valueOf(currentTimeMillis));
            } else if (max2 > 0.005d && ("unread".equals(string) || "planned".equals(string))) {
                contentValues.put("status", "reading");
            }
            writableDatabase.update("books", contentValues, "id=?", new String[]{str});
        } catch (Throwable th) {
            rawQuery.close();
            throw th;
        }
    }

    public synchronized JSONArray listCollectionsJson() {
        JSONArray jSONArray;
        jSONArray = new JSONArray();
        Cursor rawQuery = getReadableDatabase().rawQuery("SELECT c.id, c.name, c.color, c.created_at, COUNT(bc.book_id) AS cnt FROM collections c LEFT JOIN book_collections bc ON c.id = bc.collection_id GROUP BY c.id ORDER BY c.created_at ASC", null);
        while (rawQuery.moveToNext()) {
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("id", rawQuery.getString(0));
                jSONObject.put("name", rawQuery.getString(DB_VERSION));
                jSONObject.put("color", rawQuery.getString(2));
                jSONObject.put("createdAt", rawQuery.getLong(3));
                jSONObject.put("bookCount", rawQuery.getInt(4));
                jSONArray.put(jSONObject);
            } catch (JSONException unused) {
            } catch (Throwable th) {
                rawQuery.close();
                throw th;
            }
        }
        rawQuery.close();
        return jSONArray;
    }

    public synchronized JSONObject createCollection(String str, String str2) {
        String trim = str == null ? "" : str.trim();
        if (trim.isEmpty()) {
            return null;
        }
        String str3 = "col-" + IoUtils.uuid().substring(0, 8);
        long currentTimeMillis = System.currentTimeMillis();
        ContentValues contentValues = new ContentValues();
        contentValues.put("id", str3);
        contentValues.put("name", trim);
        if (str2 == null || str2.isEmpty()) {
            str2 = "sage";
        }
        contentValues.put("color", str2);
        contentValues.put("created_at", Long.valueOf(currentTimeMillis));
        if (getWritableDatabase().insertWithOnConflict("collections", null, contentValues, 4) == -1) {
            return null;
        }
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("id", str3);
            jSONObject.put("name", trim);
            jSONObject.put("color", contentValues.getAsString("color"));
            jSONObject.put("createdAt", currentTimeMillis);
            jSONObject.put("bookCount", 0);
        } catch (JSONException unused) {
        }
        return jSONObject;
    }

    public synchronized boolean renameCollection(String str, String str2, String str3) {
        String trim = str2 == null ? "" : str2.trim();
        if (trim.isEmpty()) {
            return false;
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("name", trim);
        if (str3 != null && !str3.isEmpty()) {
            contentValues.put("color", str3);
        }
        try {
            return getWritableDatabase().update("collections", contentValues, "id=?", new String[]{str}) > 0 ? DB_VERSION : false;
        } catch (Exception unused) {
            return false;
        }
    }

    public synchronized void deleteCollection(String str) {
        getWritableDatabase().delete("collections", "id=?", new String[]{str});
    }

    public synchronized void setBookCollections(String str, List<String> list) {
        SQLiteDatabase writableDatabase = getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            writableDatabase.delete("book_collections", "book_id=?", new String[]{str});
            if (list != null) {
                for (String str2 : list) {
                    ContentValues contentValues = new ContentValues();
                    contentValues.put("book_id", str);
                    contentValues.put("collection_id", str2);
                    writableDatabase.insertWithOnConflict("book_collections", null, contentValues, 4);
                }
            }
            writableDatabase.setTransactionSuccessful();
        } finally {
            writableDatabase.endTransaction();
        }
    }

    public synchronized void batchUpdateCollections(List<String> list, String str, String str2) {
        if (list != null) {
            if (!list.isEmpty()) {
                SQLiteDatabase writableDatabase = getWritableDatabase();
                writableDatabase.beginTransaction();
                try {
                    for (String str3 : list) {
                        if (str3 != null && !str3.isEmpty()) {
                            if ("move".equals(str2)) {
                                writableDatabase.delete("book_collections", "book_id=?", new String[]{str3});
                                if (str != null && !str.isEmpty()) {
                                    ContentValues contentValues = new ContentValues();
                                    contentValues.put("book_id", str3);
                                    contentValues.put("collection_id", str);
                                    writableDatabase.insertWithOnConflict("book_collections", null, contentValues, 4);
                                }
                            } else if ("remove".equals(str2)) {
                                if (str != null && !str.isEmpty()) {
                                    writableDatabase.delete("book_collections", "book_id=? AND collection_id=?", new String[]{str3, str});
                                } else {
                                    writableDatabase.delete("book_collections", "book_id=?", new String[]{str3});
                                }
                            } else if (str != null && !str.isEmpty()) {
                                ContentValues contentValues2 = new ContentValues();
                                contentValues2.put("book_id", str3);
                                contentValues2.put("collection_id", str);
                                writableDatabase.insertWithOnConflict("book_collections", null, contentValues2, 4);
                            }
                        }
                    }
                    writableDatabase.setTransactionSuccessful();
                } finally {
                    writableDatabase.endTransaction();
                }
            }
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:13:0x002d A[Catch: JSONException -> 0x00b0, all -> 0x00b4, LOOP:0: B:10:0x0027->B:13:0x002d, LOOP_END, TRY_LEAVE, TryCatch #3 {JSONException -> 0x00b0, all -> 0x00b4, blocks: (B:11:0x0027, B:13:0x002d), top: B:10:0x0027, outer: #1 }] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public synchronized JSONArray listBookmarks(String str) {
        JSONArray jSONArray;
        Cursor rawQuery;
        jSONArray = new JSONArray();
        SQLiteDatabase readableDatabase = getReadableDatabase();
        if (str != null && !str.isEmpty()) {
            rawQuery = readableDatabase.rawQuery("SELECT bm.*, b.title AS book_title, b.author AS book_author, b.format AS book_format FROM bookmarks bm JOIN books b ON bm.book_id = b.id WHERE bm.book_id=? ORDER BY bm.unit_index ASC, bm.unit_progress ASC", new String[]{str});
            while (rawQuery.moveToNext()) {
                try {
                    JSONObject jSONObject = new JSONObject();
                    jSONObject.put("id", getStr(rawQuery, "id"));
                    jSONObject.put("bookId", getStr(rawQuery, "book_id"));
                    jSONObject.put("bookTitle", getStr(rawQuery, "book_title"));
                    jSONObject.put("bookAuthor", getStr(rawQuery, "book_author"));
                    jSONObject.put("bookFormat", getStr(rawQuery, "book_format"));
                    jSONObject.put("unitIndex", getInt(rawQuery, "unit_index"));
                    jSONObject.put("unitProgress", getDouble(rawQuery, "unit_progress"));
                    jSONObject.put("overallProgress", getDouble(rawQuery, "overall_progress"));
                    jSONObject.put("label", getStr(rawQuery, "label"));
                    jSONObject.put("excerpt", getStr(rawQuery, "excerpt"));
                    jSONObject.put("createdAt", getLong(rawQuery, "created_at"));
                    jSONArray.put(jSONObject);
                } catch (JSONException unused) {
                } catch (Throwable th) {
                    rawQuery.close();
                    throw th;
                }
            }
            rawQuery.close();
        }
        rawQuery = readableDatabase.rawQuery("SELECT bm.*, b.title AS book_title, b.author AS book_author, b.format AS book_format FROM bookmarks bm JOIN books b ON bm.book_id = b.id ORDER BY bm.created_at DESC", null);
        while (rawQuery.moveToNext()) {
        }
        rawQuery.close();
        return jSONArray;
    }

    /* JADX WARN: Code restructure failed: missing block: B:28:0x0007, code lost:
    
        if (r4.isEmpty() != false) goto L6;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public synchronized JSONObject addBookmark(String str, String str2, int i, double d, double d2, String str3, String str4, long j) {
        JSONObject jSONObject;
        if (str != null) {
        }
        str = IoUtils.uuid();
        if (j <= 0) {
            j = System.currentTimeMillis();
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("id", str);
        contentValues.put("book_id", str2);
        contentValues.put("unit_index", Integer.valueOf(i));
        contentValues.put("unit_progress", Double.valueOf(d));
        contentValues.put("overall_progress", Double.valueOf(d2));
        contentValues.put("label", str3 == null ? "" : str3.trim());
        contentValues.put("excerpt", str4 == null ? "" : str4.trim());
        contentValues.put("created_at", Long.valueOf(j));
        getWritableDatabase().insertWithOnConflict("bookmarks", null, contentValues, 5);
        jSONObject = new JSONObject();
        try {
            jSONObject.put("id", str);
            jSONObject.put("bookId", str2);
            jSONObject.put("unitIndex", i);
            jSONObject.put("unitProgress", d);
            jSONObject.put("overallProgress", d2);
            jSONObject.put("label", contentValues.getAsString("label"));
            jSONObject.put("excerpt", contentValues.getAsString("excerpt"));
            jSONObject.put("createdAt", j);
        } catch (JSONException unused) {
        }
        return jSONObject;
    }

    public synchronized void deleteBookmark(String str) {
        getWritableDatabase().delete("bookmarks", "id=?", new String[]{str});
    }

    /* JADX WARN: Removed duplicated region for block: B:13:0x002d A[Catch: JSONException -> 0x00c6, all -> 0x00ca, LOOP:0: B:10:0x0027->B:13:0x002d, LOOP_END, TRY_LEAVE, TryCatch #3 {JSONException -> 0x00c6, all -> 0x00ca, blocks: (B:11:0x0027, B:13:0x002d), top: B:10:0x0027, outer: #0 }] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public synchronized JSONArray listHighlights(String str) {
        JSONArray jSONArray;
        Cursor rawQuery;
        jSONArray = new JSONArray();
        SQLiteDatabase readableDatabase = getReadableDatabase();
        if (str != null && !str.isEmpty()) {
            rawQuery = readableDatabase.rawQuery("SELECT h.*, b.title AS book_title, b.author AS book_author FROM highlights h JOIN books b ON h.book_id = b.id WHERE h.book_id=? ORDER BY h.unit_index ASC, h.created_at ASC", new String[]{str});
            while (rawQuery.moveToNext()) {
                try {
                    JSONObject jSONObject = new JSONObject();
                    jSONObject.put("id", getStr(rawQuery, "id"));
                    jSONObject.put("bookId", getStr(rawQuery, "book_id"));
                    jSONObject.put("bookTitle", getStr(rawQuery, "book_title"));
                    jSONObject.put("bookAuthor", getStr(rawQuery, "book_author"));
                    jSONObject.put("unitIndex", getInt(rawQuery, "unit_index"));
                    jSONObject.put("unitTitle", getStr(rawQuery, "unit_title"));
                    jSONObject.put("quote", getStr(rawQuery, "quote"));
                    jSONObject.put("contextPrefix", getStr(rawQuery, "context_prefix"));
                    jSONObject.put("contextSuffix", getStr(rawQuery, "context_suffix"));
                    jSONObject.put("note", getStr(rawQuery, "note"));
                    jSONObject.put("color", getStr(rawQuery, "color"));
                    jSONObject.put("overallProgress", getDouble(rawQuery, "overall_progress"));
                    jSONObject.put("createdAt", getLong(rawQuery, "created_at"));
                    jSONArray.put(jSONObject);
                } catch (JSONException unused) {
                } catch (Throwable th) {
                    rawQuery.close();
                    throw th;
                }
            }
            rawQuery.close();
        }
        rawQuery = readableDatabase.rawQuery("SELECT h.*, b.title AS book_title, b.author AS book_author FROM highlights h JOIN books b ON h.book_id = b.id ORDER BY h.created_at DESC", null);
        while (rawQuery.moveToNext()) {
        }
        rawQuery.close();
        return jSONArray;
    }

    /* JADX WARN: Can't wrap try/catch for region: R(21:(3:46|47|(1:49)(20:50|5|(1:7)(1:45)|8|(1:10)(1:44)|11|(1:13)(1:43)|14|(1:16)(1:42)|17|(1:19)(1:41)|20|(1:22)(1:40)|23|(5:28|29|30|31|32)|39|29|30|31|32))|4|5|(0)(0)|8|(0)(0)|11|(0)(0)|14|(0)(0)|17|(0)(0)|20|(0)(0)|23|(6:25|28|29|30|31|32)|39|29|30|31|32) */
    /* JADX WARN: Removed duplicated region for block: B:10:0x003a  */
    /* JADX WARN: Removed duplicated region for block: B:13:0x0045  */
    /* JADX WARN: Removed duplicated region for block: B:16:0x0053  */
    /* JADX WARN: Removed duplicated region for block: B:19:0x005e  */
    /* JADX WARN: Removed duplicated region for block: B:22:0x006a  */
    /* JADX WARN: Removed duplicated region for block: B:40:0x006d A[Catch: all -> 0x0109, TryCatch #1 {, blocks: (B:47:0x0004, B:8:0x001e, B:11:0x003e, B:14:0x004c, B:17:0x0057, B:20:0x0063, B:23:0x0071, B:25:0x0078, B:29:0x0084, B:31:0x00a9, B:40:0x006d, B:43:0x0048, B:45:0x001a, B:4:0x000d), top: B:46:0x0004 }] */
    /* JADX WARN: Removed duplicated region for block: B:41:0x0061  */
    /* JADX WARN: Removed duplicated region for block: B:42:0x0056  */
    /* JADX WARN: Removed duplicated region for block: B:43:0x0048 A[Catch: all -> 0x0109, TryCatch #1 {, blocks: (B:47:0x0004, B:8:0x001e, B:11:0x003e, B:14:0x004c, B:17:0x0057, B:20:0x0063, B:23:0x0071, B:25:0x0078, B:29:0x0084, B:31:0x00a9, B:40:0x006d, B:43:0x0048, B:45:0x001a, B:4:0x000d), top: B:46:0x0004 }] */
    /* JADX WARN: Removed duplicated region for block: B:44:0x003d  */
    /* JADX WARN: Removed duplicated region for block: B:45:0x001a A[Catch: all -> 0x0109, TryCatch #1 {, blocks: (B:47:0x0004, B:8:0x001e, B:11:0x003e, B:14:0x004c, B:17:0x0057, B:20:0x0063, B:23:0x0071, B:25:0x0078, B:29:0x0084, B:31:0x00a9, B:40:0x006d, B:43:0x0048, B:45:0x001a, B:4:0x000d), top: B:46:0x0004 }] */
    /* JADX WARN: Removed duplicated region for block: B:7:0x0017  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public synchronized JSONObject saveHighlight(String str, String str2, int i, String str3, String str4, String str5, String str6, String str7, String str8, double d, long j) {
        String str9;
        String str10;
        JSONObject jSONObject;
        if (str != null) {
            if (!str.isEmpty()) {
                str9 = str;
                long currentTimeMillis = j <= 0 ? j : System.currentTimeMillis();
                ContentValues contentValues = new ContentValues();
                contentValues.put("id", str9);
                contentValues.put("book_id", str2);
                contentValues.put("unit_index", Integer.valueOf(i));
                contentValues.put("unit_title", str3 != null ? "" : str3);
                contentValues.put("quote", str4 != null ? "" : str4.trim());
                contentValues.put("context_prefix", str5 != null ? "" : str5);
                contentValues.put("context_suffix", str6 != null ? "" : str6);
                contentValues.put("note", str7 != null ? "" : str7.trim());
                if (str8 != null && !str8.isEmpty()) {
                    str10 = str8;
                    contentValues.put("color", str10);
                    contentValues.put("overall_progress", Double.valueOf(d));
                    contentValues.put("created_at", Long.valueOf(currentTimeMillis));
                    getWritableDatabase().insertWithOnConflict("highlights", null, contentValues, 5);
                    jSONObject = new JSONObject();
                    jSONObject.put("id", str9);
                    jSONObject.put("bookId", str2);
                    jSONObject.put("unitIndex", i);
                    jSONObject.put("unitTitle", contentValues.getAsString("unit_title"));
                    jSONObject.put("quote", contentValues.getAsString("quote"));
                    jSONObject.put("contextPrefix", contentValues.getAsString("context_prefix"));
                    jSONObject.put("contextSuffix", contentValues.getAsString("context_suffix"));
                    jSONObject.put("note", contentValues.getAsString("note"));
                    jSONObject.put("color", contentValues.getAsString("color"));
                    jSONObject.put("overallProgress", d);
                    jSONObject.put("createdAt", currentTimeMillis);
                }
                str10 = "sage";
                contentValues.put("color", str10);
                contentValues.put("overall_progress", Double.valueOf(d));
                contentValues.put("created_at", Long.valueOf(currentTimeMillis));
                getWritableDatabase().insertWithOnConflict("highlights", null, contentValues, 5);
                jSONObject = new JSONObject();
                jSONObject.put("id", str9);
                jSONObject.put("bookId", str2);
                jSONObject.put("unitIndex", i);
                jSONObject.put("unitTitle", contentValues.getAsString("unit_title"));
                jSONObject.put("quote", contentValues.getAsString("quote"));
                jSONObject.put("contextPrefix", contentValues.getAsString("context_prefix"));
                jSONObject.put("contextSuffix", contentValues.getAsString("context_suffix"));
                jSONObject.put("note", contentValues.getAsString("note"));
                jSONObject.put("color", contentValues.getAsString("color"));
                jSONObject.put("overallProgress", d);
                jSONObject.put("createdAt", currentTimeMillis);
            }
        }
        str9 = IoUtils.uuid();
        if (j <= 0) {
        }
        ContentValues contentValues2 = new ContentValues();
        contentValues2.put("id", str9);
        contentValues2.put("book_id", str2);
        contentValues2.put("unit_index", Integer.valueOf(i));
        contentValues2.put("unit_title", str3 != null ? "" : str3);
        contentValues2.put("quote", str4 != null ? "" : str4.trim());
        contentValues2.put("context_prefix", str5 != null ? "" : str5);
        contentValues2.put("context_suffix", str6 != null ? "" : str6);
        contentValues2.put("note", str7 != null ? "" : str7.trim());
        if (str8 != null) {
            str10 = str8;
            contentValues2.put("color", str10);
            contentValues2.put("overall_progress", Double.valueOf(d));
            contentValues2.put("created_at", Long.valueOf(currentTimeMillis));
            getWritableDatabase().insertWithOnConflict("highlights", null, contentValues2, 5);
            jSONObject = new JSONObject();
            jSONObject.put("id", str9);
            jSONObject.put("bookId", str2);
            jSONObject.put("unitIndex", i);
            jSONObject.put("unitTitle", contentValues2.getAsString("unit_title"));
            jSONObject.put("quote", contentValues2.getAsString("quote"));
            jSONObject.put("contextPrefix", contentValues2.getAsString("context_prefix"));
            jSONObject.put("contextSuffix", contentValues2.getAsString("context_suffix"));
            jSONObject.put("note", contentValues2.getAsString("note"));
            jSONObject.put("color", contentValues2.getAsString("color"));
            jSONObject.put("overallProgress", d);
            jSONObject.put("createdAt", currentTimeMillis);
        }
        str10 = "sage";
        contentValues2.put("color", str10);
        contentValues2.put("overall_progress", Double.valueOf(d));
        contentValues2.put("created_at", Long.valueOf(currentTimeMillis));
        getWritableDatabase().insertWithOnConflict("highlights", null, contentValues2, 5);
        jSONObject = new JSONObject();
        jSONObject.put("id", str9);
        jSONObject.put("bookId", str2);
        jSONObject.put("unitIndex", i);
        jSONObject.put("unitTitle", contentValues2.getAsString("unit_title"));
        jSONObject.put("quote", contentValues2.getAsString("quote"));
        jSONObject.put("contextPrefix", contentValues2.getAsString("context_prefix"));
        jSONObject.put("contextSuffix", contentValues2.getAsString("context_suffix"));
        jSONObject.put("note", contentValues2.getAsString("note"));
        jSONObject.put("color", contentValues2.getAsString("color"));
        jSONObject.put("overallProgress", d);
        jSONObject.put("createdAt", currentTimeMillis);
        return jSONObject;
    }

    public synchronized void updateHighlight(String str, String str2, String str3) {
        ContentValues contentValues = new ContentValues();
        if (str2 != null) {
            contentValues.put("note", str2.trim());
        }
        if (str3 != null && !str3.isEmpty()) {
            contentValues.put("color", str3);
        }
        getWritableDatabase().update("highlights", contentValues, "id=?", new String[]{str});
    }

    public synchronized void deleteHighlight(String str) {
        getWritableDatabase().delete("highlights", "id=?", new String[]{str});
    }

    public synchronized void recordReadingSession(String str, int i, int i2) {
        int i3;
        int i4;
        boolean z;
        if (str != null) {
            if (!str.isEmpty()) {
                if (i > 0 || i2 > 0) {
                    int max = Math.max(0, i);
                    int max2 = Math.max(0, i2);
                    String format = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                    long currentTimeMillis = System.currentTimeMillis();
                    SQLiteDatabase writableDatabase = getWritableDatabase();
                    writableDatabase.beginTransaction();
                    try {
                        Cursor rawQuery = writableDatabase.rawQuery("SELECT seconds, pages_turned FROM reading_sessions WHERE day_key=? AND book_id=? LIMIT 1", new String[]{format, str});
                        try {
                            if (rawQuery.moveToFirst()) {
                                i3 = rawQuery.getInt(0);
                                i4 = rawQuery.getInt(DB_VERSION);
                                z = DB_VERSION;
                            } else {
                                i3 = 0;
                                i4 = 0;
                                z = false;
                            }
                            rawQuery.close();
                            ContentValues contentValues = new ContentValues();
                            contentValues.put("seconds", Integer.valueOf(i3 + max));
                            contentValues.put("pages_turned", Integer.valueOf(i4 + max2));
                            contentValues.put("updated_at", Long.valueOf(currentTimeMillis));
                            if (z) {
                                writableDatabase.update("reading_sessions", contentValues, "day_key=? AND book_id=?", new String[]{format, str});
                            } else {
                                contentValues.put("day_key", format);
                                contentValues.put("book_id", str);
                                writableDatabase.insert("reading_sessions", null, contentValues);
                            }
                            if (max > 0) {
                                writableDatabase.execSQL("UPDATE books SET total_read_sec = COALESCE(total_read_sec, 0) + ? WHERE id = ?", new Object[]{Integer.valueOf(max), str});
                            }
                            writableDatabase.setTransactionSuccessful();
                        } catch (Throwable th) {
                            rawQuery.close();
                            throw th;
                        }
                    } finally {
                        writableDatabase.endTransaction();
                    }
                }
            }
        }
    }

    public synchronized void importSessionRow(String str, String str2, int i, int i2, long j) {
        int i3;
        boolean z;
        long j2;
        int i4;
        if (str != null) {
            if (!str.isEmpty() && str2 != null && !str2.isEmpty()) {
                int max = Math.max(0, i);
                int max2 = Math.max(0, i2);
                SQLiteDatabase writableDatabase = getWritableDatabase();
                writableDatabase.beginTransaction();
                try {
                    Cursor rawQuery = writableDatabase.rawQuery("SELECT seconds, pages_turned, updated_at FROM reading_sessions WHERE day_key=? AND book_id=? LIMIT 1", new String[]{str, str2});
                    try {
                        if (rawQuery.moveToFirst()) {
                            i3 = rawQuery.getInt(0);
                            i4 = rawQuery.getInt(DB_VERSION);
                            j2 = rawQuery.getLong(2);
                            z = DB_VERSION;
                        } else {
                            i3 = 0;
                            z = false;
                            j2 = 0;
                            i4 = 0;
                        }
                        rawQuery.close();
                        ContentValues contentValues = new ContentValues();
                        contentValues.put("seconds", Integer.valueOf(Math.max(i3, max)));
                        contentValues.put("pages_turned", Integer.valueOf(Math.max(i4, max2)));
                        contentValues.put("updated_at", Long.valueOf(Math.max(j2, j)));
                        if (z) {
                            writableDatabase.update("reading_sessions", contentValues, "day_key=? AND book_id=?", new String[]{str, str2});
                        } else {
                            contentValues.put("day_key", str);
                            contentValues.put("book_id", str2);
                            writableDatabase.insert("reading_sessions", null, contentValues);
                        }
                        writableDatabase.setTransactionSuccessful();
                    } catch (Throwable th) {
                        rawQuery.close();
                        throw th;
                    }
                } finally {
                    writableDatabase.endTransaction();
                }
            }
        }
    }

    public synchronized JSONArray dumpAllSessions() {
        JSONArray jSONArray;
        jSONArray = new JSONArray();
        Cursor rawQuery = getReadableDatabase().rawQuery("SELECT day_key, book_id, seconds, pages_turned, updated_at FROM reading_sessions", null);
        while (rawQuery.moveToNext()) {
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("dayKey", rawQuery.getString(0));
                jSONObject.put("bookId", rawQuery.getString(DB_VERSION));
                jSONObject.put("seconds", rawQuery.getInt(2));
                jSONObject.put("pagesTurned", rawQuery.getInt(3));
                jSONObject.put("updatedAt", rawQuery.getLong(4));
                jSONArray.put(jSONObject);
            } catch (JSONException unused) {
            } catch (Throwable th) {
                rawQuery.close();
                throw th;
            }
        }
        rawQuery.close();
        return jSONArray;
    }

    public synchronized JSONObject getStatsSummary() {
        JSONObject jSONObject;
        Integer num;
        jSONObject = new JSONObject();
        SQLiteDatabase readableDatabase = getReadableDatabase();
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        String format = simpleDateFormat.format(new Date());
        int i = 30;
        try {
            try {
                i = Math.max(5, Integer.parseInt(getSetting("dailyGoalMin", "30")));
            } catch (JSONException unused) {
            }
        } catch (Exception unused2) {
        }
        HashMap hashMap = new HashMap();
        HashMap hashMap2 = new HashMap();
        Cursor rawQuery = readableDatabase.rawQuery("SELECT day_key, SUM(seconds), SUM(pages_turned) FROM reading_sessions GROUP BY day_key ORDER BY day_key DESC", null);
        int i2 = 0;
        int i3 = 0;
        int i4 = 0;
        while (rawQuery.moveToNext()) {
            try {
                String string = rawQuery.getString(i2);
                int i5 = rawQuery.getInt(DB_VERSION);
                int i6 = rawQuery.getInt(2);
                hashMap.put(string, Integer.valueOf(i5));
                hashMap2.put(string, Integer.valueOf(i6));
                i3 += i5;
                i4 += i6;
                i2 = 0;
            } finally {
            }
        }
        rawQuery.close();
        int intValue = hashMap.containsKey(format) ? ((Integer) hashMap.get(format)).intValue() : 0;
        int intValue2 = hashMap2.containsKey(format) ? ((Integer) hashMap2.get(format)).intValue() : 0;
        Calendar calendar = Calendar.getInstance();
        if (intValue < 60) {
            calendar.add(6, -1);
        }
        int i7 = 0;
        int i8 = 0;
        for (int i9 = 60; i7 < 365 && (num = (Integer) hashMap.get(simpleDateFormat.format(calendar.getTime()))) != null && num.intValue() >= i9; i9 = 60) {
            i8 += DB_VERSION;
            calendar.add(6, -1);
            i7 += DB_VERSION;
        }
        JSONArray jSONArray = new JSONArray();
        String[] strArr = {"Вс", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб"};
        int i10 = 6;
        while (i10 >= 0) {
            Calendar calendar2 = Calendar.getInstance();
            int i11 = i8;
            int i12 = i4;
            calendar2.add(6, -i10);
            String format2 = simpleDateFormat.format(calendar2.getTime());
            JSONObject jSONObject2 = new JSONObject();
            SimpleDateFormat simpleDateFormat2 = simpleDateFormat;
            jSONObject2.put("dayKey", format2);
            int i13 = i3;
            jSONObject2.put("label", strArr[calendar2.get(7) - DB_VERSION]);
            jSONObject2.put("seconds", hashMap.containsKey(format2) ? ((Integer) hashMap.get(format2)).intValue() : 0);
            jSONObject2.put("pages", hashMap2.containsKey(format2) ? ((Integer) hashMap2.get(format2)).intValue() : 0);
            jSONObject2.put("isToday", i10 == 0);
            jSONArray.put(jSONObject2);
            i10--;
            i8 = i11;
            i4 = i12;
            simpleDateFormat = simpleDateFormat2;
            i3 = i13;
        }
        int i14 = i8;
        int i15 = i3;
        int i16 = i4;
        JSONArray jSONArray2 = new JSONArray();
        rawQuery = readableDatabase.rawQuery("SELECT id, title, author, total_read_sec, overall_progress, status, cover_color FROM books WHERE total_read_sec > 0 ORDER BY total_read_sec DESC LIMIT 5", null);
        while (rawQuery.moveToNext()) {
            try {
                JSONObject jSONObject3 = new JSONObject();
                jSONObject3.put("id", rawQuery.getString(0));
                jSONObject3.put("title", rawQuery.getString(DB_VERSION));
                jSONObject3.put("author", rawQuery.getString(2));
                jSONObject3.put("seconds", rawQuery.getInt(3));
                jSONObject3.put("progress", rawQuery.getDouble(4));
                jSONObject3.put("status", rawQuery.getString(5));
                jSONObject3.put("coverColor", rawQuery.getString(6));
                jSONArray2.put(jSONObject3);
            } finally {
            }
        }
        rawQuery.close();
        jSONObject.put("dailyGoalMin", i);
        jSONObject.put("todaySec", intValue);
        jSONObject.put("todayPages", intValue2);
        jSONObject.put("totalSec", i15);
        jSONObject.put("totalPages", i16);
        jSONObject.put("streakDays", i14);
        jSONObject.put("activeDays", hashMap.size());
        jSONObject.put("totalBooks", scalarInt(readableDatabase, "SELECT COUNT(*) FROM books", null));
        jSONObject.put("readingBooks", scalarInt(readableDatabase, "SELECT COUNT(*) FROM books WHERE status='reading'", null));
        jSONObject.put("finishedBooks", scalarInt(readableDatabase, "SELECT COUNT(*) FROM books WHERE status='finished'", null));
        jSONObject.put("totalQuotes", scalarInt(readableDatabase, "SELECT COUNT(*) FROM highlights", null));
        jSONObject.put("totalBookmarks", scalarInt(readableDatabase, "SELECT COUNT(*) FROM bookmarks", null));
        jSONObject.put("week", jSONArray);
        jSONObject.put("topBooks", jSONArray2);
        return jSONObject;
    }

    public synchronized boolean isDiagnosticsEnabled() {
        return "1".equals(getSetting("diagnosticsEnabled", "0"));
    }

    public synchronized void logDiag(String str, String str2, String str3) {
        if (isDiagnosticsEnabled()) {
            SQLiteDatabase writableDatabase = getWritableDatabase();
            ContentValues contentValues = new ContentValues();
            contentValues.put("ts", Long.valueOf(System.currentTimeMillis()));
            if (str == null) {
                str = "info";
            }
            contentValues.put("level", str);
            if (str2 == null) {
                str2 = "event";
            }
            contentValues.put("event", str2);
            if (str3 == null) {
                str3 = "";
            }
            contentValues.put("detail", str3);
            writableDatabase.insert("diagnostics", null, contentValues);
            writableDatabase.execSQL("DELETE FROM diagnostics WHERE id NOT IN (SELECT id FROM diagnostics ORDER BY id DESC LIMIT ?)", new Object[]{Integer.valueOf(MAX_DIAGNOSTICS)});
        }
    }

    public synchronized int countDiag() {
        return scalarInt(getReadableDatabase(), "SELECT COUNT(*) FROM diagnostics", null);
    }

    public synchronized JSONArray listDiag() {
        JSONArray jSONArray;
        jSONArray = new JSONArray();
        Cursor rawQuery = getReadableDatabase().rawQuery("SELECT ts, level, event, detail FROM diagnostics ORDER BY id DESC LIMIT 200", null);
        while (rawQuery.moveToNext()) {
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("ts", rawQuery.getLong(0));
                jSONObject.put("level", rawQuery.getString(DB_VERSION));
                jSONObject.put("event", rawQuery.getString(2));
                jSONObject.put("detail", rawQuery.getString(3));
                jSONArray.put(jSONObject);
            } catch (JSONException unused) {
            } catch (Throwable th) {
                rawQuery.close();
                throw th;
            }
        }
        rawQuery.close();
        return jSONArray;
    }

    public synchronized void clearDiag() {
        getWritableDatabase().delete("diagnostics", null, null);
    }

    private static String getStr(Cursor cursor, String str) {
        int columnIndex = cursor.getColumnIndex(str);
        return (columnIndex < 0 || cursor.isNull(columnIndex)) ? "" : cursor.getString(columnIndex);
    }

    private static int getInt(Cursor cursor, String str) {
        int columnIndex = cursor.getColumnIndex(str);
        if (columnIndex < 0 || cursor.isNull(columnIndex)) {
            return 0;
        }
        return cursor.getInt(columnIndex);
    }

    private static long getLong(Cursor cursor, String str) {
        int columnIndex = cursor.getColumnIndex(str);
        if (columnIndex < 0 || cursor.isNull(columnIndex)) {
            return 0L;
        }
        return cursor.getLong(columnIndex);
    }

    private static double getDouble(Cursor cursor, String str) {
        int columnIndex = cursor.getColumnIndex(str);
        if (columnIndex < 0 || cursor.isNull(columnIndex)) {
            return 0.0d;
        }
        return cursor.getDouble(columnIndex);
    }
}
