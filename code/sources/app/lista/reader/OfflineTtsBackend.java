package app.lista.reader;

import android.content.Context;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/* loaded from: classes.dex */
public interface OfflineTtsBackend {

    public interface CancelCheck {
        boolean isCancelled();
    }

    public interface StatusCallback {
        void onStatus(String str);
    }

    public interface StreamSink {
        boolean onPcm(short[] sArr, int i, int i2);
    }

    String getEngineId();

    String getEngineTitle();

    String getLicenseNote();

    int getMaxChunkLength();

    String getVoiceIdForGender(String str);

    String getVoiceLabel(String str);

    List<VoiceOption> getVoices();

    boolean isAvailable();

    boolean prefersLookahead();

    void prepareVoice(String str, boolean z, StatusCallback statusCallback) throws Exception;

    void releaseModels();

    boolean supportsPitchControl();

    PcmChunk synthesizeBuffer(String str, String str2, float f, CancelCheck cancelCheck) throws Exception;

    void synthesizeStream(String str, String str2, float f, float f2, CancelCheck cancelCheck, StreamSink streamSink) throws Exception;

    public static final class VoiceOption {
        public final String gender;
        public final String id;
        public final String label;
        public final String subtitle;

        public VoiceOption(String str, String str2, String str3, String str4) {
            this.id = str;
            this.label = str2;
            this.gender = str3;
            this.subtitle = str4;
        }
    }

    public static final class PcmChunk {
        public final int sampleRate;
        public final short[] samples;

        public PcmChunk(short[] sArr, int i) {
            this.samples = sArr;
            this.sampleRate = i;
        }
    }

    default String getVoiceIdForRole(String str, String str2) {
        return getVoiceIdForGender(str);
    }

    public static final class AssetHelper {
        private AssetHelper() {
        }

        public static boolean assetExists(Context context, String str) {
            try {
                IoUtils.closeQuietly(context.getAssets().open(str));
                return true;
            } catch (IOException unused) {
                IoUtils.closeQuietly(null);
                return false;
            } catch (Throwable th) {
                IoUtils.closeQuietly(null);
                throw th;
            }
        }

        public static void extractAssetZipIfNeeded(Context context, String assetPath, File destination, String markerName) throws IOException {
            if (new File(destination, markerName).isFile()) return;
            File parent = destination.getParentFile();
            if (parent == null) throw new IOException("Не удалось определить каталог для модели");
            if (!parent.exists() && !parent.mkdirs()) throw new IOException("Не удалось создать каталог: " + parent.getAbsolutePath());
            File temporary = new File(parent, destination.getName() + ".tmp");
            deleteRec(temporary);
            if (!temporary.mkdirs()) throw new IOException("Не удалось создать папку для голоса: " + temporary.getName());
            String root = temporary.getCanonicalPath() + File.separator;
            try (InputStream input = context.getAssets().open(assetPath);
                 ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input, 32768))) {
                ZipEntry entry;
                byte[] buffer = new byte[32768];
                while ((entry = zip.getNextEntry()) != null) {
                    String name = entry.getName();
                    if (name == null || name.isEmpty() || name.startsWith("/") || name.contains("..")) {
                        zip.closeEntry();
                        continue;
                    }
                    File outputFile = new File(temporary, name);
                    if (!outputFile.getCanonicalPath().startsWith(root)) throw new IOException("Unsafe zip entry: " + name);
                    if (entry.isDirectory()) {
                        if (!outputFile.isDirectory() && !outputFile.mkdirs()) throw new IOException("Не удалось создать каталог модели");
                    } else {
                        File outputParent = outputFile.getParentFile();
                        if (outputParent != null && !outputParent.exists() && !outputParent.mkdirs()) throw new IOException("Не удалось создать каталог модели");
                        try (BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(outputFile), 32768)) {
                            int count;
                            while ((count = zip.read(buffer)) != -1) output.write(buffer, 0, count);
                        }
                    }
                    zip.closeEntry();
                }
            } catch (IOException error) {
                deleteRec(temporary);
                throw error;
            }
            try (FileOutputStream marker = new FileOutputStream(new File(temporary, markerName))) {
                marker.write('1');
            } catch (IOException error) {
                deleteRec(temporary);
                throw error;
            }
            deleteRec(destination);
            if (!temporary.renameTo(destination)) {
                deleteRec(temporary);
                throw new IOException("Не удалось завершить распаковку голоса");
            }
        }

        public static void copyAssetFileIfNeeded(Context context, String assetPath, File destination) throws IOException {
            if (destination.isFile() && destination.length() > 0) return;
            File parent = destination.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("Не удалось создать каталог модели: " + parent.getAbsolutePath());
            }
            File temporary = new File(parent, destination.getName() + ".tmp");
            if (temporary.exists() && !temporary.delete()) {
                throw new IOException("Не удалось удалить временный файл: " + temporary.getAbsolutePath());
            }
            try (BufferedInputStream input = new BufferedInputStream(context.getAssets().open(assetPath), 65536);
                 BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(temporary), 65536)) {
                byte[] buffer = new byte[65536];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                output.flush();
            } catch (IOException error) {
                temporary.delete();
                throw error;
            }
            if (destination.exists() && !destination.delete()) {
                temporary.delete();
                throw new IOException("Не удалось заменить файл модели: " + destination.getName());
            }
            if (!temporary.renameTo(destination)) {
                temporary.delete();
                throw new IOException("Не удалось сохранить файл модели: " + destination.getName());
            }
        }

        public static void deleteRec(File file) {
            File[] listFiles;
            if (file == null || !file.exists()) {
                return;
            }
            if (file.isDirectory() && (listFiles = file.listFiles()) != null) {
                for (File file2 : listFiles) {
                    deleteRec(file2);
                }
            }
            file.delete();
        }
    }
}
