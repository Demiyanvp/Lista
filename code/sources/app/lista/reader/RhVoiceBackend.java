package app.lista.reader;

import android.content.Context;
import android.util.Log;
import app.lista.reader.OfflineTtsBackend;
import com.github.olga_yakovleva.rhvoice.LogLevel;
import com.github.olga_yakovleva.rhvoice.Logger;
import com.github.olga_yakovleva.rhvoice.SynthesisParameters;
import com.github.olga_yakovleva.rhvoice.TTSClient;
import com.github.olga_yakovleva.rhvoice.TTSEngine;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/* loaded from: classes.dex */
public final class RhVoiceBackend implements OfflineTtsBackend {
    private static final String MARKER = ".ready-v1";
    private static final Logger SAFE_LOGGER = new Logger() { // from class: app.lista.reader.RhVoiceBackend.1
        @Override // com.github.olga_yakovleva.rhvoice.Logger
        public void log(String str, LogLevel logLevel, String str2) {
            if (logLevel == LogLevel.ERROR || logLevel == LogLevel.WARNING) {
                Log.w(RhVoiceBackend.TAG, "[" + str + "] " + str2);
            }
        }
    };
    private static final String TAG = "ListaRHVoice";
    private final boolean available;
    private final Context context;
    private TTSEngine engine;
    private final List<OfflineTtsBackend.VoiceOption> voices;
    private final Object engineLock = new Object();
    private String annaProfile = "Anna";
    private String aleksandrProfile = "Aleksandr";

