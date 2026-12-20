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

        public static void extractAssetZipIfNeeded(Context context, String str, File file, String str2) throws IOException {
            InputStream inputStream;
            ZipInputStream zipInputStream;
            if (new File(file, str2).isFile()) {
                return;
            }
            File file2 = new File(file.getParentFile(), file.getName() + ".tmp");
            deleteRec(file2);
            if (!file2.mkdirs()) {
                throw new IOException("Не удалось создать папку для голоса: " + file2.getName());
            }
            String str3 = file2.getCanonicalPath() + File.separator;
            byte[] bArr = new byte[32768];
            InputStream inputStream2 = null;
            try {
                inputStream = context.getAssets().open(str);
                try {
                    zipInputStream = new ZipInputStream(new BufferedInputStream(inputStream, 32768));
                    while (true) {
                        try {
                            ZipEntry nextEntry = zipInputStream.getNextEntry();
                            if (nextEntry != null) {
                                String name = nextEntry.getName();
                                if (name != null && !name.isEmpty() && !name.contains("..")) {
                                    File file3 = new File(file2, name);
                                    if (!file3.getCanonicalPath().startsWith(str3)) {
                                        throw new IOException("Unsafe zip entry: " + name);
                                    }
                                    if (nextEntry.isDirectory()) {
                                        file3.mkdirs();
                                    } else {
                                        File parentFile = file3.getParentFile();
                                        if (parentFile != null && !parentFile.exists()) {
                                            parentFile.mkdirs();
                                        }
                                        BufferedOutputStream bufferedOutputStream = new BufferedOutputStream(new FileOutputStream(file3), 32768);
                                        while (true) {
                                            try {
                                                int read = zipInputStream.read(bArr);
                                                if (read <= 0) {
                                                    break;
                                                } else {
                                                    bufferedOutputStream.write(bArr, 0, read);
                                                }
                                            } finally {
                                                IoUtils.closeQuietly(bufferedOutputStream);
                                            }
                                        }
                                    }
                                    zipInputStream.closeEntry();
                                }
                            } else {
                                IoUtils.closeQuietly(zipInputStream);
                                IoUtils.closeQuietly(inputStream);
                                FileOutputStream fileOutputStream = new FileOutputStream(new File(file2, str2));
                                try {
                                    fileOutputStream.write(49);
                                    IoUtils.closeQuietly(fileOutputStream);
                                    deleteRec(file);
                                    if (file2.renameTo(file)) {
                                        return;
                                    }
                                    deleteRec(file2);
                                    throw new IOException("Не удалось завершить распаковку голоса");
                                } catch (Throwable th) {
                                    IoUtils.closeQuietly(fileOutputStream);
                                    throw th;
                                }
                            }
                        } catch (IOException e) {
                            e = e;
                            inputStream2 = inputStream;
                            try {
                                deleteRec(file2);
                                throw e;
                            } catch (Throwable th2) {
                                th = th2;
                                inputStream = inputStream2;
                                inputStream2 = zipInputStream;
                                IoUtils.closeQuietly(inputStream2);
                                IoUtils.closeQuietly(inputStream);
                                throw th;
                            }
                        } catch (Throwable th3) {
                            th = th3;
                            inputStream2 = zipInputStream;
                            IoUtils.closeQuietly(inputStream2);
                            IoUtils.closeQuietly(inputStream);
                            throw th;
                        }
                    }
                } catch (IOException e2) {
                    e = e2;
                    zipInputStream = null;
                } catch (Throwable th4) {
                    th = th4;
                    IoUtils.closeQuietly(inputStream2);
                    IoUtils.closeQuietly(inputStream);
                    throw th;
                }
            } catch (IOException e3) {
                e = e3;
                zipInputStream = null;
            } catch (Throwable th5) {
                th = th5;
                inputStream = null;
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
