package app.lista.reader;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class PdfHandler {
    private static final int MAX_RENDER_HEIGHT = 3200;
    private static final int MAX_RENDER_WIDTH = 2160;
    private final Object lock = new Object();
    private String openBookId = null;
    private ParcelFileDescriptor pfd = null;
    private PdfRenderer renderer = null;

    public static class PdfMeta {
        public Bitmap coverBitmap;
        public int pageCount;
    }

    public PdfMeta inspectFile(File file) throws IOException {
        PdfRenderer pdfRenderer;
        PdfMeta pdfMeta = new PdfMeta();
        ParcelFileDescriptor open = ParcelFileDescriptor.open(file, 268435456);
        PdfRenderer pdfRenderer2 = null;
        try {
            try {
                pdfRenderer = new PdfRenderer(open);
            } catch (Throwable th) {
                th = th;
            }
        } catch (SecurityException e) {
            e = e;
        }
        try {
            pdfMeta.pageCount = pdfRenderer.getPageCount();
            if (pdfMeta.pageCount > 0) {
                PdfRenderer.Page openPage = pdfRenderer.openPage(0);
                try {
                    int max = Math.max(1, openPage.getWidth());
                    int i = 420;
                    float max2 = Math.max(1, openPage.getHeight());
                    float f = max;
                    int max3 = Math.max(1, Math.round((420 * max2) / f));
                    if (max3 > 620) {
                        i = Math.max(1, Math.round((620 * f) / max2));
                        max3 = 620;
                    }
                    Bitmap createBitmap = Bitmap.createBitmap(i, max3, Bitmap.Config.ARGB_8888);
                    new Canvas(createBitmap).drawColor(-1);
                    openPage.render(createBitmap, null, null, 1);
                    pdfMeta.coverBitmap = createBitmap;
                    openPage.close();
                } catch (Throwable th2) {
                    openPage.close();
                    throw th2;
                }
            }
            try {
                pdfRenderer.close();
            } catch (Exception unused) {
            }
            IoUtils.closeQuietly(open);
            return pdfMeta;
        } catch (SecurityException e2) {
            e = e2;
            pdfRenderer2 = pdfRenderer;
            throw new IOException("PDF защищён паролем", e);
        } catch (Throwable th3) {
            th = th3;
            pdfRenderer2 = pdfRenderer;
            if (pdfRenderer2 != null) {
                try {
                    pdfRenderer2.close();
                } catch (Exception unused2) {
                }
            }
            IoUtils.closeQuietly(open);
            throw th;
        }
    }

    public JSONObject openBook(String str, File file) throws IOException {
        JSONObject jSONObject;
        synchronized (this.lock) {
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
        }
        return jSONObject;
    }

    public byte[] renderPageJpeg(String str, File file, int i, int i2, boolean z) throws IOException {
        byte[] byteArray;
        synchronized (this.lock) {
            if (!str.equals(this.openBookId) || this.renderer == null) {
                openBook(str, file);
            }
            PdfRenderer pdfRenderer = this.renderer;
            if (pdfRenderer == null || i < 0 || i >= pdfRenderer.getPageCount()) {
                throw new IOException("Страница PDF не найдена");
            }
            int max = Math.max(140, Math.min(i2, z ? 320 : MAX_RENDER_WIDTH));
            PdfRenderer.Page openPage = this.renderer.openPage(i);
            Bitmap bitmap = null;
            try {
                int max2 = Math.max(1, openPage.getWidth());
                float max3 = Math.max(1, openPage.getHeight());
                float f = max2;
                int max4 = Math.max(1, Math.round((max * max3) / f));
                if (max4 > MAX_RENDER_HEIGHT) {
                    max = Math.max(1, Math.round((MAX_RENDER_HEIGHT * f) / max3));
                    max4 = MAX_RENDER_HEIGHT;
                }
                Bitmap createBitmap = Bitmap.createBitmap(max, max4, Bitmap.Config.ARGB_8888);
                try {
                    new Canvas(createBitmap).drawColor(-1);
                    openPage.render(createBitmap, null, null, 1);
                    ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                    createBitmap.compress(Bitmap.CompressFormat.JPEG, z ? 76 : 90, byteArrayOutputStream);
                    byteArray = byteArrayOutputStream.toByteArray();
                    if (createBitmap != null) {
                        createBitmap.recycle();
                    }
                    openPage.close();
                } catch (Throwable th) {
                    bitmap = createBitmap;
                    th = th;
                    if (bitmap != null) {
                        bitmap.recycle();
                    }
                    openPage.close();
                    throw th;
                }
            } catch (Throwable th2) {
                th = th2;
            }
        }
        return byteArray;
    }

    /** Render a page for offline OCR. The caller owns and must recycle the bitmap. */
    public Bitmap renderPageBitmap(String bookId, File file, int pageIndex, int targetWidth) throws IOException {
        synchronized (this.lock) {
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
        }
    }

    public void closeIfMatches(String str) {
        synchronized (this.lock) {
            if (str != null) {
                if (str.equals(this.openBookId)) {
                    closeLocked();
                }
            }
        }
    }

    public void close() {
        synchronized (this.lock) {
            closeLocked();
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
