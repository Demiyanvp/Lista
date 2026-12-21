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

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

import static org.junit.Assert.*;

/**
 * PDF pipeline tests: PDFs with embedded text must open as reflow chapters
 * (reading + TTS + search), scanned PDFs must fall back to page-render mode
 * instead of failing to open.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ListaPdfTest {

    private Context ctx;
    private ListaDb db;
    private BookStorage storage;
    private PdfHandler pdfHandler;
    private BookEngine engine;

    @Before
    public void setUp() throws Exception {
        ctx = RuntimeEnvironment.getApplication();
        db = new ListaDb(ctx);
        storage = new BookStorage(ctx, db);
        pdfHandler = new PdfHandler();
        engine = new BookEngine(db, storage, pdfHandler, new PdfTextReader(ctx, pdfHandler));
    }

    @After
    public void tearDown() {
        try { db.close(); } catch (Exception ignored) {}
    }

    private String importPdf(String resource, String id, String fileName) throws Exception {
        InputStream in = getClass().getResourceAsStream("/" + resource);
        assertNotNull("test resource " + resource, in);
        File f = new File(storage.getBooksDir(), fileName);
        try (FileOutputStream out = new FileOutputStream(f)) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        }
        in.close();
        assertTrue(f.length() > 1000);

        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("title", fileName);
        cv.put("format", "pdf");
        cv.put("file_name", fileName);
        cv.put("storage_mode", "copy");
        cv.put("local_path", fileName);
        cv.put("added_at", System.currentTimeMillis());
        db.upsertBook(cv);
        assertNotNull(db.getBookJson(id));
        return id;
    }

    @Test
    public void pdfWithEmbeddedTextOpensFastAndExtractsInBackground() throws Exception {
        String id = importPdf("text_ru.pdf", "pdf-text-1", "text_ru.pdf");

        long start = System.currentTimeMillis();
        JSONObject result = engine.openBookDescriptor(id);
        long took = System.currentTimeMillis() - start;
        assertNotNull("open must return a payload", result);
        assertEquals("PDF must open as pages (never replaced by a text view)",
                "pdf", result.optString("renderKind"));
        assertTrue("open must not block on text extraction (took " + took + "ms)", took < 10_000);

        // Embedded text must still be extracted in the background so it can be
        // searched (and later read aloud) without delaying the open.
        String hits = "";
        for (int i = 0; i < 40 && hits.length() < 4; i++) {
            Thread.sleep(250);
            hits = String.valueOf(engine.searchInBook(id, "тестовый"));
        }
        assertTrue("background extraction must make embedded text searchable, got: " + hits,
                hits.length() > 4 && !hits.equals("[]"));
    }

    @Test
    public void scannedPdfFallsBackToPageRenderInsteadOfFailing() throws Exception {
        String id = importPdf("scan_image.pdf", "pdf-scan-1", "scan_image.pdf");

        JSONObject result = engine.openBookDescriptor(id);
        assertNotNull("scanned PDF must open (fallback), not throw", result);
        String renderKind = result.optString("renderKind");
        assertTrue("expected reflow (OCR) or pdf (image fallback), got: " + renderKind,
                "reflow".equals(renderKind) || "pdf".equals(renderKind));

        if ("pdf".equals(renderKind)) {
            // Fallback mode must expose page-based reading data.
            assertTrue("pageCount must be present", result.has("pageCount"));
        } else {
            // OCR path produced text chapters.
            assertTrue(result.getJSONArray("chapters").length() > 0);
        }
    }

    @Test
    public void missingPdfFileFailsGracefully() throws Exception {
        ContentValues cv = new ContentValues();
        cv.put("id", "pdf-missing-1");
        cv.put("title", "Missing");
        cv.put("format", "pdf");
        cv.put("file_name", "nope.pdf");
        cv.put("storage_mode", "copy");
        cv.put("local_path", "nope.pdf");
        cv.put("added_at", System.currentTimeMillis());
        db.upsertBook(cv);

        try {
            engine.openBookDescriptor("pdf-missing-1");
            fail("opening a missing file must throw");
        } catch (Exception expected) {
            // graceful IOException — not a crash
            assertNotNull(expected.getMessage());
        }
    }
}
