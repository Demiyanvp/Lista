package app.lista.reader;

import android.graphics.Bitmap;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import android.content.Context;
import android.content.res.AssetManager;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Offline PP-OCRv5 mobile inference adapter. Bundled ONNX assets are copied
 * into the app-private files/ocr/ppocrv5_mobile/ directory on first use.
 */
public final class PpOcrV5Mobile implements AutoCloseable {
    public static final String MODEL_DIRECTORY = "ocr/ppocrv5_mobile";
    private static final int DET_MAX_SIDE = 960;
    private static final int REC_HEIGHT = 48;
    private static final int REC_WIDTH = 320;
    private static final float DET_THRESHOLD = 0.30f;
    private final OrtSession detector;
    private final OrtSession recognizer;
    private final OrtEnvironment environment;
    private final String detInput;
    private final String recInput;
    private final List<String> dictionary;

    public static boolean isInstalled(File filesDir) {
        File dir = new File(filesDir, MODEL_DIRECTORY);
        return new File(dir, "det.onnx").isFile()
                && new File(dir, "rec.onnx").isFile()
                && new File(dir, "ppocrv5_mobile_dict.txt").isFile();
    }

    /** Copies optional models packaged under assets/ocr/ppocrv5_mobile into app-private storage. */
    public static void installBundledModels(Context context) {
        File destination = new File(context.getFilesDir(), MODEL_DIRECTORY);
        String[] names = {"det.onnx", "rec.onnx", "ppocrv5_mobile_dict.txt"};
        AssetManager assets = context.getAssets();
        for (String name : names) {
            File target = new File(destination, name);
            if (target.isFile()) continue;
            InputStream input = null;
            FileOutputStream output = null;
            try {
                if (!destination.exists() && !destination.mkdirs()) continue;
                input = assets.open("ocr/ppocrv5_mobile/" + name);
                output = new FileOutputStream(target);
                byte[] buffer = new byte[32768];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                output.getFD().sync();
            } catch (Exception ignored) {
                if (target.exists()) target.delete();
            } finally {
                try { if (input != null) input.close(); } catch (Exception ignored) {}
                try { if (output != null) output.close(); } catch (Exception ignored) {}
            }
        }
    }

    public PpOcrV5Mobile(File filesDir) throws Exception {
        File dir = new File(filesDir, MODEL_DIRECTORY);
        File detFile = new File(dir, "det.onnx");
        File recFile = new File(dir, "rec.onnx");
        File dictFile = new File(dir, "ppocrv5_mobile_dict.txt");
        if (!isInstalled(filesDir)) {
            throw new IllegalStateException("PP-OCRv5 Mobile модели не установлены");
        }
        this.environment = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        options.setIntraOpNumThreads(2);
        this.detector = environment.createSession(detFile.getAbsolutePath(), options);
        this.recognizer = environment.createSession(recFile.getAbsolutePath(), options);
        options.close();
        this.detInput = detector.getInputNames().iterator().next();
        this.recInput = recognizer.getInputNames().iterator().next();
        this.dictionary = loadDictionary(dictFile);
    }

    /** Recognizes a rendered PDF page and returns text in approximate reading order. */
    public String recognize(Bitmap source) throws Exception {
        List<OcrLine> lines = recognizeLines(source);
        StringBuilder text = new StringBuilder();
        int previousY = -1;
        for (OcrLine line : lines) {
            if (previousY >= 0 && Math.abs(line.centerY - previousY) > Math.max(18, line.heightPx)) text.append('\n');
            if (text.length() > 0 && text.charAt(text.length() - 1) != '\n') text.append(' ');
            text.append(line.text);
            previousY = line.centerY;
        }
        return text.toString().trim();
    }

    /** One detected text line with normalized (0..1) bounding box of the source bitmap. */
    public static final class OcrLine {
        public final String text;
        public final float x;
        public final float y;
        public final float w;
        public final float h;
        public final int centerY;
        public final int heightPx;

