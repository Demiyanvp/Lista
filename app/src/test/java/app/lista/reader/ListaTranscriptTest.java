package app.lista.reader;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.Assert.*;

/**
 * Persistent PDF transcripts: save -> load -> rebuild model, plus bridge actions
 * (getTranscriptInfo / getPdfPageText / deleteTranscript) and the ask/OCR policy.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ListaTranscriptTest {

    private Context ctx;
    private ListaDb db;
    private BookStorage storage;
    private BookEngine engine;
    private PdfTextReader reader;
    private ListaBridge bridge;
    private ExecutorService executor;
    private BackupManager backup;

    @Before
    public void setUp() {
        ctx = RuntimeEnvironment.getApplication();
        db = new ListaDb(ctx);
        storage = new BookStorage(ctx, db);
        PdfHandler pdfHandler = new PdfHandler();
        reader = new PdfTextReader(ctx, pdfHandler);
        engine = new BookEngine(db, storage, pdfHandler, reader);
        backup = new BackupManager(ctx, db, storage);
        executor = Executors.newSingleThreadExecutor();
        bridge = new ListaBridge(new MainActivity(), db, storage, engine, backup, null, executor);
    }

    @After
    public void tearDown() {
        try { executor.shutdownNow(); } catch (Exception ignored) {}
        try { db.close(); } catch (Exception ignored) {}
    }

    private JSONObject sampleTranscript(String bookId) {
        JSONObject tr = new JSONObject();
        try {
            tr.put("v", 1);
            tr.put("bookId", bookId);
            tr.put("title", "Договор");
            tr.put("ocr", true);
            tr.put("savedAt", 123456789L);
            tr.put("chars", 42);
            JSONArray pages = new JSONArray();
            JSONObject p1 = new JSONObject();
            p1.put("p", 1);
            p1.put("text", "Строка один\nСтрока два");
            JSONArray lines = new JSONArray();
            lines.put(new JSONObject().put("t", "Строка один").put("x", 0.1).put("y", 0.2).put("w", 0.5).put("h", 0.03));
            lines.put(new JSONObject().put("t", "Строка два").put("x", 0.1).put("y", 0.25).put("w", 0.4).put("h", 0.03));
            p1.put("lines", lines);
            pages.put(p1);
            JSONObject p2 = new JSONObject();
            p2.put("p", 2);
            p2.put("text", "Page two text");
            pages.put(p2);
            tr.put("pages", pages);
            tr.put("pageCount", 2);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return tr;
    }

    @Test
    public void transcriptRoundtripRebuildsModelWithLines() throws Exception {
        String bookId = "tr-book-1";
        TranscriptStore.save(storage.getTranscriptsDir(), bookId, sampleTranscript(bookId));
        assertTrue(TranscriptStore.exists(storage.getTranscriptsDir(), bookId));

        JSONObject loaded = TranscriptStore.load(storage.getTranscriptsDir(), bookId);
        assertNotNull(loaded);
        BookModel model = reader.fromTranscript(loaded);
        assertNotNull("model rebuilt from transcript", model);
        assertEquals("Договор", model.title);
        assertEquals("pdf", model.format);
        assertEquals(2, model.pageTexts.size());
        assertTrue(model.pageTexts.get(0).contains("Строка один"));
        assertTrue(model.pageTexts.get(1).contains("Page two text"));
        // small documents collapse into a single chunked chapter — content must span both pages
        assertTrue(model.chapters.size() >= 1);
        String all = model.chapters.get(0).html;
        assertTrue(all.contains("Строка один"));
        assertTrue(all.contains("Page two text"));

        List<BookModel.LineBox> l1 = model.pageLines.get(1);
        assertNotNull("line boxes restored for page 1", l1);
        assertEquals(2, l1.size());
        assertEquals("Строка один", l1.get(0).text);
        assertEquals(0.1f, l1.get(0).x, 0.001f);
        assertEquals(0.03f, l1.get(0).h, 0.001f);
        assertNull("page 2 has no boxes", model.pageLines.get(2));
        assertTrue("recomputeStats counted chars", model.totalChars > 0);
    }

    @Test
    public void toTranscriptSerializesPagesAndLines() throws Exception {
        BookModel model = new BookModel();
        model.title = "Тест";
        model.format = "pdf";
        model.renderKind = "reflow";
        model.pageTexts.add("А\nБ");
        List<BookModel.LineBox> boxes = new ArrayList<>();
        boxes.add(new BookModel.LineBox("А", 0.1f, 0.2f, 0.3f, 0.04f));
        boxes.add(new BookModel.LineBox("Б", 0.1f, 0.26f, 0.25f, 0.04f));
        model.pageLines.put(1, boxes);

        JSONObject tr = reader.toTranscript(model, "tr-book-2", true);
        assertEquals(1, tr.optInt("v"));
        assertEquals("tr-book-2", tr.optString("bookId"));
        assertTrue(tr.optBoolean("ocr"));
        JSONArray pages = tr.getJSONArray("pages");
        assertEquals(1, pages.length());
        JSONObject p0 = pages.getJSONObject(0);
        assertEquals(1, p0.getInt("p"));
        assertEquals("А\nБ", p0.getString("text"));
        JSONArray la = p0.getJSONArray("lines");
        assertEquals(2, la.length());
        assertEquals("Б", la.getJSONObject(1).getString("t"));
        assertEquals(0.26, la.getJSONObject(1).getDouble("y"), 0.001);
        assertTrue(tr.getInt("pageCount") >= 1);

        // save -> load -> rebuild must survive the full cycle
        TranscriptStore.save(storage.getTranscriptsDir(), "tr-book-2", tr);
        BookModel back = reader.fromTranscript(TranscriptStore.load(storage.getTranscriptsDir(), "tr-book-2"));
        assertNotNull(back);
        assertEquals("А\nБ", back.pageTexts.get(0));
        assertEquals(2, back.pageLines.get(1).size());
    }

    private String importFixturePdf() throws Exception {
        InputStream in = getClass().getResourceAsStream("/text_ru.pdf");
        assertNotNull("missing fixture text_ru.pdf", in);
        File f = new File(ctx.getCacheDir(), "transcript_text_ru.pdf");
        try (OutputStream out = new FileOutputStream(f)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
        }
        BookEngine.ImportOutcome out = engine.importUri(Uri.fromFile(f), 0, "", null);
        assertNull("pdf import error: " + out.error, out.error);
        assertNotNull(out.bookId);
        return out.bookId;
    }

    @Test
    public void transcriptInfoPageTextAndDeleteViaBridge() throws Exception {
        String bookId = importFixturePdf();
        TranscriptStore.save(storage.getTranscriptsDir(), bookId, sampleTranscript(bookId));

        Object info = bridge.dispatch("getTranscriptInfo", new JSONObject().put("bookId", bookId));
        assertTrue("unexpected payload: " + info, info instanceof JSONObject);
        JSONObject infoJson = (JSONObject) info;
        assertTrue("payload without has: " + infoJson, infoJson.has("has"));
        assertTrue("has transcript", infoJson.getBoolean("has"));
        assertEquals("pdf", infoJson.optString("format"));
        assertTrue("estimate present", infoJson.getInt("estSeconds") >= 5);
        assertEquals(2, infoJson.getInt("pages"));
        assertTrue(infoJson.getBoolean("ocr"));

        Object pt = bridge.dispatch("getPdfPageText",
                new JSONObject().put("bookId", bookId).put("page", 0));
        assertTrue(pt instanceof JSONObject);
        JSONObject page0 = (JSONObject) pt;
        assertEquals(0, page0.getInt("page"));
        assertTrue(page0.getString("text").contains("Строка один"));
        JSONArray lines = page0.getJSONArray("lines");
        assertEquals(2, lines.length());
        assertEquals("Строка два", lines.getJSONObject(1).getString("t"));
        assertTrue(lines.getJSONObject(1).getDouble("w") > 0);

        // Unknown page -> empty text, no exception
        Object empty = bridge.dispatch("getPdfPageText",
                new JSONObject().put("bookId", bookId).put("page", 99));
        assertTrue(empty instanceof JSONObject);
        assertEquals("", ((JSONObject) empty).getString("text"));

        Object del = bridge.dispatch("deleteTranscript", new JSONObject().put("bookId", bookId));
        assertTrue(del instanceof JSONObject);
        assertTrue("delete must report ok", ((JSONObject) del).getBoolean("ok"));
        assertFalse(TranscriptStore.exists(storage.getTranscriptsDir(), bookId));

        Object info2 = bridge.dispatch("getTranscriptInfo", new JSONObject().put("bookId", bookId));
        assertFalse(((JSONObject) info2).getBoolean("has"));
        assertTrue("estimate still offered", ((JSONObject) info2).getInt("estSeconds") >= 5);
    }

    @Test
    public void extractAssembleAndTranscriptCycleWorks() throws Exception {
        InputStream in = getClass().getResourceAsStream("/text_ru.pdf");
        assertNotNull(in);
        File f = new File(ctx.getCacheDir(), "debug_text_ru.pdf");
        try (OutputStream out = new FileOutputStream(f)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
        }
        PdfTextReader.Extract ex = reader.extractEmbedded(f);
        assertNotNull("extractEmbedded returned null", ex);
        System.out.println("DEBUG extract: pages=" + ex.pageCount + " thin=" + ex.thinPages
                + " chars=" + (ex.pageTexts.isEmpty() ? -1 : ex.pageTexts.get(0).length())
                + " linePages=" + ex.pageLines.size());
        BookModel m = reader.assemble(f, "dbg-1", "Test", ex, false);
        assertNotNull("assemble returned null for embedded-text PDF", m);
        System.out.println("DEBUG assemble: chapters=" + m.chapters.size() + " chars=" + m.totalChars);
        JSONObject tr = reader.toTranscript(m, "dbg-1", false);
        System.out.println("DEBUG transcript keys=" + tr.keys() + " pages=" + tr.getJSONArray("pages").length());
    }

    @Test
    public void transcriptMissingBookIsAnErrorNotARoutingFailure() {
        try {
            bridge.dispatch("getTranscriptInfo", new JSONObject().put("bookId", "no-such-book"));
            fail("expected missing-book error");
        } catch (Exception e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            assertFalse("must not be the unknown-method default: " + msg,
                    msg.contains("Неизвестный метод"));
        }
    }
}
