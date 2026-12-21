package app.lista.reader;

import android.content.Context;
import android.graphics.Bitmap;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import com.tom_roush.pdfbox.text.TextPosition;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Creates normal reflow chapters from selectable-text PDFs and scanned PDFs,
 * extracts per-line bounding boxes (for read-aloud highlighting over the page)
 * and converts models to/from persistent transcripts.
 */
public final class PdfTextReader {
    private static final int OCR_RENDER_WIDTH = 1800;
    private static final int MAX_CHAPTER_CHARS = 18000;
    private final Context appContext;
    private final PdfHandler pdfHandler;

    public PdfTextReader(Context context, PdfHandler handler) {
        this.appContext = context.getApplicationContext();
        this.pdfHandler = handler;
        PDFBoxResourceLoader.init(this.appContext);
        PpOcrV5Mobile.installBundledModels(this.appContext);
    }

    /** Result of the fast embedded-text pass (no OCR): page texts + line boxes. */
    public static final class Extract {
        public final List<String> pageTexts = new ArrayList<>();
        public final Map<Integer, List<BookModel.LineBox>> pageLines = new LinkedHashMap<>();
        public int thinPages;
        public int pageCount;
    }

    /**
     * Fast pass: per-page embedded text and line boxes, no OCR.
     * Returns null when the document cannot be read at all.
     */
    public Extract extractEmbedded(File file) {
        PDDocument document = null;
        try {
            Extract out = new Extract();
            document = PDDocument.load(file);
            int pageCount = document.getNumberOfPages();
            out.pageCount = pageCount;

            LineCollector collector = new LineCollector();
            collector.setStartPage(1);
            collector.setEndPage(pageCount);
            try {
                collector.getText(document);
            } catch (Throwable ignored) {
            }

            PDFTextStripper stripper = new PDFTextStripper();
            for (int page = 1; page <= pageCount; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = normalize(stripper.getText(document));
                out.pageTexts.add(text);
                if (meaningfulChars(text) < 24) out.thinPages++;
                List<BookModel.LineBox> lines = collector.linesByPage.get(page);
                if (lines != null && !lines.isEmpty()) out.pageLines.put(page, lines);
            }
            return out;
        } catch (Throwable t) {
            return null;
        } finally {
            if (document != null) try { document.close(); } catch (Exception ignored) {
            }
        }
    }

    /**
     * Extracts embedded PDF text first. OCR is automatically applied only to
     * pages with no useful text and only when PP-OCRv5 Mobile files are installed.
     * Returns null for image-only PDFs when OCR is not installed, allowing the
     * existing page-rendered PDF reader to remain the fallback.
     */
    public BookModel createBook(File file, String bookId, String title) {
        Extract extract = extractEmbedded(file);
        if (extract == null) return null;
        boolean allowOcr = extract.thinPages > 0 && PpOcrV5Mobile.isInstalled(appContext.getFilesDir());
        return assemble(file, bookId, title, extract, allowOcr);
    }

    /** Builds the final model from an extract, running OCR on thin pages when doOcr. */
    public BookModel assemble(File file, String bookId, String title, Extract extract, boolean doOcr) {
        PpOcrV5Mobile ocr = null;
        try {
            List<String> pages = new ArrayList<>(extract.pageTexts);
            Map<Integer, List<BookModel.LineBox>> lines = new HashMap<>();
            for (Map.Entry<Integer, List<BookModel.LineBox>> e : extract.pageLines.entrySet()) {
                lines.put(e.getKey(), new ArrayList<>(e.getValue()));
            }

            if (doOcr && extract.thinPages > 0 && PpOcrV5Mobile.isInstalled(appContext.getFilesDir())) {
                try {
                    ocr = new PpOcrV5Mobile(appContext.getFilesDir());
                } catch (Throwable ignored) {
                    ocr = null;
                }
                if (ocr != null) {
                    for (int i = 0; i < pages.size(); i++) {
                        if (meaningfulChars(pages.get(i)) >= 24) continue;
                        Bitmap bitmap = null;
                        try {
                            bitmap = pdfHandler.renderPageBitmap(bookId, file, i, OCR_RENDER_WIDTH);
                            List<PpOcrV5Mobile.OcrLine> ocrLines = ocr.recognizeLines(bitmap);
                            if (!ocrLines.isEmpty()) {
                                StringBuilder recognized = new StringBuilder();
                                for (PpOcrV5Mobile.OcrLine line : ocrLines) {
                                    if (recognized.length() > 0) recognized.append('\n');
                                    recognized.append(line.text);
                                }
                                String rec = normalize(recognized.toString());
                                if (meaningfulChars(rec) >= 8) {
                                    String embedded = pages.get(i);
                                    pages.set(i, embedded.isEmpty() ? rec : embedded + "\n" + rec);
                                    List<BookModel.LineBox> pageBoxes = new ArrayList<>();
                                    List<BookModel.LineBox> embeddedBoxes = lines.get(i + 1);
                                    if (embeddedBoxes != null) pageBoxes.addAll(embeddedBoxes);
                                    for (PpOcrV5Mobile.OcrLine line : ocrLines) {
                                        pageBoxes.add(new BookModel.LineBox(line.text, line.x, line.y, line.w, line.h));
                                    }
                                    lines.put(i + 1, pageBoxes);
                                }
                            }
                        } catch (Throwable ignored) {
                            // Keep the embedded text / blank page; OCR failure must not block the PDF.
                        } finally {
                            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                        }
                    }
                }
            }
            return buildModel(title, pages, lines);
        } catch (Throwable t) {
            return null;
        } finally {
            if (ocr != null) ocr.close();
        }
    }

