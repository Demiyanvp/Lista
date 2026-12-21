package app.lista.reader;

import android.content.ContentValues;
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

import static org.junit.Assert.*;

/**
 * End-to-end backup tests: export -> wipe -> import must restore the library.
 * Reproduces the "backup does not work" report against the reconstructed code.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ListaBackupTest {

    private Context ctx;
    private ListaDb db;
    private BookStorage storage;
    private BackupManager backup;

    @Before
    public void setUp() {
        ctx = RuntimeEnvironment.getApplication();
        db = new ListaDb(ctx);
        storage = new BookStorage(ctx, db);
        backup = new BackupManager(ctx, db, storage);
    }

    @After
    public void tearDown() {
        try { db.close(); } catch (Exception ignored) {}
    }

    private static final String BOOK_ID = "bak-test-1";

    private void insertTestBook() throws Exception {
        byte[] data = "Привет, мир! Это тестовая книга для резервной копии.".getBytes("UTF-8");
        File f = new File(storage.getBooksDir(), "bak_test.txt");
        try (FileOutputStream os = new FileOutputStream(f)) { os.write(data); }
        ContentValues cv = new ContentValues();
        cv.put("id", BOOK_ID);
        cv.put("title", "Тестовая книга");
        cv.put("format", "txt");
        cv.put("file_name", "bak_test.txt");
        cv.put("storage_mode", "copy");
        cv.put("local_path", "bak_test.txt");
        cv.put("char_count", data.length);
        cv.put("added_at", System.currentTimeMillis());
        db.upsertBook(cv);
        assertNotNull("book must be inserted", db.getBookJson(BOOK_ID));
    }

    private void wipeBook() throws Exception {
        db.getWritableDatabase().delete("books", "id=?", new String[]{BOOK_ID});
        File f = new File(storage.getBooksDir(), "bak_test.txt");
        if (f.exists()) assertTrue(f.delete());
        assertNull("book must be gone", db.getBookJson(BOOK_ID));
    }

    @Test
    public void zipBackupRoundTripRestoresBookAndFile() throws Exception {
        insertTestBook();

        File out = new File(ctx.getCacheDir(), "backup_zip_test.zip");
        if (out.exists()) assertTrue(out.delete());

        JSONObject exported = backup.exportBackup(Uri.fromFile(out), true);
        assertNotNull("export must return a result", exported);
        assertTrue("zip must be written, size=" + out.length(), out.length() > 100);
        assertTrue("at least one book counted", exported.optInt("books", 0) >= 1);

        wipeBook();

        JSONObject imported = backup.importBackup(Uri.fromFile(out));
        assertNotNull("import must return a result", imported);

        JSONObject restored = db.getBookJson(BOOK_ID);
        assertNotNull("book must be restored", restored);
        assertEquals("Тестовая книга", restored.optString("title"));

        String restoredLocalPath = restored.optString("localPath", "");
        assertFalse("restored book must point at a local file", restoredLocalPath.isEmpty());
        File restoredFile = new File(storage.getBooksDir(), restoredLocalPath);
        assertTrue("book file must be restored: " + restoredLocalPath, restoredFile.exists());
        assertEquals("restored file must keep content",
                "Привет, мир! Это тестовая книга для резервной копии.",
                new String(readAll(restoredFile), "UTF-8"));
    }

    @Test
    public void jsonManifestBackupRoundTrip() throws Exception {
        insertTestBook();

        File out = new File(ctx.getCacheDir(), "backup_json_test.json");
        if (out.exists()) assertTrue(out.delete());

        JSONObject exported = backup.exportBackup(Uri.fromFile(out), false);
        assertNotNull(exported);
        assertTrue("manifest must be written, size=" + out.length(), out.length() > 50);

        wipeBook();

        JSONObject imported = backup.importBackup(Uri.fromFile(out));
        assertNotNull(imported);
        assertNotNull("book must be restored from manifest", db.getBookJson(BOOK_ID));
    }





    private static byte[] readAll(File f) throws Exception {
        byte[] buf = new byte[(int) f.length()];
        try (FileInputStream in = new FileInputStream(f)) {
            int off = 0, r;
            while (off < buf.length && (r = in.read(buf, off, buf.length - off)) > 0) off += r;
        }
        return buf;
    }
}
