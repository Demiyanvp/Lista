package app.lista.reader;

import android.content.ContentValues;
import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/**
 * Regression for the "Цитаты (0) / Закладки (0)" bug on the global
 * "Избранные мысли" tab: listHighlights("") and listBookmarks("") used to
 * return an empty array while per-book queries worked.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ListaQuotesTest {

    private Context ctx;
    private ListaDb db;

    @Before
    public void setUp() {
        ctx = RuntimeEnvironment.getApplication();
        db = new ListaDb(ctx);
        addBook("book-a", "Книга А");
        addBook("book-b", "Книга Б");
        db.saveHighlight("hl-a", "book-a", 0, "Глава 1", "Цитата из А",
                "", "", "заметка", "peach", 0.1, 1000L);
        db.saveHighlight("hl-b", "book-b", 0, "Глава 2", "Цитата из Б",
                "", "", "", "sage", 0.2, 2000L);
        db.addBookmark("bm-a", "book-a", 0, 0.1, 0.1, "Метка А", "", 1000L);
        db.addBookmark("bm-b", "book-b", 0, 0.2, 0.2, "Метка Б", "", 2000L);
    }

    @After
    public void tearDown() {
        try { db.close(); } catch (Exception ignored) {}
    }

    private void addBook(String id, String title) {
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("title", title);
        cv.put("format", "txt");
        cv.put("file_name", id + ".txt");
        cv.put("storage_mode", "copy");
        cv.put("local_path", id + ".txt");
        cv.put("added_at", System.currentTimeMillis());
        db.upsertBook(cv);
    }

    @Test
    public void globalHighlightsContainEveryBook() throws Exception {
        JSONArray all = db.listHighlights("");
        assertEquals("global highlights must include quotes from all books", 2, all.length());
        JSONObject first = all.getJSONObject(0);
        assertEquals("hl-b", first.optString("id"));
        assertEquals("Цитата из Б", first.optString("quote"));
        assertEquals("Книга Б", first.optString("bookTitle"));
        assertEquals("sage", first.optString("color"));

        JSONArray one = db.listHighlights("book-a");
        assertEquals("per-book highlights must not be duplicated", 1, one.length());
        assertEquals("hl-a", one.getJSONObject(0).optString("id"));
        assertEquals("Книга А", one.getJSONObject(0).optString("bookTitle"));
        assertEquals("заметка", one.getJSONObject(0).optString("note"));
    }

    @Test
    public void globalBookmarksContainEveryBook() throws Exception {
        JSONArray all = db.listBookmarks("");
        assertEquals("global bookmarks must include entries from all books", 2, all.length());
        assertEquals("Метка Б", all.getJSONObject(0).optString("label"));
        assertEquals("Книга Б", all.getJSONObject(0).optString("bookTitle"));

        JSONArray one = db.listBookmarks("book-a");
        assertEquals("per-book bookmarks must not be duplicated", 1, one.length());
        assertEquals("Метка А", one.getJSONObject(0).optString("label"));
    }

    @Test
    public void bridgeReturnsGlobalHighlightsAndBookmarks() throws Exception {
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            ListaBridge bridge = new ListaBridge(new MainActivity(), db,
                    new BookStorage(ctx, db), null, null, null, executor);
            JSONObject hlReq = new JSONObject().put("action", "listHighlights").put("bookId", "");
            JSONArray highlights = (JSONArray) bridge.dispatch("listHighlights", hlReq);
            assertEquals("bridge listHighlights('') must return all quotes", 2, highlights.length());

            JSONObject bmReq = new JSONObject().put("action", "listBookmarks").put("bookId", "");
            JSONArray bookmarks = (JSONArray) bridge.dispatch("listBookmarks", bmReq);
            assertEquals("bridge listBookmarks('') must return all bookmarks", 2, bookmarks.length());
        } finally {
            executor.shutdownNow();
        }
    }
}
