package app.lista.reader;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class PdfHandler {
    private static final int MAX_RENDER_HEIGHT = 3200;
    private static final int MAX_RENDER_WIDTH = 2160;
    private final ReentrantLock lock = new ReentrantLock();
    private String openBookId = null;
    private ParcelFileDescriptor pfd = null;
    private PdfRenderer renderer = null;

    public static class PdfMeta {
        public Bitmap coverBitmap;
        public int pageCount;
    }

    public PdfMeta inspectFile(File file) throws IOException {
        PdfMeta meta = new PdfMeta();
        ParcelFileDescriptor descriptor = null;
        PdfRenderer pdfRenderer = null;
        try {
            descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            pdfRenderer = new PdfRenderer(descriptor);
            meta.pageCount = pdfRenderer.getPageCount();
            if (meta.pageCount > 0) {
                PdfRenderer.Page page = pdfRenderer.openPage(0);
                try {
                    int pageWidth = Math.max(1, page.getWidth());
                    int pageHeight = Math.max(1, page.getHeight());
                    float scale = Math.min(420f / pageWidth, 620f / pageHeight);
                    int width = Math.max(1, Math.round(pageWidth * scale));
                    int height = Math.max(1, Math.round(pageHeight * scale));
                    Bitmap cover = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    new Canvas(cover).drawColor(0xFFFFFFFF);
                    page.render(cover, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    meta.coverBitmap = cover;
                } finally {
                    page.close();
                }
            }
            return meta;
        } catch (SecurityException e) {
            throw new IOException("PDF защищён паролем", e);
        } finally {
            if (pdfRenderer != null) {
                try { pdfRenderer.close(); } catch (Exception ignored) { }
            }
            if (descriptor != null) {
                try { descriptor.close(); } catch (Exception ignored) { }
            }
        }
    }

    /** Acquires the renderer lock, failing with a clear error instead of hanging forever. */
    private void lockOrThrow(String what) throws IOException {
        try {
            if (!this.lock.tryLock(20, TimeUnit.SECONDS)) {
                throw new IOException("PDF-движок занят: " + what + " не завершилось за 20 секунд. Откройте книгу ещё раз.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Операция с PDF прервана", e);
        }
    }

    public JSONObject openBook(String str, File file) throws IOException {
        JSONObject jSONObject;
        lockOrThrow("открытие книги");
        try {
            if (!str.equals(this.openBookId) || this.renderer == null) {
                closeLocked();
                ParcelFileDescriptor open = ParcelFileDescriptor.open(file, 268435456);
                try {
                    this.renderer = new PdfRenderer(open);
                    this.pfd = open;
                    this.openBookId = str;
                } catch (Exception e) {
                    IoUtils.closeQuietly(open);
                    throw new IOException("Не удалось открыть PDF (возможно, файл повреждён или защищён паролем)", e);
                }
            }
            jSONObject = new JSONObject();
            try {
                int pageCount = this.renderer.getPageCount();
                jSONObject.put("pageCount", pageCount);
                JSONArray jSONArray = new JSONArray();
                int min = Math.min(pageCount, 80);
                double d = 0.7071d;
                for (int i = 0; i < min; i++) {
                    PdfRenderer.Page openPage = this.renderer.openPage(i);
                    try {
                        double max = Math.max(1, openPage.getWidth()) / Math.max(1, openPage.getHeight());
                        if (i == 0) {
                            d = max;
                        }
                        jSONArray.put(Math.round(max * 10000.0d) / 10000.0d);
                        openPage.close();
                    } catch (Throwable th) {
                        openPage.close();
                        throw th;
                    }
                }
                while (min < pageCount) {
                    jSONArray.put(Math.round(d * 10000.0d) / 10000.0d);
                    min++;
                }
                jSONObject.put("ratios", jSONArray);
            } catch (Exception unused) {
            }
        } finally {
            this.lock.unlock();
        }
        return jSONObject;
    }

    public byte[] renderPageJpeg(String bookId, File file, int pageIndex, int targetWidth, boolean thumbnail) throws IOException {
        int width = Math.max(140, Math.min(targetWidth, thumbnail ? 320 : MAX_RENDER_WIDTH));
        Bitmap bitmap = renderPageBitmap(bookId, file, pageIndex, width);
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, thumbnail ? 76 : 90, output);
            return output.toByteArray();
        } finally {
            if (!bitmap.isRecycled()) bitmap.recycle();
        }
    }

    /** Render a page for offline OCR. The caller owns and must recycle the bitmap. */
    public Bitmap renderPageBitmap(String bookId, File file, int pageIndex, int targetWidth) throws IOException {
        lockOrThrow("рендер страницы");
        try {
            if (!bookId.equals(this.openBookId) || this.renderer == null) openBook(bookId, file);
            if (this.renderer == null || pageIndex < 0 || pageIndex >= this.renderer.getPageCount()) {
                throw new IOException("Страница PDF не найдена");
            }
            PdfRenderer.Page page = this.renderer.openPage(pageIndex);
            try {
                int pageWidth = Math.max(1, page.getWidth());
                int pageHeight = Math.max(1, page.getHeight());
                int width = Math.max(320, Math.min(targetWidth, MAX_RENDER_WIDTH));
                int height = Math.max(1, Math.round(width * pageHeight / (float) pageWidth));
                if (height > MAX_RENDER_HEIGHT) {
                    height = MAX_RENDER_HEIGHT;
                    width = Math.max(1, Math.round(height * pageWidth / (float) pageHeight));
                }
                Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                new Canvas(bitmap).drawColor(-1);
                page.render(bitmap, null, null, 1);
                return bitmap;
            } finally {
                page.close();
            }
        } finally {
            this.lock.unlock();
        }
    }

    public void closeIfMatches(String str) {
        try {
            if (this.lock.tryLock(5, TimeUnit.SECONDS)) {
                try {
                    if (str != null && str.equals(this.openBookId)) {
                        closeLocked();
                    }
                } finally {
                    this.lock.unlock();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void close() {
        try {
            if (this.lock.tryLock(5, TimeUnit.SECONDS)) {
                try {
                    closeLocked();
                } finally {
                    this.lock.unlock();
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void closeLocked() {
        this.openBookId = null;
        PdfRenderer pdfRenderer = this.renderer;
        if (pdfRenderer != null) {
            try {
                pdfRenderer.close();
            } catch (Exception unused) {
            }
            this.renderer = null;
        }
        IoUtils.closeQuietly(this.pfd);
        this.pfd = null;
    }
}
