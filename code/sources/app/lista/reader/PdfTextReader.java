package app.lista.reader;

import android.content.Context;
import android.graphics.Bitmap;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Creates normal reflow chapters from selectable-text PDFs and scanned PDFs. */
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

    /**
     * Extracts embedded PDF text first. OCR is automatically applied only to
     * pages with no useful text and only when PP-OCRv5 Mobile files are installed.
     * Returns null for image-only PDFs when OCR is not installed, allowing the
     * existing page-rendered PDF reader to remain the fallback.
     */
    public BookModel createBook(File file, String bookId, String title) {
        PpOcrV5Mobile ocr = null;
        PDDocument document = null;
        try {
            document = PDDocument.load(file);
            PDFTextStripper stripper = new PDFTextStripper();
            int pageCount = document.getNumberOfPages();
            List<String> pages = new ArrayList<>(pageCount);
            boolean hasThinPage = false;
            for (int page = 1; page <= pageCount; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = normalize(stripper.getText(document));
                pages.add(text);
                if (meaningfulChars(text) < 24) hasThinPage = true;
            }
            if (hasThinPage && PpOcrV5Mobile.isInstalled(appContext.getFilesDir())) {
                try { ocr = new PpOcrV5Mobile(appContext.getFilesDir()); }
                catch (Throwable ignored) { ocr = null; }
                if (ocr != null) {
                    for (int i = 0; i < pages.size(); i++) {
                        if (meaningfulChars(pages.get(i)) >= 24) continue;
                        Bitmap bitmap = null;
                        try {
                            bitmap = pdfHandler.renderPageBitmap(bookId, file, i, OCR_RENDER_WIDTH);
                            String recognized = normalize(ocr.recognize(bitmap));
                            if (meaningfulChars(recognized) >= 8) {
                                String embedded = pages.get(i);
                                pages.set(i, embedded.isEmpty() ? recognized : embedded + "\n" + recognized);
                            }
                        } catch (Throwable ignored) {
                            // Keep the embedded text / blank page; OCR failure must not block opening the PDF.
                        } finally {
                            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                        }
                    }
                }
            }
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
            model.recomputeStats();
            return model;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (ocr != null) ocr.close();
            if (document != null) try { document.close(); } catch (Exception ignored) {}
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
