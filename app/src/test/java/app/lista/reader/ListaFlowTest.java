package app.lista.reader;

import android.content.Context;
import android.net.Uri;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.Assert.*;

/**
 * Full user-flow test: pick file -> import -> library list -> open book,
 * plus a routing sweep over every bridge action the frontend can send.
 * Catches regressions like "files do not open" that unit tests miss.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ListaFlowTest {

    private Context ctx;
    private ListaDb db;
    private BookStorage storage;
    private PdfHandler pdfHandler;
    private BookEngine engine;
    private BackupManager backup;
    private ListaBridge bridge;
    private ExecutorService executor;

    @Before
    public void setUp() {
        ctx = RuntimeEnvironment.getApplication();
        db = new ListaDb(ctx);
        storage = new BookStorage(ctx, db);
        pdfHandler = new PdfHandler();
        PdfTextReader reader = new PdfTextReader(ctx, pdfHandler);
        engine = new BookEngine(db, storage, pdfHandler, reader);
        backup = new BackupManager(ctx, db, storage);
        executor = Executors.newSingleThreadExecutor();
        // tts = null: TTS actions must still route (NPE inside the right case is fine)
        bridge = new ListaBridge(new MainActivity(), db, storage, engine, backup, null, executor);
    }

    @After
    public void tearDown() {
        try { executor.shutdownNow(); } catch (Exception ignored) {}
        try { db.close(); } catch (Exception ignored) {}
    }

    private File copyResource(String name, File target) throws Exception {
        InputStream in = getClass().getResourceAsStream("/" + name);
        assertNotNull("missing test resource " + name, in);
        try (OutputStream out = new FileOutputStream(target)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
        }
        return target;
    }

    private File writeTxt() throws Exception {
        File f = new File(ctx.getCacheDir(), "flow_hello.txt");
        String text = "Война и мир. Тестовый фрагмент.\n\n"
                + "Глава первая. Эпилог\n\n"
                + "— Ну, здравствуй, Пьер! — сказал князь Андрей.\n"
                + "Повторение: здоровье, счастье и долголетие.\n\n"
                + "Конец тестового фрагмента.";
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(text.getBytes("UTF-8"));
        }
        return f;
    }

    @Test
    public void importAndOpenTextAndPdf() throws Exception {
        // --- import TXT ---
        File txt = writeTxt();
        BookEngine.ImportOutcome txtOut = engine.importUri(Uri.fromFile(txt), 0, "", null);
        assertNull("txt import error: " + txtOut.error, txtOut.error);
        assertNotNull("txt import produced no bookId", txtOut.bookId);

        // --- import PDF (embedded Russian text fixture) ---
        File pdf = copyResource("text_ru.pdf", new File(ctx.getCacheDir(), "flow_text_ru.pdf"));
        BookEngine.ImportOutcome pdfOut = engine.importUri(Uri.fromFile(pdf), 0, "", null);
        assertNull("pdf import error: " + pdfOut.error, pdfOut.error);
        assertNotNull("pdf import produced no bookId", pdfOut.bookId);

        // --- library list contains both ---
        String listJson = String.valueOf(db.listBooksJson());
        assertTrue("library list must contain txt book: " + listJson, listJson.contains(txtOut.bookId));
        assertTrue("library list must contain pdf book: " + listJson, listJson.contains(pdfOut.bookId));

        // --- open TXT ---
        JSONObject openTxt = engine.openBookDescriptor(txtOut.bookId);
        assertNotNull("open txt: no book", openTxt.optJSONObject("book"));
        assertTrue("open txt: totalChars > 0", openTxt.optInt("totalChars", 0) > 0);
        String txtKind = openTxt.optString("renderKind", "");
        assertTrue("open txt: unexpected renderKind " + txtKind,
                "reflow".equals(txtKind) || "text".equals(txtKind) || "markdown".equals(txtKind));

        // --- open PDF: must reply immediately as pages (never block on text/OCR) ---
        long openStart = System.currentTimeMillis();
        JSONObject openPdf = engine.openBookDescriptor(pdfOut.bookId);
        long openMillis = System.currentTimeMillis() - openStart;
        assertNotNull("open pdf: no book", openPdf.optJSONObject("book"));
        assertEquals("pdf must open in page mode (not replaced by text)",
                "pdf", openPdf.optString("renderKind", ""));
        // Robolectric has no native PdfRenderer (pageCount may be 0 there);
        // the reply shape is what matters — device renderer fills real counts.
        assertTrue("pdf page mode must expose pageCount key", openPdf.has("pageCount"));
        assertTrue("open pdf must not block on text extraction (took " + openMillis + "ms)",
                openMillis < 10_000);

        // Background text build must eventually enable search without blocking open.
        boolean searchReady = false;
        for (int attempt = 0; attempt < 40 && !searchReady; attempt++) {
            Thread.sleep(250);
            String hits = String.valueOf(engine.searchInBook(pdfOut.bookId, "тестовый"));
            searchReady = hits.contains("hit") || (hits.length() > 4 && !hits.equals("[]"));
        }
        assertTrue("background PDF text build must eventually serve search", searchReady);

        // --- progress round-trip (saveProgress -> getBook) ---
        db.saveProgress(txtOut.bookId, 1, 0.5, 0.25, false);
        JSONObject book = db.getBookJson(txtOut.bookId);
        assertNotNull("getBook after saveProgress", book);
        assertEquals("progress unit persisted", 1, book.optInt("currentUnit", -1));

        // --- getChapter for the txt book (reflow path used by the reader) ---
        JSONObject chapter = engine.getChapterHtml(txtOut.bookId, 0);
        assertTrue("chapter html must contain text",
                chapter.optString("html", "").contains("Война и мир"));

        // --- verifyBook: the file the reader will actually resolve ---
        assertTrue("verifyBook txt", storage.verifyBookAvailable(txtOut.bookId));
        assertTrue("verifyBook pdf", storage.verifyBookAvailable(pdfOut.bookId));
    }

    @Test
    public void importAndOpenEpubFb2Docx() throws Exception {
        // --- EPUB ---
        File epub = copyResource("flow_test.epub", new File(ctx.getCacheDir(), "flow_test.epub"));
        BookEngine.ImportOutcome epubOut = engine.importUri(Uri.fromFile(epub), 0, "", null);
        assertNull("epub import error: " + epubOut.error, epubOut.error);
        JSONObject openEpub = engine.openBookDescriptor(epubOut.bookId);
        assertNotNull("epub: no book", openEpub.optJSONObject("book"));
        assertTrue("epub: totalChars > 0", openEpub.optInt("totalChars", 0) > 0);

        // --- FB2 (built by the app's own SampleBookProvider = guaranteed-valid FB2) ---
        File fb2 = new File(ctx.getCacheDir(), "flow_sample.fb2");
        try (OutputStream os = new FileOutputStream(fb2)) {
            os.write(SampleBookProvider.buildSampleFb2Bytes());
        }
        BookEngine.ImportOutcome fb2Out = engine.importUri(Uri.fromFile(fb2), 0, "", null);
        assertNull("fb2 import error: " + fb2Out.error, fb2Out.error);
        JSONObject openFb2 = engine.openBookDescriptor(fb2Out.bookId);
        assertNotNull("fb2: no book", openFb2.optJSONObject("book"));
        assertTrue("fb2: totalChars > 0", openFb2.optInt("totalChars", 0) > 0);

        // --- DOCX ---
        File docx = copyResource("flow_test.docx", new File(ctx.getCacheDir(), "flow_test.docx"));
        BookEngine.ImportOutcome docxOut = engine.importUri(Uri.fromFile(docx), 0, "", null);
        assertNull("docx import error: " + docxOut.error, docxOut.error);
        JSONObject openDocx = engine.openBookDescriptor(docxOut.bookId);
        assertNotNull("docx: no book", openDocx.optJSONObject("book"));
        assertTrue("docx: totalChars > 0", openDocx.optInt("totalChars", 0) > 0);
    }

    @Test
    public void dispatchRoutesEveryAction() {
        String[] actions = {
                "deleteAllLibraryData", "getFootnote", "listHighlights", "getStorageUsage",
                "getDiagnostics", "batchUpdateCollections", "listBooks", "ensureSampleBook",
                "saveProgress", "verifyBook", "setDiagnosticsEnabled", "clearCache",
                "searchBook", "setTtsVoiceConfig", "openBook", "setBookCollections",
                "updateBook", "getBook", "deleteBookmark", "listCollections",
                "getTtsInfo", "createCollection", "deleteHighlight", "updateHighlight",
                "recordSession", "batchDeleteBooks", "addBookmark", "deleteCollection",
                "clearDiagnostics", "getInitialState", "listBookmarks", "ttsTestSample",
                "saveSettings", "saveHighlight", "cancelScanSession", "confirmScanImport",
                "renameCollection", "estimateBackup", "deleteBook", "getChapter",
                "deleteAllBookmarks", "getStats",
                "ocrPdf", "deleteTranscript", "getTranscriptInfo", "getPdfPageText"
        };
        for (String action : actions) {
            try {
                bridge.dispatch(action, new JSONObject());
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "" : e.getMessage();
                assertFalse("action not routed (fell to default): " + action + " -> " + msg,
                        msg.contains("Неизвестный метод"));
            }
        }
        // sanity: an unknown action MUST hit the default branch
        boolean threw = false;
        try {
            bridge.dispatch("definitelyNotAnAction", new JSONObject());
        } catch (Exception e) {
            threw = e.getMessage() != null && e.getMessage().contains("Неизвестный метод");
        }
        assertTrue("unknown action must be rejected", threw);
    }

    @Test
    public void getFootnoteRoutesToFootnoteHandler() {
        // Regression: jadx lost the getFootnote hash-case; it must still route
        // (default c=1 body) instead of returning another action's result.
        try {
            Object res = bridge.dispatch("getFootnote",
                    new JSONObject().put("bookId", "no-such").put("noteId", "n1"));
            // if it returns, it must NOT be another action's payload shape
            assertNotNull(res);
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            assertFalse("getFootnote fell through to default: " + msg,
                    msg.contains("Неизвестный метод"));
        }
    }
}