    private BookModel buildModel(String title, List<String> pages, Map<Integer, List<BookModel.LineBox>> lines) {
        BookModel model = new BookModel();
        model.title = title == null || title.trim().isEmpty() ? "PDF" : title.trim();
        model.format = "pdf";
        model.renderKind = "reflow";
        StringBuilder body = new StringBuilder();
        int firstPage = -1, lastPage = -1, chapterIndex = 0;
        for (int i = 0; i < pages.size(); i++) {
            String pageText = pages.get(i);
            if (pageText.isEmpty()) continue;
            if (firstPage < 0) firstPage = i + 1;
            lastPage = i + 1;
            if (body.length() > 0) body.append("\n\n");
            body.append(pageText);
            if (body.length() >= MAX_CHAPTER_CHARS || i == pages.size() - 1) {
                addChapter(model, chapterIndex++, firstPage, lastPage, body.toString());
                body.setLength(0);
                firstPage = -1;
            }
        }
        if (body.length() > 0) addChapter(model, chapterIndex, firstPage, lastPage, body.toString());
        if (model.chapters.isEmpty()) return null;
        model.pageTexts.clear();
        model.pageTexts.addAll(pages);
        model.pageLines.clear();
        model.pageLines.putAll(lines);
        model.recomputeStats();
        return model;
    }