    @Override // app.lista.reader.OfflineTtsBackend
    public String getEngineId() {
        return "rhvoice";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getEngineTitle() {
        return "RHVoice · встроенный офлайн";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getLicenseNote() {
        return "Встроенный диктор: RHVoice 1.18.5 (Анна, Александр) · GPL-3.0 / LGPL-2.1";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public int getMaxChunkLength() {
        return 650;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public boolean prefersLookahead() {
        return false;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public boolean supportsPitchControl() {
        return true;
    }

    public RhVoiceBackend(Context context) {
        Context applicationContext = context.getApplicationContext();
        this.context = applicationContext;
        boolean assetExists = OfflineTtsBackend.AssetHelper.assetExists(applicationContext, "rhvoice/ru-lang.zip");
        ArrayList arrayList = new ArrayList();
        if (assetExists && OfflineTtsBackend.AssetHelper.assetExists(applicationContext, "rhvoice/anna.zip")) {
            arrayList.add(new OfflineTtsBackend.VoiceOption("anna", "Анна", DialogueSegmenter.ROLE_FEMALE, "Женский · мягкий, тёплый (RHVoice)"));
        }
        if (assetExists && OfflineTtsBackend.AssetHelper.assetExists(applicationContext, "rhvoice/aleksandr.zip")) {
            arrayList.add(new OfflineTtsBackend.VoiceOption("aleksandr", "Александр", DialogueSegmenter.ROLE_MALE, "Мужской · классический диктор (RHVoice)"));
        }
        this.voices = Collections.unmodifiableList(arrayList);
        this.available = !arrayList.isEmpty();
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public boolean isAvailable() {
        return this.available;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public List<OfflineTtsBackend.VoiceOption> getVoices() {
        return this.voices;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getVoiceIdForGender(String str) {
        if (DialogueSegmenter.ROLE_MALE.equals(str)) {
            for (OfflineTtsBackend.VoiceOption voiceOption : this.voices) {
                if (DialogueSegmenter.ROLE_MALE.equals(voiceOption.gender)) {
                    return voiceOption.id;
                }
            }
        }
        for (OfflineTtsBackend.VoiceOption voiceOption2 : this.voices) {
            if (DialogueSegmenter.ROLE_FEMALE.equals(voiceOption2.gender)) {
                return voiceOption2.id;
            }
        }
        return this.voices.isEmpty() ? "" : this.voices.get(0).id;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getVoiceLabel(String str) {
        for (OfflineTtsBackend.VoiceOption voiceOption : this.voices) {
            if (voiceOption.id.equals(str)) {
                return voiceOption.label;
            }
        }
        return this.voices.isEmpty() ? "Диктор" : this.voices.get(0).label;
    }

    /* JADX WARN: Removed duplicated region for block: B:26:0x00a6 A[Catch: all -> 0x00fb, TryCatch #0 {, blocks: (B:4:0x0003, B:6:0x0007, B:9:0x0009, B:11:0x0052, B:13:0x005a, B:15:0x0067, B:17:0x006f, B:23:0x0084, B:24:0x0089, B:26:0x00a6, B:27:0x00b6, B:29:0x00be, B:31:0x00d0, B:32:0x00d5, B:33:0x00f9), top: B:3:0x0003 }] */
    /* JADX WARN: Removed duplicated region for block: B:29:0x00be A[Catch: all -> 0x00fb, TryCatch #0 {, blocks: (B:4:0x0003, B:6:0x0007, B:9:0x0009, B:11:0x0052, B:13:0x005a, B:15:0x0067, B:17:0x006f, B:23:0x0084, B:24:0x0089, B:26:0x00a6, B:27:0x00b6, B:29:0x00be, B:31:0x00d0, B:32:0x00d5, B:33:0x00f9), top: B:3:0x0003 }] */
    /* JADX WARN: Removed duplicated region for block: B:31:0x00d0 A[Catch: all -> 0x00fb, TryCatch #0 {, blocks: (B:4:0x0003, B:6:0x0007, B:9:0x0009, B:11:0x0052, B:13:0x005a, B:15:0x0067, B:17:0x006f, B:23:0x0084, B:24:0x0089, B:26:0x00a6, B:27:0x00b6, B:29:0x00be, B:31:0x00d0, B:32:0x00d5, B:33:0x00f9), top: B:3:0x0003 }] */
    @Override // app.lista.reader.OfflineTtsBackend
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public void prepareVoice(String str, boolean z, OfflineTtsBackend.StatusCallback statusCallback) throws Exception {
        boolean z2;
        synchronized (this.engineLock) {
            if (this.engine != null) {
                return;
            }
            RussianStressProcessor.ensureLoaded(this.context);
            File file = new File(this.context.getFilesDir(), "rhvoice");
            File file2 = new File(file, "languages/Russian");
            File file3 = new File(file, "voices/Anna");
            File file4 = new File(file, "voices/Aleksandr");
            File file5 = new File(file, "config");
            File file6 = new File(file, "pkg");
            file5.mkdirs();
            file6.mkdirs();
            if (new File(file2, MARKER).isFile() && ((!hasVoice("anna") || new File(file3, MARKER).isFile()) && (!hasVoice("aleksandr") || new File(file4, MARKER).isFile()))) {
                z2 = false;
                if (z2 && statusCallback != null) {
                    statusCallback.onStatus("Распаковка голосов (1 раз)…");
                }
                ArrayList arrayList = new ArrayList();
                OfflineTtsBackend.AssetHelper.extractAssetZipIfNeeded(this.context, "rhvoice/ru-lang.zip", file2, MARKER);
                arrayList.add(file2.getAbsolutePath());
                if (hasVoice("anna")) {
                    OfflineTtsBackend.AssetHelper.extractAssetZipIfNeeded(this.context, "rhvoice/anna.zip", file3, MARKER);
                    arrayList.add(file3.getAbsolutePath());
                }
                if (hasVoice("aleksandr")) {
                    OfflineTtsBackend.AssetHelper.extractAssetZipIfNeeded(this.context, "rhvoice/aleksandr.zip", file4, MARKER);
                    arrayList.add(file4.getAbsolutePath());
                }
                if (statusCallback != null) {
                    statusCallback.onStatus("Запуск диктора RHVoice…");
                }
                TTSEngine tTSEngine = new TTSEngine("", file5.getAbsolutePath(), (String[]) arrayList.toArray(new String[0]), file6.getAbsolutePath(), SAFE_LOGGER);
                tTSEngine.configure("quality", "standard");
                this.engine = tTSEngine;
            }
            z2 = true;
            if (z2) {
                statusCallback.onStatus("Распаковка голосов (1 раз)…");
            }
            ArrayList arrayList2 = new ArrayList();
            OfflineTtsBackend.AssetHelper.extractAssetZipIfNeeded(this.context, "rhvoice/ru-lang.zip", file2, MARKER);
            arrayList2.add(file2.getAbsolutePath());
            if (hasVoice("anna")) {
            }
            if (hasVoice("aleksandr")) {
            }
            if (statusCallback != null) {
            }
            TTSEngine tTSEngine2 = new TTSEngine("", file5.getAbsolutePath(), (String[]) arrayList2.toArray(new String[0]), file6.getAbsolutePath(), SAFE_LOGGER);
            tTSEngine2.configure("quality", "standard");
            this.engine = tTSEngine2;
        }
    }

    private boolean hasVoice(String str) {
        Iterator<OfflineTtsBackend.VoiceOption> it = this.voices.iterator();
        while (it.hasNext()) {
            if (it.next().id.equals(str)) {
                return true;
            }
        }
        return false;
    }

    private String resolveProfile(String str) {
        if ("aleksandr".equals(str) && hasVoice("aleksandr")) {
            return this.aleksandrProfile;
        }
        if ((!"anna".equals(str) || !hasVoice("anna")) && !hasVoice("anna")) {
            return this.aleksandrProfile;
        }
        return this.annaProfile;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public void synthesizeStream(String str, String str2, float f, float f2, final OfflineTtsBackend.CancelCheck cancelCheck, final OfflineTtsBackend.StreamSink streamSink) throws Exception {
        synchronized (this.engineLock) {
            if (this.engine == null) {
                prepareVoice(str2, true, null);
            }
            if (cancelCheck == null || !cancelCheck.isCancelled()) {
                SynthesisParameters synthesisParameters = new SynthesisParameters();
                synthesisParameters.setVoiceProfile(resolveProfile(str2));
                synthesisParameters.setSSMLMode(false);
                synthesisParameters.setRate(clamp(f, 0.5d, 2.5d));
                synthesisParameters.setPitch(clamp(f2, 0.5d, 1.8d));
                synthesisParameters.setVolume(1.0d);
                final int[] iArr = {24000};
                this.engine.speak(RussianStressProcessor.process(this.context, str, true), synthesisParameters, new TTSClient() { // from class: app.lista.reader.RhVoiceBackend.2
                    @Override // com.github.olga_yakovleva.rhvoice.TTSClient
                    public boolean setSampleRate(int i) {
                        if (i >= 8000 && i <= 48000) {
                            iArr[0] = i;
                        }
                        OfflineTtsBackend.CancelCheck cancelCheck2 = cancelCheck;
                        return cancelCheck2 == null || !cancelCheck2.isCancelled();
                    }

                    @Override // com.github.olga_yakovleva.rhvoice.TTSClient
                    public boolean playSpeech(short[] sArr) {
                        OfflineTtsBackend.CancelCheck cancelCheck2 = cancelCheck;
                        if (cancelCheck2 != null && cancelCheck2.isCancelled()) {
                            return false;
                        }
                        if (sArr == null || sArr.length == 0) {
                            return true;
                        }
                        return streamSink.onPcm(sArr, sArr.length, iArr[0]);
                    }

                    @Override // com.github.olga_yakovleva.rhvoice.TTSClient
                    public boolean rangeStart(int i, int i2) {
                        OfflineTtsBackend.CancelCheck cancelCheck2 = cancelCheck;
                        return cancelCheck2 == null || !cancelCheck2.isCancelled();
                    }
                });
            }
        }
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public OfflineTtsBackend.PcmChunk synthesizeBuffer(String str, String str2, float f, final OfflineTtsBackend.CancelCheck cancelCheck) throws Exception {
        final ArrayList<short[]> arrayList = new ArrayList();
        final int[] iArr = {0};
        final int[] iArr2 = {24000};
        synthesizeStream(str, str2, f, 1.0f, cancelCheck, new OfflineTtsBackend.StreamSink() { // from class: app.lista.reader.RhVoiceBackend.3
            @Override // app.lista.reader.OfflineTtsBackend.StreamSink
            public boolean onPcm(short[] sArr, int i, int i2) {
                iArr2[0] = i2;
                short[] sArr2 = new short[i];
                System.arraycopy(sArr, 0, sArr2, 0, i);
                arrayList.add(sArr2);
                int[] iArr3 = iArr;
                iArr3[0] = iArr3[0] + i;
                OfflineTtsBackend.CancelCheck cancelCheck2 = cancelCheck;
                return cancelCheck2 == null || !cancelCheck2.isCancelled();
            }
        });
        short[] sArr = new short[iArr[0]];
        int i = 0;
        for (short[] sArr2 : arrayList) {
            System.arraycopy(sArr2, 0, sArr, i, sArr2.length);
            i += sArr2.length;
        }
        return new OfflineTtsBackend.PcmChunk(sArr, iArr2[0]);
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public void releaseModels() {
        synchronized (this.engineLock) {
            TTSEngine tTSEngine = this.engine;
            if (tTSEngine != null) {
                try {
                    tTSEngine.shutdown();
                } catch (Throwable unused) {
                }
                this.engine = null;
            }
        }
    }

    private static double clamp(double d, double d2, double d3) {
        return Math.max(d2, Math.min(d3, d));
    }
}
