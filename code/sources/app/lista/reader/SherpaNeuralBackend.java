package app.lista.reader;

import android.content.Context;
import app.lista.reader.OfflineTtsBackend;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/* loaded from: classes.dex */
public final class SherpaNeuralBackend implements OfflineTtsBackend {
    private static final String ESPEAK_MARKER = ".ready-ru-en-v2";
    private static final String MODEL_KITTEN_RU = "kitten_ru_nano";
    private static final String MODEL_PIPER_DMITRI = "piper_dmitri";
    private final boolean available;
    private final Context context;
    private final List<OfflineTtsBackend.VoiceOption> voices;
    private final Map<String, VoiceSpec> specs = new HashMap();
    private final Object modelLock = new Object();
    private final Map<String, OfflineTts> loadedModels = new HashMap();
    private boolean legacyCleaned = false;

    @Override // app.lista.reader.OfflineTtsBackend
    public String getEngineId() {
        return "neural";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getEngineTitle() {
        return "Нейросеть офлайн · 24 кГц AI";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getLicenseNote() {
        return "Нейросетевой диктор: sherpa-onnx 1.13.8 + KittenTTS 2 Nano RU (Apache-2.0: Ольга, Татьяна, Сергей, Алексей) + Piper VITS fp16 (CC0: Дмитрий) + espeak-ng";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public int getMaxChunkLength() {
        return 240;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public boolean prefersLookahead() {
        return true;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public boolean supportsPitchControl() {
        return false;
    }

    private static final class VoiceSpec {
        final float gain;
        final String gender;
        final String id;
        final boolean isKitten;
        final String label;
        final String modelKey;
        final int sid;
        final String subtitle;

        VoiceSpec(String str, String str2, String str3, String str4, String str5, int i, float f, boolean z) {
            this.id = str;
            this.label = str2;
            this.gender = str3;
            this.subtitle = str4;
            this.modelKey = str5;
            this.sid = i;
            this.gain = f;
            this.isKitten = z;
        }
    }

    public SherpaNeuralBackend(Context context) {
        boolean z = false;
        Context applicationContext = context.getApplicationContext();
        this.context = applicationContext;
        boolean assetExists = OfflineTtsBackend.AssetHelper.assetExists(applicationContext, "neural/espeak-ru-en.zip");
        boolean z2 = assetExists && OfflineTtsBackend.AssetHelper.assetExists(applicationContext, "neural/kitten-ru-nano.onnx") && OfflineTtsBackend.AssetHelper.assetExists(applicationContext, "neural/kitten-ru-nano.voices.bin") && OfflineTtsBackend.AssetHelper.assetExists(applicationContext, "neural/kitten-ru-nano.tokens.txt");
        if (assetExists && OfflineTtsBackend.AssetHelper.assetExists(applicationContext, "neural/dmitri.onnx") && OfflineTtsBackend.AssetHelper.assetExists(applicationContext, "neural/dmitri.tokens.txt")) {
            z = true;
        }
        ArrayList arrayList = new ArrayList();
        if (z2) {
            addSpec(arrayList, new VoiceSpec("olga", "Ольга", DialogueSegmenter.ROLE_FEMALE, "Женский · живой, выразительный (StyleTTS 2, 24 кГц)", MODEL_KITTEN_RU, 0, 1.0f, true));
            addSpec(arrayList, new VoiceSpec("tatiana", "Татьяна", DialogueSegmenter.ROLE_FEMALE, "Женский · мягкий, тёплый диктор (StyleTTS 2, 24 кГц)", MODEL_KITTEN_RU, 1, 1.85f, true));
            addSpec(arrayList, new VoiceSpec("sergei", "Сергей", DialogueSegmenter.ROLE_MALE, "Мужской · глубокий баритон (StyleTTS 2, 24 кГц)", MODEL_KITTEN_RU, 2, 0.52f, true));
            addSpec(arrayList, new VoiceSpec("alexei", "Алексей", DialogueSegmenter.ROLE_MALE, "Мужской · спокойный, естественный (StyleTTS 2, 24 кГц)", MODEL_KITTEN_RU, 3, 1.75f, true));
        }
        if (z) {
            addSpec(arrayList, new VoiceSpec("dmitri", "Дмитрий", DialogueSegmenter.ROLE_MALE, "Мужской · быстрый диктор (Piper AI, 22 кГц)", MODEL_PIPER_DMITRI, 0, 1.55f, false));
        }
        this.voices = Collections.unmodifiableList(arrayList);
        this.available = !arrayList.isEmpty();
    }

    private void addSpec(List<OfflineTtsBackend.VoiceOption> list, VoiceSpec voiceSpec) {
        this.specs.put(voiceSpec.id, voiceSpec);
        list.add(new OfflineTtsBackend.VoiceOption(voiceSpec.id, voiceSpec.label, voiceSpec.gender, voiceSpec.subtitle));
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
            if (this.specs.containsKey("sergei")) {
                return "sergei";
            }
            for (OfflineTtsBackend.VoiceOption voiceOption : this.voices) {
                if (DialogueSegmenter.ROLE_MALE.equals(voiceOption.gender)) {
                    return voiceOption.id;
                }
            }
        }
        if (this.specs.containsKey("olga")) {
            return "olga";
        }
        for (OfflineTtsBackend.VoiceOption voiceOption2 : this.voices) {
            if (DialogueSegmenter.ROLE_FEMALE.equals(voiceOption2.gender)) {
                return voiceOption2.id;
            }
        }
        return this.voices.isEmpty() ? "" : this.voices.get(0).id;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getVoiceIdForRole(String str, String str2) {
        VoiceSpec resolveSpec = resolveSpec(str2);
        if (resolveSpec != null && resolveSpec.gender.equals(str)) {
            return resolveSpec.id;
        }
        if (resolveSpec != null) {
            if ("tatiana".equals(resolveSpec.id) && DialogueSegmenter.ROLE_MALE.equals(str) && this.specs.containsKey("alexei")) {
                return "alexei";
            }
            if ("alexei".equals(resolveSpec.id) && DialogueSegmenter.ROLE_FEMALE.equals(str) && this.specs.containsKey("tatiana")) {
                return "tatiana";
            }
            if ("olga".equals(resolveSpec.id) && DialogueSegmenter.ROLE_MALE.equals(str) && this.specs.containsKey("sergei")) {
                return "sergei";
            }
            if ("sergei".equals(resolveSpec.id) && DialogueSegmenter.ROLE_FEMALE.equals(str) && this.specs.containsKey("olga")) {
                return "olga";
            }
            if ("dmitri".equals(resolveSpec.id) && DialogueSegmenter.ROLE_FEMALE.equals(str) && this.specs.containsKey("olga")) {
                return "olga";
            }
        }
        return getVoiceIdForGender(str);
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getVoiceLabel(String str) {
        VoiceSpec resolveSpec = resolveSpec(str);
        return resolveSpec != null ? resolveSpec.label : "Нейросеть";
    }

    private VoiceSpec resolveSpec(String str) {
        if (str != null) {
            if ("irina".equals(str) && this.specs.containsKey("olga")) {
                return this.specs.get("olga");
            }
            VoiceSpec voiceSpec = this.specs.get(str);
            if (voiceSpec != null) {
                return voiceSpec;
            }
        }
        if (this.voices.isEmpty()) {
            return null;
        }
        return this.specs.get(this.voices.get(0).id);
    }

    private void cleanupLegacyFilesLocked(File file) {
        if (this.legacyCleaned) {
            return;
        }
        this.legacyCleaned = true;
        String[] strArr = {"irina-fp16.onnx", "irina-fp16-v2.onnx", "irina.tokens.txt", "dmitri-fp16.onnx"};
        for (int i = 0; i < 4; i++) {
            File file2 = new File(file, strArr[i]);
            if (file2.isFile()) {
                file2.delete();
            }
        }
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public void prepareVoice(String str, boolean z, OfflineTtsBackend.StatusCallback statusCallback) throws Exception {
        VoiceSpec resolveSpec = resolveSpec(str);
        if (resolveSpec == null) {
            throw new IllegalStateException("Нет доступных нейросетевых голосов");
        }
        synchronized (this.modelLock) {
            if (!z) {
                Iterator<Map.Entry<String, OfflineTts>> it = this.loadedModels.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<String, OfflineTts> next = it.next();
                    if (!next.getKey().equals(resolveSpec.modelKey)) {
                        try {
                            next.getValue().release();
                        } catch (Throwable unused) {
                        }
                        it.remove();
                    }
                }
            }
            if (this.loadedModels.containsKey(resolveSpec.modelKey)) {
                return;
            }
            File file = new File(this.context.getFilesDir(), "neural");
            cleanupLegacyFilesLocked(file);
            RussianStressProcessor.ensureLoaded(this.context);
            File file2 = new File(file, "espeak-ng-data");
            if (!new File(file2, ESPEAK_MARKER).isFile()) {
                if (statusCallback != null) {
                    statusCallback.onStatus("Распаковка словаря фонем (1 раз)…");
                }
                OfflineTtsBackend.AssetHelper.extractAssetZipIfNeeded(this.context, "neural/espeak-ru-en.zip", file2, ESPEAK_MARKER);
            }
            OfflineTtsConfig offlineTtsConfig = new OfflineTtsConfig();
            int availableProcessors = Runtime.getRuntime().availableProcessors();
            offlineTtsConfig.model.numThreads = availableProcessors >= 8 ? 4 : Math.max(2, availableProcessors / 2);
            offlineTtsConfig.model.debug = false;
            offlineTtsConfig.model.provider = "cpu";
            offlineTtsConfig.maxNumSentences = 1;
            offlineTtsConfig.silenceScale = 0.22f;
            if (resolveSpec.isKitten) {
                File file3 = new File(file, "kitten-ru-nano-v1.onnx");
                File file4 = new File(file, "kitten-ru-nano-v1.voices.bin");
                File file5 = new File(file, "kitten-ru-nano-v1.tokens.txt");
                if (!file3.isFile() || file3.length() == 0 || !file4.isFile() || file4.length() == 0) {
                    if (statusCallback != null) {
                        statusCallback.onStatus("Подготовка нейросети 24 кГц (1 раз)…");
                    }
                    OfflineTtsBackend.AssetHelper.copyAssetFileIfNeeded(this.context, "neural/kitten-ru-nano.onnx", file3);
                    OfflineTtsBackend.AssetHelper.copyAssetFileIfNeeded(this.context, "neural/kitten-ru-nano.voices.bin", file4);
                }
                OfflineTtsBackend.AssetHelper.copyAssetFileIfNeeded(this.context, "neural/kitten-ru-nano.tokens.txt", file5);
                if (statusCallback != null) {
                    statusCallback.onStatus("Загружаю голос «" + resolveSpec.label + "»…");
                }
                offlineTtsConfig.model.kitten.model = file3.getAbsolutePath();
                offlineTtsConfig.model.kitten.voices = file4.getAbsolutePath();
                offlineTtsConfig.model.kitten.tokens = file5.getAbsolutePath();
                offlineTtsConfig.model.kitten.dataDir = file2.getAbsolutePath();
                offlineTtsConfig.model.kitten.lengthScale = 1.0f;
            } else {
                File file6 = new File(file, "dmitri-fp16-v2.onnx");
                File file7 = new File(file, "dmitri.tokens.txt");
                if (!file6.isFile() || file6.length() == 0) {
                    if (statusCallback != null) {
                        statusCallback.onStatus("Подготовка голоса «" + resolveSpec.label + "» (1 раз)…");
                    }
                    OfflineTtsBackend.AssetHelper.copyAssetFileIfNeeded(this.context, "neural/dmitri.onnx", file6);
                }
                OfflineTtsBackend.AssetHelper.copyAssetFileIfNeeded(this.context, "neural/dmitri.tokens.txt", file7);
                if (statusCallback != null) {
                    statusCallback.onStatus("Загружаю голос «" + resolveSpec.label + "»…");
                }
                offlineTtsConfig.model.vits.model = file6.getAbsolutePath();
                offlineTtsConfig.model.vits.tokens = file7.getAbsolutePath();
                offlineTtsConfig.model.vits.dataDir = file2.getAbsolutePath();
                offlineTtsConfig.model.vits.lexicon = "";
                offlineTtsConfig.model.vits.dictDir = "";
                offlineTtsConfig.model.vits.noiseScale = 0.667f;
                offlineTtsConfig.model.vits.noiseScaleW = 0.8f;
                offlineTtsConfig.model.vits.lengthScale = 1.0f;
            }
            this.loadedModels.put(resolveSpec.modelKey, new OfflineTts(offlineTtsConfig));
        }
    }

    private String preprocessText(String str, boolean z) {
        if (str == null || str.isEmpty()) {
            return "";
        }
        String process = RussianStressProcessor.process(this.context, str, true);
        return !z ? process : process.replace((char) 171, (char) 8220).replace((char) 187, (char) 8221);
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public void synthesizeStream(String str, String str2, float f, float f2, final OfflineTtsBackend.CancelCheck cancelCheck, final OfflineTtsBackend.StreamSink streamSink) throws Exception {
        final VoiceSpec resolveSpec = resolveSpec(str2);
        if (resolveSpec == null) {
            return;
        }
        synchronized (this.modelLock) {
            OfflineTts offlineTts = this.loadedModels.get(resolveSpec.modelKey);
            if (offlineTts == null) {
                prepareVoice(resolveSpec.id, true, null);
                offlineTts = this.loadedModels.get(resolveSpec.modelKey);
            }
            if (offlineTts != null && (cancelCheck == null || !cancelCheck.isCancelled())) {
                final int sampleRate = offlineTts.getSampleRate();
                offlineTts.generateWithCallback(preprocessText(str, resolveSpec.isKitten), resolveSpec.sid, clamp(f, 0.55f, 2.2f), new OfflineTts.AudioCallback() { // from class: app.lista.reader.SherpaNeuralBackend.1
                    @Override // com.k2fsa.sherpa.onnx.OfflineTts.AudioCallback
                    public Integer invoke(float[] fArr) {
                        OfflineTtsBackend.CancelCheck cancelCheck2 = cancelCheck;
                        if (cancelCheck2 != null && cancelCheck2.isCancelled()) {
                            return 0;
                        }
                        if (fArr != null && fArr.length != 0) {
                            short[] floatsToPcm16 = SherpaNeuralBackend.floatsToPcm16(fArr, resolveSpec.gain);
                            return Integer.valueOf(streamSink.onPcm(floatsToPcm16, floatsToPcm16.length, sampleRate) ? 1 : 0);
                        }
                        return 1;
                    }
                });
            }
        }
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public OfflineTtsBackend.PcmChunk synthesizeBuffer(String str, String str2, float f, final OfflineTtsBackend.CancelCheck cancelCheck) throws Exception {
        final VoiceSpec resolveSpec = resolveSpec(str2);
        int i = 24000;
        if (resolveSpec == null) {
            return new OfflineTtsBackend.PcmChunk(new short[0], 24000);
        }
        synchronized (this.modelLock) {
            OfflineTts offlineTts = this.loadedModels.get(resolveSpec.modelKey);
            if (offlineTts == null) {
                prepareVoice(resolveSpec.id, true, null);
                offlineTts = this.loadedModels.get(resolveSpec.modelKey);
            }
            OfflineTts offlineTts2 = offlineTts;
            if (offlineTts2 != null && (cancelCheck == null || !cancelCheck.isCancelled())) {
                int sampleRate = offlineTts2.getSampleRate();
                float clamp = clamp(f, 0.55f, 2.2f);
                final ArrayList<short[]> arrayList = new ArrayList();
                final int[] iArr = {0};
                GeneratedAudio generateWithCallback = offlineTts2.generateWithCallback(preprocessText(str, resolveSpec.isKitten), resolveSpec.sid, clamp, new OfflineTts.AudioCallback() { // from class: app.lista.reader.SherpaNeuralBackend.2
                    @Override // com.k2fsa.sherpa.onnx.OfflineTts.AudioCallback
                    public Integer invoke(float[] fArr) {
                        OfflineTtsBackend.CancelCheck cancelCheck2 = cancelCheck;
                        if (cancelCheck2 != null && cancelCheck2.isCancelled()) {
                            return 0;
                        }
                        if (fArr != null && fArr.length > 0) {
                            short[] floatsToPcm16 = SherpaNeuralBackend.floatsToPcm16(fArr, resolveSpec.gain);
                            arrayList.add(floatsToPcm16);
                            int[] iArr2 = iArr;
                            iArr2[0] = iArr2[0] + floatsToPcm16.length;
                        }
                        return 1;
                    }
                });
                if (cancelCheck != null && cancelCheck.isCancelled()) {
                    return new OfflineTtsBackend.PcmChunk(new short[0], sampleRate);
                }
                int i2 = iArr[0];
                if (i2 > 0) {
                    short[] sArr = new short[i2];
                    int i3 = 0;
                    for (short[] sArr2 : arrayList) {
                        System.arraycopy(sArr2, 0, sArr, i3, sArr2.length);
                        i3 += sArr2.length;
                    }
                    return new OfflineTtsBackend.PcmChunk(sArr, sampleRate);
                }
                if (generateWithCallback != null && generateWithCallback.samples != null && generateWithCallback.samples.length > 0) {
                    short[] floatsToPcm16 = floatsToPcm16(generateWithCallback.samples, resolveSpec.gain);
                    if (generateWithCallback.sampleRate > 0) {
                        sampleRate = generateWithCallback.sampleRate;
                    }
                    return new OfflineTtsBackend.PcmChunk(floatsToPcm16, sampleRate);
                }
                return new OfflineTtsBackend.PcmChunk(new short[0], sampleRate);
            }
            short[] sArr3 = new short[0];
            if (!resolveSpec.isKitten) {
                i = 22050;
            }
            return new OfflineTtsBackend.PcmChunk(sArr3, i);
        }
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public void releaseModels() {
        synchronized (this.modelLock) {
            Iterator<OfflineTts> it = this.loadedModels.values().iterator();
            while (it.hasNext()) {
                try {
                    it.next().release();
                } catch (Throwable unused) {
                }
            }
            this.loadedModels.clear();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static short[] floatsToPcm16(float[] fArr, float f) {
        short[] sArr = new short[fArr.length];
        for (int i = 0; i < fArr.length; i++) {
            float f2 = fArr[i];
            if (!Float.isFinite(f2)) {
                sArr[i] = 0;
            } else {
                float f3 = f2 * f;
                if (Math.abs(f3) > 0.85f) {
                    float tanh = (((float) Math.tanh((Math.abs(f3) - 0.85f) / 0.15f)) * 0.13f) + 0.85f;
                    f3 = f3 < 0.0f ? -tanh : tanh;
                }
                if (f3 > 0.985f) {
                    f3 = 0.985f;
                } else if (f3 < -0.985f) {
                    f3 = -0.985f;
                }
                sArr[i] = (short) Math.round(f3 * 32000.0f);
            }
        }
        return sArr;
    }

    private static float clamp(float f, float f2, float f3) {
        return Math.max(f2, Math.min(f3, f));
    }
}