    /** Rebuilds a model from a saved transcript file — instant, no PDF/OCR work. */
    public BookModel fromTranscript(JSONObject tr) {
        try {
            JSONArray pagesArr = tr == null ? null : tr.optJSONArray("pages");
            if (pagesArr == null || pagesArr.length() == 0) return null;
            List<String> pages = new ArrayList<>();
            Map<Integer, List<BookModel.LineBox>> lines = new HashMap<>();
            for (int i = 0; i < pagesArr.length(); i++) {
                JSONObject p = pagesArr.getJSONObject(i);
                pages.add(normalize(p.optString("text", "")));
                JSONArray la = p.optJSONArray("lines");
                if (la != null && la.length() > 0) {
                    List<BookModel.LineBox> list = new ArrayList<>();
                    for (int j = 0; j < la.length(); j++) {
                        JSONObject l = la.getJSONObject(j);
                        list.add(new BookModel.LineBox(l.optString("t", ""),
                                (float) l.optDouble("x", 0), (float) l.optDouble("y", 0),
                                (float) l.optDouble("w", 0.01), (float) l.optDouble("h", 0.01)));
                    }
                    if (!list.isEmpty()) lines.put(i + 1, list);
                }
            }
            return buildModel(tr.optString("title", "PDF"), pages, lines);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Serializes a finished model into the persistent transcript JSON. */
    public JSONObject toTranscript(BookModel model, String bookId, boolean ocr) {
        JSONObject tr = new JSONObject();
        try {
            tr.put("v", 1);
            tr.put("bookId", bookId);
            tr.put("title", model.title);
            tr.put("ocr", ocr);
            tr.put("savedAt", System.currentTimeMillis());
            tr.put("chars", model.totalChars);
            JSONArray pagesArr = new JSONArray();
            for (int i = 0; i < model.pageTexts.size(); i++) {
                JSONObject p = new JSONObject();
                p.put("p", i + 1);
                p.put("text", model.pageTexts.get(i));
                List<BookModel.LineBox> boxes = model.pageLines.get(i + 1);
                if (boxes != null && !boxes.isEmpty()) {
                    JSONArray la = new JSONArray();
                    for (BookModel.LineBox b : boxes) {
                        JSONObject o = new JSONObject();
                        o.put("t", b.text);
                        o.put("x", round3(b.x));
                        o.put("y", round3(b.y));
                        o.put("w", round3(b.w));
                        o.put("h", round3(b.h));
                        la.put(o);
                    }
                    p.put("lines", la);
                }
                pagesArr.put(p);
            }
            tr.put("pages", pagesArr);
            tr.put("pageCount", pagesArr.length());
        } catch (Throwable ignored) {
        }
        return tr;
    }

    private static double round3(float v) {
        return Math.round(v * 1000.0d) / 1000.0d;
    }

    /** Collects per-line text runs with bounding boxes while PDFBox walks the page. */
    private static final class LineCollector extends PDFTextStripper {
        final Map<Integer, List<BookModel.LineBox>> linesByPage = new LinkedHashMap<>();
        private int lastPage = -1;
        private float lastY;
        private BookModel.LineBox lastBox;

        LineCollector() throws IOException {
            super();
        }

        @Override
        protected void writeString(String text, List<TextPosition> positions) throws IOException {
            if (positions == null || positions.isEmpty()) return;
            String run = text == null ? "" : text;
            if (run.trim().isEmpty()) return;
            TextPosition first = positions.get(0);
            int page = getCurrentPageNo();
            float pageW = Math.max(1f, first.getPageWidth());
            float pageH = Math.max(1f, first.getPageHeight());
            float y = first.getYDirAdj();
            float lineH = Math.max(4f, first.getHeightDir());
            float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
            for (TextPosition p : positions) {
                float x = p.getXDirAdj();
                float x2 = x + Math.max(0.1f, p.getWidthDirAdj());
                if (x < minX) minX = x;
                if (x2 > maxX) maxX = x2;
            }
            if (minX > maxX) return;
            List<BookModel.LineBox> list = linesByPage.get(page);
            if (list == null) {
                list = new ArrayList<>();
                linesByPage.put(page, list);
            }
            float normX = clamp01(minX / pageW);
            float normW = Math.max(0.005f, clamp01(maxX / pageW) - normX);
            float normY = clamp01((y - lineH * 0.85f) / pageH);
            float normH = Math.max(0.004f, Math.min(0.2f, lineH / pageH));
            if (page == lastPage && lastBox != null && Math.abs(y - lastY) <= Math.max(3f, lineH * 0.6f)) {
                float right = Math.max(lastBox.x + lastBox.w, normX + normW);
                lastBox.x = Math.min(lastBox.x, normX);
                lastBox.w = Math.max(0.005f, right - lastBox.x);
                lastBox.text = lastBox.text + run;
            } else {
                lastBox = new BookModel.LineBox(run, normX, normY, normW, normH);
                list.add(lastBox);
                lastPage = page;
                lastY = y;
            }
        }

        private static float clamp01(float v) {
            return v < 0f ? 0f : (v > 1f ? 1f : v);
        }
    }

    private static void addChapter(BookModel model, int index, int firstPage, int lastPage, String text) {
        String heading = firstPage == lastPage ? "Страница " + firstPage : "Страницы " + firstPage + "–" + lastPage;
        String[] paragraphs = text.split("\\n+\\s*\\n+|\\n");
        StringBuilder html = new StringBuilder();
        for (String paragraph : paragraphs) {
            String p = paragraph.trim();
            if (!p.isEmpty()) html.append("<p>").append(escape(p)).append("</p>");
        }
        model.chapters.add(new BookModel.Chapter(index, "pdf-" + (index + 1), heading, html.toString()));
    }

    private static int meaningfulChars(String text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) if (Character.isLetterOrDigit(text.charAt(i))) count++;
        return count;
    }

    private static String normalize(String text) {
        if (text == null) return "";
        return text.replace('\u0000', ' ').replace('\r', '\n').replaceAll("[\\t\\x0B\\f ]+", " ")
                .replaceAll(" *\\n *", "\n").replaceAll("\\n{3,}", "\n\n").trim();
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
