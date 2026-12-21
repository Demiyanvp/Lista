package app.lista.reader;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import org.json.JSONObject;

/**
 * Persistent per-book PDF text transcripts (embedded text + OCR result).
 * Stored as one JSON file per book under filesDir/transcripts/, so the costly
 * recognition work is never repeated and can be deleted independently of the
 * book file itself.
 */
public final class TranscriptStore {

    private TranscriptStore() {
    }

    public static File dirFor(File filesDir) {
        File dir = new File(filesDir, "transcripts");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File fileFor(File filesDir, String bookId) {
        return new File(dirFor(filesDir), bookId + ".json");
    }

    public static boolean exists(File filesDir, String bookId) {
        File f = fileFor(filesDir, bookId);
        return f.isFile() && f.length() > 0;
    }

    /** Returns the parsed transcript or null when missing/corrupt. */
    public static JSONObject load(File filesDir, String bookId) {
        File f = fileFor(filesDir, bookId);
        if (!f.isFile() || f.length() == 0) return null;
        try {
            byte[] data = readAll(f);
            if (data.length == 0) return null;
            return new JSONObject(new String(data, "UTF-8"));
        } catch (Throwable t) {
            return null;
        }
    }

    public static void save(File filesDir, String bookId, JSONObject data) throws IOException {
        File f = fileFor(filesDir, bookId);
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        byte[] data2 = data.toString().getBytes("UTF-8");
        FileOutputStream os = new FileOutputStream(tmp);
        try {
            os.write(data2);
            os.getFD().sync();
        } finally {
            os.close();
        }
        if (f.exists() && !f.delete()) {
            // fall through: rename below still replaces on POSIX
        }
        if (!tmp.renameTo(f)) {
            throw new IOException("Не удалось сохранить расшифровку PDF");
        }
    }

    public static boolean delete(File filesDir, String bookId) {
        File f = fileFor(filesDir, bookId);
        return !f.exists() || f.delete();
    }

    private static byte[] readAll(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] data = new byte[(int) f.length()];
            int off = 0;
            while (off < data.length) {
                int n = in.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
            return data;
        } finally {
            in.close();
        }
    }
}