        OcrLine(String text, float x, float y, float w, float h, int centerY, int heightPx) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.centerY = centerY;
            this.heightPx = heightPx;
        }
    }

    /**
     * Detects and recognizes every text line of a rendered page, preserving
     * reading order and per-line bounding boxes (normalized to the bitmap).
     * Used to build persistent transcripts that can highlight the line currently
     * being read aloud directly over the page image.
     */
    public List<OcrLine> recognizeLines(Bitmap source) throws Exception {
        List<OcrLine> out = new ArrayList<>();
        if (source == null || source.getWidth() < 2 || source.getHeight() < 2) return out;
        float scale = Math.min(1f, DET_MAX_SIDE / (float) Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(32, ((int) (source.getWidth() * scale) / 32) * 32);
        int height = Math.max(32, ((int) (source.getHeight() * scale) / 32) * 32);
        Bitmap inputBitmap = Bitmap.createScaledBitmap(source, width, height, true);
        List<Box> boxes;
        try {
            boxes = detect(inputBitmap, source.getWidth(), source.getHeight());
        } finally {
            if (inputBitmap != source && !inputBitmap.isRecycled()) inputBitmap.recycle();
        }
        Collections.sort(boxes, new Comparator<Box>() {
            @Override public int compare(Box a, Box b) {
                int line = Integer.compare(a.top / 16, b.top / 16);
                return line != 0 ? line : Integer.compare(a.left, b.left);
            }
        });
        float srcW = source.getWidth();
        float srcH = source.getHeight();
        for (Box box : boxes) {
            String line = recognizeCrop(source, box);
            if (line.isEmpty()) continue;
            out.add(new OcrLine(line,
                    box.left / srcW, box.top / srcH,
                    Math.max(0.005f, (box.right - box.left) / srcW),
                    Math.max(0.004f, (box.bottom - box.top) / srcH),
                    box.centerY(), box.height()));
        }
        return out;
    }

    private List<Box> detect(Bitmap bitmap, int originalWidth, int originalHeight) throws Exception {
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        FloatBuffer input = FloatBuffer.allocate(3 * w * h);
        int[] pixels = new int[w * h];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        for (int c = 0; c < 3; c++) for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            int channel = c == 0 ? (p >> 16) & 255 : c == 1 ? (p >> 8) & 255 : p & 255;
            input.put((channel / 255f - 0.5f) / 0.5f);
        }
        input.rewind();
        OnnxTensor tensor = OnnxTensor.createTensor(environment, input, new long[]{1, 3, h, w});
        float[][][][] probability;
        try (OrtSession.Result result = detector.run(Collections.singletonMap(detInput, tensor))) {
            Object value = result.get(0).getValue();
            if (!(value instanceof float[][][][])) throw new IllegalStateException("Неподдерживаемый выход PP-OCRv5 detector");
            probability = (float[][][][]) value;
        } finally { tensor.close(); }
        float[][] map = probability[0][0];
        int mh = map.length, mw = map[0].length;
        boolean[] seen = new boolean[mh * mw];
        int[] queue = new int[mh * mw];
        List<Box> boxes = new ArrayList<>();
        float sx = originalWidth / (float) mw, sy = originalHeight / (float) mh;
        for (int y = 0; y < mh; y++) for (int x = 0; x < mw; x++) {
            int start = y * mw + x;
            if (seen[start] || map[y][x] < DET_THRESHOLD) continue;
            int head = 0, tail = 0, left = x, right = x, top = y, bottom = y;
            queue[tail++] = start; seen[start] = true;
            while (head < tail) {
                int at = queue[head++], cy = at / mw, cx = at % mw;
                left = Math.min(left, cx); right = Math.max(right, cx);
                top = Math.min(top, cy); bottom = Math.max(bottom, cy);
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                    int nx = cx + dx, ny = cy + dy;
                    if (nx < 0 || nx >= mw || ny < 0 || ny >= mh) continue;
                    int n = ny * mw + nx;
                    if (!seen[n] && map[ny][nx] >= DET_THRESHOLD) { seen[n] = true; queue[tail++] = n; }
                }
            }
            if (tail < 6 || right - left < 2 || bottom - top < 2) continue;
            boxes.add(new Box(clamp((int) (left * sx), 0, originalWidth - 1),
                    clamp((int) (top * sy), 0, originalHeight - 1),
                    clamp((int) ((right + 1) * sx), 1, originalWidth),
                    clamp((int) ((bottom + 1) * sy), 1, originalHeight)));
        }
        return boxes;
    }

    private String recognizeCrop(Bitmap page, Box box) throws Exception {
        int left = clamp(box.left - 3, 0, page.getWidth() - 1);
        int top = clamp(box.top - 3, 0, page.getHeight() - 1);
        int right = clamp(box.right + 3, left + 1, page.getWidth());
        int bottom = clamp(box.bottom + 3, top + 1, page.getHeight());
        Bitmap crop = Bitmap.createBitmap(page, left, top, right - left, bottom - top);
        float ratio = Math.min(REC_WIDTH / (float) crop.getWidth(), REC_HEIGHT / (float) crop.getHeight());
        int rw = Math.max(1, Math.min(REC_WIDTH, Math.round(crop.getWidth() * ratio)));
        Bitmap scaled = Bitmap.createScaledBitmap(crop, rw, REC_HEIGHT, true);
        if (crop != page) crop.recycle();
        int[] pixels = new int[rw * REC_HEIGHT]; scaled.getPixels(pixels, 0, rw, 0, 0, rw, REC_HEIGHT); scaled.recycle();
        FloatBuffer input = FloatBuffer.allocate(3 * REC_HEIGHT * REC_WIDTH);
        for (int c = 0; c < 3; c++) for (int y = 0; y < REC_HEIGHT; y++) for (int x = 0; x < REC_WIDTH; x++) {
            int p = x < rw ? pixels[y * rw + x] : 0xffffffff;
            int channel = c == 0 ? (p >> 16) & 255 : c == 1 ? (p >> 8) & 255 : p & 255;
            input.put((channel / 255f - 0.5f) / 0.5f);
        }
        input.rewind();
        OnnxTensor tensor = OnnxTensor.createTensor(environment, input, new long[]{1, 3, REC_HEIGHT, REC_WIDTH});
        try (OrtSession.Result result = recognizer.run(Collections.singletonMap(recInput, tensor))) {
            Object value = result.get(0).getValue();
            if (!(value instanceof float[][][])) return "";
            return decode((float[][][]) value);
        } finally { tensor.close(); }
    }

    private String decode(float[][][] logits) {
        if (logits.length == 0) return "";
        float[][] steps = logits[0];
        StringBuilder out = new StringBuilder();
        int previous = 0;
        for (float[] step : steps) {
            int best = 0;
            for (int i = 1; i < step.length; i++) if (step[i] > step[best]) best = i;
            if (best != 0 && best != previous && best - 1 < dictionary.size()) out.append(dictionary.get(best - 1));
            previous = best;
        }
        return out.toString().trim();
    }

    private static List<String> loadDictionary(File file) throws Exception {
        List<String> items = new ArrayList<>();
        BufferedReader reader = new BufferedReader(new FileReader(file));
        try { String line; while ((line = reader.readLine()) != null) items.add(line); }
        finally { reader.close(); }
        if (items.isEmpty()) throw new IllegalStateException("Пустой словарь PP-OCRv5");
        return items;
    }
    private static int clamp(int n, int lo, int hi) { return Math.max(lo, Math.min(hi, n)); }
    @Override public void close() { try { detector.close(); } catch (Exception ignored) {} try { recognizer.close(); } catch (Exception ignored) {} }
    private static final class Box {
        final int left, top, right, bottom;
        Box(int l, int t, int r, int b) { left=l; top=t; right=r; bottom=b; }
        int centerY() { return (top + bottom) / 2; }
        int height() { return bottom - top; }
    }
}
