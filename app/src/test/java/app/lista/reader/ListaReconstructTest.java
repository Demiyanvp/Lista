package app.lista.reader;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.Assert.*;

/**
 * Regression for the "бесконечное восстановление весов" bug: FP16 patch rows
 * in reconstruct.tsv must ONLY copy converted weights — the cosine/sine table
 * generation may run for COS/SIN rows only. The reconstructed (broken) code
 * fell through to table generation for FP16 rows too, treating the patch
 * length as a table size: minutes of pointless work on-device and sine-garbage
 * written over the freshly patched model weights.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ListaReconstructTest {

    @Test
    public void fp16PatchDoesNotClobberModelAndCosTableWritesOnlyItsSlot() throws Exception {
        File dir = new File(RuntimeEnvironment.getApplication().getFilesDir(), "recon_test");
        deleteRec(dir);
        assertTrue(dir.mkdirs());

        // Target model:128 bytes of 0xAA filler.
        File model = new File(dir, "model.bin");
        byte[] pristine = new byte[128];
        Arrays.fill(pristine, (byte) 0xAA);
        writeFile(model, pristine);

        // FP16 source: two halfs —1.0 (0x3C00), 2.0 (0x4000), little-endian.
        File fp16 = new File(dir, "fp16_weights.bin");
        writeFile(fp16, new byte[]{0x00, 0x3C, 0x00, 0x40});

        // tsv: FP16 patch of2 elems at offset10 (writes8 bytes → [10..18)),
        //      COS table of4 at offset40 (writes32 bytes → [40..72)).
        File tsv = new File(dir, "reconstruct.tsv");
        String rows = "FP16\tmodel.bin\t10\t2\t0\nCOS\tmodel.bin\t40\t4\n";
        writeFile(tsv, rows.getBytes(StandardCharsets.UTF_8));

        SileroNeuralBackend.reconstructModelsIfNeeded(dir);

        byte[] out = readFile(model);

        // fp32 patches:1.0f → 00 00 80 3F, 2.0f → 00 00 00 40 (little-endian).
        assertEquals("patch byte0", 0x00, out[10] & 0xFF);
        assertEquals("patch byte1", 0x00, out[11] & 0xFF);
        assertEquals("patch byte2", 0x80, out[12] & 0xFF);
        assertEquals("patch byte3", 0x3F, out[13] & 0xFF);
        assertEquals("patch byte4", 0x00, out[14] & 0xFF);
        assertEquals("patch byte5", 0x00, out[15] & 0xFF);
        assertEquals("patch byte6", 0x00, out[16] & 0xFF);
        assertEquals("patch byte7", 0x40, out[17] & 0xFF);

        // THE BUG: pre-fix code also generated a2-element "table" (16 bytes)
        // at offset10, clobbering [10..26) with sine garbage.
        for (int i = 18; i < 40; i++) {
            assertEquals("model clobbered at " + i, (byte) 0xAA, out[i]);
        }

        // COS table landed in its own slot [40..72); first value = cos(0) =1.0
        // → rawLongBits =0x3FF0000000000000 → LE bytes … F0 3F.
        assertEquals("cos[0] b6", 0xF0, out[46] & 0xFF);
        assertEquals("cos[0] b7", 0x3F, out[47] & 0xFF);

        // Region after the table untouched.
        for (int i = 72; i < 128; i++) {
            assertEquals("tail clobbered at " + i, (byte) 0xAA, out[i]);
        }

        // On success the source artifacts are removed.
        assertFalse("fp16 source must be deleted", fp16.exists());
        assertFalse("tsv must be deleted", tsv.exists());
    }

    private static void writeFile(File f, byte[] data) throws IOException {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(data);
        }
    }

    private static byte[] readFile(File f) throws IOException {
        byte[] data = new byte[(int) f.length()];
        try (FileInputStream in = new FileInputStream(f)) {
            int off = 0;
            while (off < data.length) {
                int n = in.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
        }
        return data;
    }

    private static void deleteRec(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) deleteRec(c);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
