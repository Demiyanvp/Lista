package app.lista.reader;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import android.content.Context;
import app.lista.reader.OfflineTtsBackend;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.lang.reflect.Array;
import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
public final class SileroNeuralBackend implements OfflineTtsBackend {
    private static final Pattern ALT_ILI_RE;
    private static final String ASSET_DATA_ZIP = "silero/data.zip";
    private static final String ASSET_MODELS_ZIP = "silero/v5_6_ru.zip";
    private static final String DATA_MARKER = ".ready-silero-v5_6-data-v1";
    private static final Set<String> LEADING_FILLERS;
    private static final String MODELS_MARKER = ".ready-silero-v5_6-models-v3";
    public static final int SAMPLE_RATE = 48000;
    private static final Pattern SENT_SPLIT_RE;
    private static final int SOS_ID = 2;
    private static final String SYMBOLS = "_~|!+,-.:;?абвгдежзийклмнопрстуфхцчшщъыьэюяё–… ";
    private static final Pattern TAG_Q_RE;
    private static final int TYPE_ALTERNATIVE_QUESTION = 3;
    private static final int TYPE_EXCLAMATION = 5;
    private static final int TYPE_GENERAL_QUESTION = 2;
    private static final int TYPE_STATEMENT = 0;
    private static final int TYPE_TAG_QUESTION = 4;
    private static final int TYPE_WH_QUESTION = 1;
    private static final Set<String> WH_FORMS;
    private static final Pattern WORD_RE;
    private OrtSession acousticSession;
    private final boolean available;
    private final Context context;
    private final File customDataDir;
    private final File customModelsDir;
    private OrtSession durSession;
    private final Object engineLock;
    private OrtEnvironment env;
    private boolean legacyCleaned;
    private OrtSession pitchSession;
    private final Map<String, VoiceSpec> specs;
    private SileroStressEngine stressEngine;
    private OrtSession vocoderSession;
    private final List<OfflineTtsBackend.VoiceOption> voices;
    private static final Locale RU = new Locale("ru", "RU");
    private static final Map<Character, Integer> CHAR_TO_ID = new HashMap(64);

    private static float clamp(float f, float f2, float f3) {
        return f < f2 ? f2 : f > f3 ? f3 : f;
    }

    private static int halfToFloatBits(int i) {
        int i2;
        int i3 = (32768 & i) << 16;
        int i4 = (i >>> 10) & 31;
        int i5 = i & 1023;
        if (i4 == 0) {
            if (i5 == 0) {
                return i3;
            }
            i4 = TYPE_WH_QUESTION;
            while ((i5 & 1024) == 0) {
                i5 <<= TYPE_WH_QUESTION;
                i4--;
            }
            i5 &= 1023;
        } else if (i4 == 31) {
            i2 = 2139095040;
            return (i5 << 13) | i3 | i2;
        }
        i2 = (i4 + 112) << 23;
        return (i5 << 13) | i3 | i2;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getEngineId() {
        return "silero";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getEngineTitle() {
        return "Silero v5.6 · нейросеть 48 кГц (офлайн)";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getLicenseNote() {
        return "Встроенный диктор: Silero TTS v5.6 RU (5 голосов, 48 кГц + BERT-ударения) · CC BY-NC-SA 4.0 (некоммерческое использование)";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public int getMaxChunkLength() {
        return 420;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public boolean prefersLookahead() {
        return true;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public boolean supportsPitchControl() {
        return false;
    }

    static {
        for (int i = TYPE_STATEMENT; i < 47; i += TYPE_WH_QUESTION) {
            CHAR_TO_ID.put(Character.valueOf(SYMBOLS.charAt(i)), Integer.valueOf(i));
        }
        WH_FORMS = setOf("кто", "кого", "кому", "кем", "ком", "что", "чего", "чему", "чем", "чём", "чё", "чо", "где", "куда", "откуда", "когда", "почему", "зачем", "как", "почём", "отчего", "насколько", "сколько", "скольких", "скольким", "сколькими", "какой", "какая", "какое", "какие", "какого", "каких", "какому", "каким", "какими", "каком", "какую", "чей", "чья", "чьё", "чье", "чьи", "чьего", "чьей", "чьих", "чьему", "чьим", "чьими", "чьём", "чьем", "чью", "который", "которая", "которое", "которые", "которого", "которой", "которых", "которому", "которым", "которыми", "котором", "которую", "каков", "какова", "каково", "каковы");
        LEADING_FILLERS = setOf("а", "ну", "и", "так", "вот", "слышь", "слушай", "скажите", "скажи", "пожалуйста", "вобще", "вообще", "типа", "короче");
        TAG_Q_RE = Pattern.compile("(?:[,\\s]+(?:правда|верно|да|не\\s+так\\s+ли|не\\s+правда\\s+ли|разве\\s+не\\s+так|ведь\\s+так|ведь|а)\\s*\\?$)", 66);
        ALT_ILI_RE = Pattern.compile("(?<![а-яё])или(?![а-яё])", 66);
        WORD_RE = Pattern.compile("[а-яёa-z]+", 66);
        SENT_SPLIT_RE = Pattern.compile("(?<=[.!?\\u2026])\\s+");
    }

    private static final class VoiceSpec {
        final float gain;
        final String gender;
        final String id;
        final String label;
        final int sid;
        final String subtitle;

        VoiceSpec(String str, String str2, String str3, String str4, int i, float f) {
            this.id = str;
            this.label = str2;
            this.gender = str3;
            this.subtitle = str4;
            this.sid = i;
            this.gain = f;
        }
    }

    public SileroNeuralBackend(Context context) {
        this.specs = new LinkedHashMap();
        this.engineLock = new Object();
        boolean z = false;
        this.legacyCleaned = false;
        Context applicationContext = context.getApplicationContext();
        this.context = applicationContext;
        this.customModelsDir = null;
        this.customDataDir = null;
        initSpecs();
        if (OfflineTtsBackend.AssetHelper.assetExists(applicationContext, ASSET_MODELS_ZIP) && OfflineTtsBackend.AssetHelper.assetExists(applicationContext, ASSET_DATA_ZIP)) {
            z = true;
        }
        this.available = z;
        this.voices = z ? buildVoiceList() : Collections.emptyList();
    }

    public SileroNeuralBackend(File file, File file2) {
        this.specs = new LinkedHashMap();
        this.engineLock = new Object();
        boolean z = false;
        this.legacyCleaned = false;
        this.context = null;
        this.customModelsDir = file;
        this.customDataDir = file2;
        initSpecs();
        if (file != null && file.isDirectory() && file2 != null && file2.isDirectory()) {
            z = true;
        }
        this.available = z;
        this.voices = z ? buildVoiceList() : Collections.emptyList();
    }

    private void initSpecs() {
        register(new VoiceSpec("xenia", "Ксения", DialogueSegmenter.ROLE_FEMALE, "Silero v5.6 · мягкий, живой · 48 кГц", TYPE_TAG_QUESTION, 1.12f));
        register(new VoiceSpec("eugene", "Евгений", DialogueSegmenter.ROLE_MALE, "Silero v5.6 · выразительный · 48 кГц", TYPE_ALTERNATIVE_QUESTION, 1.42f));
        register(new VoiceSpec("baya", "Бая", DialogueSegmenter.ROLE_FEMALE, "Silero v5.6 · тёплый, плавный · 48 кГц", TYPE_WH_QUESTION, 1.06f));
        register(new VoiceSpec("kseniya", "Ксения (диктор)", DialogueSegmenter.ROLE_FEMALE, "Silero v5.6 · чёткий студийный · 48 кГц", 2, 1.0f));
        register(new VoiceSpec("aidar", "Айдар", DialogueSegmenter.ROLE_MALE, "Silero v5.6 · классический · 48 кГц", TYPE_STATEMENT, 0.96f));
    }

    private void register(VoiceSpec voiceSpec) {
        this.specs.put(voiceSpec.id, voiceSpec);
    }

    private List<OfflineTtsBackend.VoiceOption> buildVoiceList() {
        ArrayList arrayList = new ArrayList(this.specs.size());
        for (VoiceSpec voiceSpec : this.specs.values()) {
            arrayList.add(new OfflineTtsBackend.VoiceOption(voiceSpec.id, voiceSpec.label, voiceSpec.gender, voiceSpec.subtitle));
        }
        return Collections.unmodifiableList(arrayList);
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
        return DialogueSegmenter.ROLE_MALE.equals(str) ? "eugene" : "xenia";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getVoiceIdForRole(String str, String str2) {
        VoiceSpec resolveSpec = resolveSpec(str2);
        String str3 = resolveSpec != null ? resolveSpec.id : "xenia";
        return DialogueSegmenter.ROLE_MALE.equals(str) ? "baya".equals(str3) ? "aidar" : (!"eugene".equals(str3) && "aidar".equals(str3)) ? "aidar" : "eugene" : "aidar".equals(str3) ? "baya" : ("xenia".equals(str3) || "baya".equals(str3) || "kseniya".equals(str3)) ? str3 : "xenia";
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public String getVoiceLabel(String str) {
        VoiceSpec resolveSpec = resolveSpec(str);
        return resolveSpec != null ? resolveSpec.label : "Ксения";
    }

    private VoiceSpec resolveSpec(String str) {
        if (str != null) {
            VoiceSpec voiceSpec = this.specs.get(str);
            if (voiceSpec != null) {
                return voiceSpec;
            }
            if ("sergei".equals(str) || "dmitri".equals(str)) {
                return this.specs.get("eugene");
            }
            if ("alexei".equals(str)) {
                return this.specs.get("aidar");
            }
            if ("tatiana".equals(str)) {
                return this.specs.get("baya");
            }
            if ("olga".equals(str) || "irina".equals(str)) {
                return this.specs.get("xenia");
            }
        }
        return this.specs.get("xenia");
    }

    private void cleanupLegacyNeuralDirLocked() {
        if (this.legacyCleaned || this.context == null) {
            return;
        }
        this.legacyCleaned = true;
        try {
            File file = new File(this.context.getFilesDir(), "neural");
            if (file.exists()) {
                deleteRecursive(file);
            }
        } catch (Throwable unused) {
        }
    }

    private static void deleteRecursive(File file) {
        File[] listFiles;
        if (file.isDirectory() && (listFiles = file.listFiles()) != null) {
            int length = listFiles.length;
            for (int i = TYPE_STATEMENT; i < length; i += TYPE_WH_QUESTION) {
                deleteRecursive(listFiles[i]);
            }
        }
        file.delete();
    }

    /* JADX WARN: Code restructure failed: missing block: B:57:0x0094, code lost:
    
        r11.onStatus("Распаковка нейросети Silero v5.6 (~308 МБ, 1 раз)…");
     */
    @Override // app.lista.reader.OfflineTtsBackend
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public void prepareVoice(String str, boolean z, OfflineTtsBackend.StatusCallback statusCallback) throws Exception {
        File file;
        File file2;
        synchronized (this.engineLock) {
            TtsDiag.log("info", "tts_prep_enter", "loaded=" + (this.vocoderSession != null) + " voice=" + str);
            if (this.vocoderSession == null || this.acousticSession == null || this.stressEngine == null) {
                if (this.context != null) {
                    cleanupLegacyNeuralDirLocked();
                    File file3 = new File(this.context.getFilesDir(), "silero_v5_6");
                    file = new File(file3, "models");
                    file2 = new File(file3, "data");
                    boolean z2 = !new File(file, MODELS_MARKER).isFile();
                    boolean isFile = !new File(file2, DATA_MARKER).isFile();
                    TtsDiag.log("info", "tts_markers", "modelsMissing=" + z2 + " dataMissing=" + isFile);
                    if (z2 || isFile) {
                        long j = z2 ? 408944640L : 10485760L;
                        long usableSpace = this.context.getFilesDir().getUsableSpace();
                        if (usableSpace > 0 && usableSpace < j) {
                            throw new IOException("Недостаточно свободной памяти для распаковки нейросети Silero v5.6 (нужно ~390 МБ на время распаковки, свободно " + (usableSpace / 1048576) + " МБ).");
                        }
                    }
                    long extractMark = System.currentTimeMillis();
                    OfflineTtsBackend.AssetHelper.extractAssetZipIfNeeded(this.context, ASSET_DATA_ZIP, file2, DATA_MARKER);
                    TtsDiag.log("info", "tts_extract", "asset=" + ASSET_DATA_ZIP + " dt=" + (System.currentTimeMillis() - extractMark) + "ms");
                    if (z2) {
                        extractMark = System.currentTimeMillis();
                        OfflineTtsBackend.AssetHelper.extractAssetZipIfNeeded(this.context, ASSET_MODELS_ZIP, file, ".extracted-tmp-v3");
                        TtsDiag.log("info", "tts_extract", "asset=" + ASSET_MODELS_ZIP + " dt=" + (System.currentTimeMillis() - extractMark) + "ms");
                        if (statusCallback != null) {
                            statusCallback.onStatus("Восстановление весов Silero v5.6 (1 раз)…");
                        }
                        reconstructModelsIfNeeded(file);
                        new File(file, ".extracted-tmp-v3").delete();
                        FileOutputStream fileOutputStream = new FileOutputStream(new File(file, MODELS_MARKER));
                        try {
                            fileOutputStream.write(49);
                            IoUtils.closeQuietly(fileOutputStream);
                        } catch (Throwable th) {
                            IoUtils.closeQuietly(fileOutputStream);
                            throw th;
                        }
                    }
                } else {
                    file = this.customModelsDir;
                    file2 = this.customDataDir;
                    reconstructModelsIfNeeded(file);
                }
                if (statusCallback != null) {
                    statusCallback.onStatus("Загружаю нейросеть и словарь ударений…");
                }
                TtsDiag.log("info", "tts_load", "creating_sessions");
                this.env = OrtEnvironment.getEnvironment();
                SileroStressEngine sileroStressEngine = new SileroStressEngine(this.env);
                this.stressEngine = sileroStressEngine;
                sileroStressEngine.load(file, file2, 2);
                OrtSession.SessionOptions createLowMemOptions = SileroStressEngine.createLowMemOptions(2);
                try {
                    this.durSession = this.env.createSession(new File(file, "dur_predictor_v5_6_ru.onnx").getAbsolutePath(), createLowMemOptions);
                    this.pitchSession = this.env.createSession(new File(file, "pitch_predictor_v5_6_ru.onnx").getAbsolutePath(), createLowMemOptions);
                    this.acousticSession = this.env.createSession(new File(file, "acoustic_v5_6_ru.onnx").getAbsolutePath(), createLowMemOptions);
                    this.vocoderSession = this.env.createSession(new File(file, "vocoder_v5_6_ru.onnx").getAbsolutePath(), createLowMemOptions);
                } finally {
                    createLowMemOptions.close();
                }
                TtsDiag.log("info", "tts_sessions_ok", "dur=" + (this.durSession != null) + " pitch=" + (this.pitchSession != null) + " acoustic=" + (this.acousticSession != null) + " vocoder=" + (this.vocoderSession != null));
            }
        }
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public void synthesizeStream(String str, String str2, float f, float f2, OfflineTtsBackend.CancelCheck cancelCheck, OfflineTtsBackend.StreamSink streamSink) throws Exception {
        VoiceSpec resolveSpec = resolveSpec(str2);
        if (resolveSpec == null || str == null || str.trim().isEmpty()) {
            return;
        }
        float clamp = clamp(f, 0.55f, 2.0f);
        List<String> splitIntoUtterances = splitIntoUtterances(str, 340);
        synchronized (this.engineLock) {
            if (this.vocoderSession == null) {
                prepareVoice(resolveSpec.id, true, null);
            }
            for (int i = TYPE_STATEMENT; i < splitIntoUtterances.size(); i += TYPE_WH_QUESTION) {
                if (cancelCheck != null && cancelCheck.isCancelled()) {
                    return;
                }
                short[] synthesizeOneLocked = synthesizeOneLocked(splitIntoUtterances.get(i), resolveSpec, clamp);
                if (cancelCheck != null && cancelCheck.isCancelled()) {
                    return;
                }
                if (synthesizeOneLocked.length > 0 && !streamSink.onPcm(synthesizeOneLocked, synthesizeOneLocked.length, SAMPLE_RATE)) {
                    return;
                }
            }
        }
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public OfflineTtsBackend.PcmChunk synthesizeBuffer(String str, String str2, float f, final OfflineTtsBackend.CancelCheck cancelCheck) throws Exception {
        final ArrayList<short[]> arrayList = new ArrayList();
        final int[] iArr = {TYPE_STATEMENT};
        synthesizeStream(str, str2, f, 1.0f, cancelCheck, new OfflineTtsBackend.StreamSink() { // from class: app.lista.reader.SileroNeuralBackend.1
            @Override // app.lista.reader.OfflineTtsBackend.StreamSink
            public boolean onPcm(short[] sArr, int i, int i2) {
                OfflineTtsBackend.CancelCheck cancelCheck2 = cancelCheck;
                if (cancelCheck2 != null && cancelCheck2.isCancelled()) {
                    return false;
                }
                if (sArr == null || i <= 0) {
                    return true;
                }
                arrayList.add(sArr);
                int[] iArr2 = iArr;
                iArr2[SileroNeuralBackend.TYPE_STATEMENT] = iArr2[SileroNeuralBackend.TYPE_STATEMENT] + i;
                return true;
            }
        });
        if ((cancelCheck != null && cancelCheck.isCancelled()) || iArr[TYPE_STATEMENT] == 0) {
            return new OfflineTtsBackend.PcmChunk(new short[TYPE_STATEMENT], SAMPLE_RATE);
        }
        if (arrayList.size() == TYPE_WH_QUESTION) {
            return new OfflineTtsBackend.PcmChunk((short[]) arrayList.get(TYPE_STATEMENT), SAMPLE_RATE);
        }
        short[] sArr = new short[iArr[TYPE_STATEMENT]];
        int i = TYPE_STATEMENT;
        for (short[] sArr2 : arrayList) {
            System.arraycopy(sArr2, TYPE_STATEMENT, sArr, i, sArr2.length);
            i += sArr2.length;
        }
        return new OfflineTtsBackend.PcmChunk(sArr, SAMPLE_RATE);
    }

    public String stressText(String str) throws OrtException {
        synchronized (this.engineLock) {
            String normalize = RussianNumberNormalizer.normalize(str);
            if (!containsCyrillic(normalize)) {
                return "";
            }
            return this.stressEngine.accentuate(normalize);
        }
    }

    /* JADX DEBUG: Multi-variable search result rejected for r10v35, resolved type: ai.onnxruntime.OrtSession$Result */
    /* JADX DEBUG: Multi-variable search result rejected for r13v23, resolved type: ai.onnxruntime.OrtSession$Result */
    /* JADX DEBUG: Multi-variable search result rejected for r15v12, resolved type: ai.onnxruntime.OrtSession$Result */
    /* JADX WARN: Multi-variable type inference failed */
    private short[] synthesizeOneLocked(String str, VoiceSpec voiceSpec, float f) throws OrtException {
        OrtSession.Result result = null;
        Throwable th;
        OnnxTensor onnxTensor = null;
        OnnxTensor onnxTensor2 = null;
        OnnxTensor onnxTensor3 = null;
        OnnxTensor onnxTensor4 = null;
        OnnxTensor onnxTensor5 = null;
        OnnxTensor onnxTensor6 = null;
        OnnxTensor onnxTensor7 = null;
        OnnxTensor onnxTensor8 = null;
        OnnxTensor onnxTensor9 = null;
        AutoCloseable onnxTensor10 = null;
        AutoCloseable onnxTensor11 = null;
        AutoCloseable onnxTensor12 = null;
        AutoCloseable onnxTensor13 = null;
        long j = 0L;
        OnnxTensor createTensor = null;
        OnnxTensor createTensor2 = null;
        OnnxTensor onnxTensor14 = null;
        OnnxTensor onnxTensor15 = null;
        AutoCloseable onnxTensor16 = null;
        float[] fArr = null;
        String str2 = "type_ids";
        String str3 = "speaker_ids";
        OnnxTensor onnxTensor17 = null;
        float[] fArr2 = null;
        int i = 0;
        AutoCloseable onnxTensor18 = null;
        AutoCloseable onnxTensor19 = null;
        OnnxTensor onnxTensor20 = null;
        OnnxTensor onnxTensor21 = null;
        short[] sArr = new short[TYPE_STATEMENT];
        String str4 = "type_ids";
        String str5 = "speaker_ids";
        String normalize = RussianNumberNormalizer.normalize(str);
        if (!containsCyrillic(normalize)) {
            return new short[TYPE_STATEMENT];
        }
        String replace = this.stressEngine.accentuate(normalize).toLowerCase(RU).replace('-', ' ');
        ArrayList arrayList = new ArrayList(replace.length() + TYPE_TAG_QUESTION);
        arrayList.add(2);
        int i2 = TYPE_STATEMENT;
        int i3 = i2;
        while (i2 < replace.length()) {
            Integer num = CHAR_TO_ID.get(Character.valueOf(replace.charAt(i2)));
            if (num != null) {
                arrayList.add(num);
                if (num.intValue() >= 11 && num.intValue() <= 43) {
                    i3 += TYPE_WH_QUESTION;
                }
            }
            i2 += TYPE_WH_QUESTION;
        }
        if (i3 == 0) {
            return new short[TYPE_STATEMENT];
        }
        arrayList.add(2);
        int size = arrayList.size();
        long[] jArr = new long[size];
        boolean[][] zArr = (boolean[][]) Array.newInstance((Class<?>) boolean.class, TYPE_WH_QUESTION, size);
        for (int i4 = TYPE_STATEMENT; i4 < size; i4 += TYPE_WH_QUESTION) {
            long intValue = ((Integer) arrayList.get(i4)).intValue();
            jArr[i4] = intValue;
            zArr[TYPE_STATEMENT][i4] = intValue == 0;
        }
        long[] jArr2 = {voiceSpec.sid};
        long[] buildSentenceTypeIds = buildSentenceTypeIds(arrayList, normalize);
        long[] jArr3 = new long[size];
        float[] fArr3 = new float[size];
        Arrays.fill(fArr3, f);
        float[] fArr4 = new float[size];
        Arrays.fill(fArr4, 1.0f);
        try {
            j = size;
            onnxTensor7 = OnnxTensor.createTensor(this.env, LongBuffer.wrap(jArr), new long[]{1, j});
            try {
                createTensor = OnnxTensor.createTensor(this.env, LongBuffer.wrap(jArr2), new long[]{1});
                try {
                    createTensor2 = OnnxTensor.createTensor(this.env, zArr);
                    try {
                        onnxTensor5 = OnnxTensor.createTensor(this.env, LongBuffer.wrap(buildSentenceTypeIds), new long[]{1, j});
                    } catch (Throwable th2) {
                        onnxTensor11 = createTensor2;
                        result = null;
                        th = th2;
                        onnxTensor2 = null;
                        onnxTensor3 = null;
                        onnxTensor4 = null;
                        onnxTensor5 = null;
                        onnxTensor6 = null;
                    }
                } catch (Throwable th3) {
                    result = null;
                    th = th3;
                    onnxTensor2 = null;
                    onnxTensor3 = null;
                    onnxTensor4 = null;
                    onnxTensor5 = null;
                    onnxTensor6 = null;
                    onnxTensor8 = null;
                    onnxTensor9 = null;
                    onnxTensor13 = null;
                    onnxTensor12 = null;
                    onnxTensor11 = null;
                    onnxTensor = createTensor;
                    onnxTensor10 = null;
                }
            } catch (Throwable th4) {
                result = null;
                th = th4;
                onnxTensor = null;
                onnxTensor2 = null;
                onnxTensor3 = null;
                onnxTensor4 = null;
                onnxTensor5 = null;
                onnxTensor6 = null;
                onnxTensor8 = null;
                onnxTensor9 = onnxTensor8;
                onnxTensor10 = onnxTensor9;
                AutoCloseable onnxTensor22 = onnxTensor10;
                AutoCloseable onnxTensor23 = onnxTensor22;
                onnxTensor11 = onnxTensor23;
                onnxTensor13 = onnxTensor22;
                onnxTensor12 = onnxTensor23;
                closeQuietly(onnxTensor10);
                closeQuietly(result);
                closeQuietly(onnxTensor12);
                closeQuietly(onnxTensor13);
                closeQuietly(onnxTensor8);
                closeQuietly(onnxTensor2);
                closeQuietly(onnxTensor6);
                closeQuietly(onnxTensor4);
                closeQuietly(onnxTensor3);
                closeQuietly(onnxTensor9);
                closeQuietly(onnxTensor5);
                closeQuietly(onnxTensor11);
                closeQuietly(onnxTensor);
                closeQuietly(onnxTensor7);
                throw th;
            }
        } catch (Throwable error) {
            closeQuietly(result);
            closeQuietly(onnxTensor);
            closeQuietly(onnxTensor2);
            closeQuietly(onnxTensor3);
            closeQuietly(onnxTensor4);
            closeQuietly(onnxTensor5);
            closeQuietly(onnxTensor6);
            closeQuietly(onnxTensor7);
            closeQuietly(onnxTensor8);
            if (error instanceof OrtException) throw (OrtException) error;
            throw new RuntimeException(error);
        }
        try {
            OnnxTensor createTensor3 = OnnxTensor.createTensor(this.env, LongBuffer.wrap(jArr3), new long[]{1, j});
            try {
                HashMap hashMap = new HashMap(8);
                hashMap.put("text", onnxTensor7);
                hashMap.put("speaker_ids", createTensor);
                hashMap.put("mask", createTensor2);
                hashMap.put("type_ids", onnxTensor5);
                hashMap.put("focus_mask", createTensor3);
                OrtSession.Result run = this.durSession.run(hashMap);
                try {
                    OrtSession.Result run2 = this.pitchSession.run(hashMap);
                    try {
                        FloatBuffer floatBuffer = ((OnnxTensor) run.get(TYPE_STATEMENT)).getFloatBuffer();
                        onnxTensor11 = createTensor2;
                        try {
                            fArr = new float[size];
                            int i5 = TYPE_STATEMENT;
                            while (i5 < size) {
                                OnnxTensor onnxTensor24 = createTensor3;
                                try {
                                    String str6 = str4;
                                    String str7 = str5;
                                    float exp = (float) (Math.exp(floatBuffer.get(i5)) - 1.0d);
                                    if (!Float.isFinite(exp)) {
                                        exp = 0.0f;
                                    }
                                    fArr[i5] = exp;
                                    i5 += TYPE_WH_QUESTION;
                                    createTensor3 = onnxTensor24;
                                    str4 = str6;
                                    str5 = str7;
                                } catch (Throwable th6) {
                                    th = th6;
                                    onnxTensor = createTensor;
                                    onnxTensor9 = onnxTensor24;
                                    onnxTensor2 = null;
                                    onnxTensor3 = null;
                                    onnxTensor4 = null;
                                    onnxTensor6 = null;
                                    onnxTensor8 = null;
                                    result = null;
                                    onnxTensor18 = run;
                                    onnxTensor19 = run2;
                                    onnxTensor10 = null;
                                    onnxTensor13 = onnxTensor18;
                                    onnxTensor12 = onnxTensor19;
                                    closeQuietly(onnxTensor10);
                                    closeQuietly(result);
                                    closeQuietly(onnxTensor12);
                                    closeQuietly(onnxTensor13);
                                    closeQuietly(onnxTensor8);
                                    closeQuietly(onnxTensor2);
                                    closeQuietly(onnxTensor6);
                                    closeQuietly(onnxTensor4);
                                    closeQuietly(onnxTensor3);
                                    closeQuietly(onnxTensor9);
                                    closeQuietly(onnxTensor5);
                                    closeQuietly(onnxTensor11);
                                    closeQuietly(onnxTensor);
                                    closeQuietly(onnxTensor7);
                                    throw th;
                                }
                            }
                            str2 = str4;
                            str3 = str5;
                            onnxTensor17 = createTensor3;
                            try {
                                fArr2 = new float[size];
                                ((OnnxTensor) run2.get(TYPE_STATEMENT)).getFloatBuffer().get(fArr2);
                                run.close();
                                try {
                                    run2.close();
                                } catch (Throwable th7) {
                                    onnxTensor9 = onnxTensor17;
                                    result = null;
                                    th = th7;
                                    onnxTensor2 = null;
                                    onnxTensor3 = null;
                                    onnxTensor4 = null;
                                    onnxTensor6 = null;
                                    onnxTensor8 = null;
                                    onnxTensor13 = null;
                                    onnxTensor = createTensor;
                                    onnxTensor10 = null;
                                    onnxTensor12 = run2;
                                }
                            } catch (Throwable th8) {
                                th = th8;
                                onnxTensor9 = onnxTensor17;
                                result = null;
                                th = th;
                                onnxTensor2 = null;
                                onnxTensor3 = null;
                                onnxTensor4 = null;
                                onnxTensor6 = null;
                                onnxTensor8 = null;
                                onnxTensor = createTensor;
                                onnxTensor10 = null;
                                onnxTensor13 = run;
                                onnxTensor12 = run2;
                                closeQuietly(onnxTensor10);
                                closeQuietly(result);
                                closeQuietly(onnxTensor12);
                                closeQuietly(onnxTensor13);
                                closeQuietly(onnxTensor8);
                                closeQuietly(onnxTensor2);
                                closeQuietly(onnxTensor6);
                                closeQuietly(onnxTensor4);
                                closeQuietly(onnxTensor3);
                                closeQuietly(onnxTensor9);
                                closeQuietly(onnxTensor5);
                                closeQuietly(onnxTensor11);
                                closeQuietly(onnxTensor);
                                closeQuietly(onnxTensor7);
                                throw th;
                            }
                        } catch (Throwable th9) {
                            th = th9;
                            onnxTensor9 = createTensor3;
                        }
                    } catch (Throwable th10) {
                        th = th10;
                        onnxTensor9 = createTensor3;
                        onnxTensor11 = createTensor2;
                    }
                } catch (Throwable th11) {
                    onnxTensor9 = createTensor3;
                    onnxTensor11 = createTensor2;
                    result = null;
                    th = th11;
                    onnxTensor2 = null;
                    onnxTensor3 = null;
                    onnxTensor4 = null;
                    onnxTensor6 = null;
                    onnxTensor8 = null;
                    onnxTensor15 = null;
                    onnxTensor16 = run;
                }
            } catch (Throwable th12) {
                th = th12;
                onnxTensor9 = createTensor3;
                onnxTensor11 = createTensor2;
            }
            try {
                onnxTensor3 = OnnxTensor.createTensor(this.env, FloatBuffer.wrap(fArr3), new long[]{1, j});
                try {
                    onnxTensor4 = OnnxTensor.createTensor(this.env, FloatBuffer.wrap(fArr4), new long[]{1, j});
                    try {
                        onnxTensor6 = OnnxTensor.createTensor(this.env, FloatBuffer.wrap(fArr), new long[]{1, j});
                        try {
                            onnxTensor2 = OnnxTensor.createTensor(this.env, FloatBuffer.wrap(fArr2), new long[]{1, 1, j});
                            try {
                                HashMap hashMap2 = new HashMap(10);
                                hashMap2.put("sequence", onnxTensor7);
                                hashMap2.put(str3, createTensor);
                                hashMap2.put("durs_rate", onnxTensor3);
                                hashMap2.put("gt_durs", onnxTensor6);
                                hashMap2.put("gt_pitch", onnxTensor2);
                                hashMap2.put("pitch_coefs", onnxTensor4);
                                hashMap2.put(str2, onnxTensor5);
                                onnxTensor9 = onnxTensor17;
                                try {
                                    hashMap2.put("focus_mask", onnxTensor9);
                                    OrtSession.Result run3 = this.acousticSession.run(hashMap2);
                                    try {
                                        OnnxTensor onnxTensor25 = (OnnxTensor) run3.get(TYPE_STATEMENT);
                                        long[] shape = onnxTensor25.getInfo().getShape();
                                        if (shape.length >= TYPE_ALTERNATIVE_QUESTION) {
                                            try {
                                                i = (int) shape[2];
                                            } catch (Throwable th13) {
                                                result = run3;
                                                onnxTensor8 = null;
                                                onnxTensor18 = null;
                                                onnxTensor19 = null;
                                                th = th13;
                                                onnxTensor = createTensor;
                                                onnxTensor10 = null;
                                                onnxTensor13 = onnxTensor18;
                                                onnxTensor12 = onnxTensor19;
                                                closeQuietly(onnxTensor10);
                                                closeQuietly(result);
                                                closeQuietly(onnxTensor12);
                                                closeQuietly(onnxTensor13);
                                                closeQuietly(onnxTensor8);
                                                closeQuietly(onnxTensor2);
                                                closeQuietly(onnxTensor6);
                                                closeQuietly(onnxTensor4);
                                                closeQuietly(onnxTensor3);
                                                closeQuietly(onnxTensor9);
                                                closeQuietly(onnxTensor5);
                                                closeQuietly(onnxTensor11);
                                                closeQuietly(onnxTensor);
                                                closeQuietly(onnxTensor7);
                                                throw th;
                                            }
                                        } else {
                                            i = TYPE_STATEMENT;
                                        }
                                        if (i > 0) {
                                            float[] fArr5 = new float[i * 192];
                                            onnxTensor25.getFloatBuffer().get(fArr5);
                                            run3.close();
                                            onnxTensor8 = OnnxTensor.createTensor(this.env, FloatBuffer.wrap(fArr5), new long[]{1, 192, i});
                                            try {
                                                OrtSession.Result run4 = this.vocoderSession.run(Collections.singletonMap("mel", onnxTensor8));
                                                try {
                                                    FloatBuffer floatBuffer2 = ((OnnxTensor) run4.get(TYPE_STATEMENT)).getFloatBuffer();
                                                    int remaining = floatBuffer2.remaining();
                                                    if (remaining > 0) {
                                                        float[] fArr6 = new float[remaining];
                                                        floatBuffer2.get(fArr6);
                                                        sArr = floatsToPcm16(fArr6, voiceSpec.gain);
                                                        closeQuietly(run4);
                                                        closeQuietly(null);
                                                        closeQuietly(null);
                                                        closeQuietly(null);
                                                    } else {
                                                        try {
                                                            sArr = new short[TYPE_STATEMENT];
                                                            closeQuietly(run4);
                                                            closeQuietly(null);
                                                            closeQuietly(null);
                                                            closeQuietly(null);
                                                        } catch (Throwable th14) {
                                                            th = th14;
                                                            result = null;
                                                            onnxTensor20 = null;
                                                            onnxTensor21 = null;
                                                            th = th;
                                                            onnxTensor = createTensor;
                                                            onnxTensor10 = run4;
                                                            onnxTensor13 = onnxTensor20;
                                                            onnxTensor12 = onnxTensor21;
                                                            closeQuietly(onnxTensor10);
                                                            closeQuietly(result);
                                                            closeQuietly(onnxTensor12);
                                                            closeQuietly(onnxTensor13);
                                                            closeQuietly(onnxTensor8);
                                                            closeQuietly(onnxTensor2);
                                                            closeQuietly(onnxTensor6);
                                                            closeQuietly(onnxTensor4);
                                                            closeQuietly(onnxTensor3);
                                                            closeQuietly(onnxTensor9);
                                                            closeQuietly(onnxTensor5);
                                                            closeQuietly(onnxTensor11);
                                                            closeQuietly(onnxTensor);
                                                            closeQuietly(onnxTensor7);
                                                            throw th;
                                                        }
                                                    }
                                                } catch (Throwable th15) {
                                                    th = th15;
                                                    result = null;
                                                    onnxTensor20 = null;
                                                    onnxTensor21 = null;
                                                }
                                            } catch (Throwable th16) {
                                                result = null;
                                                th = th16;
                                                onnxTensor14 = null;
                                                onnxTensor15 = onnxTensor14;
                                                onnxTensor16 = onnxTensor14;
                                                onnxTensor = createTensor;
                                                onnxTensor10 = onnxTensor15;
                                                onnxTensor13 = onnxTensor16;
                                                onnxTensor12 = onnxTensor15;
                                                closeQuietly(onnxTensor10);
                                                closeQuietly(result);
                                                closeQuietly(onnxTensor12);
                                                closeQuietly(onnxTensor13);
                                                closeQuietly(onnxTensor8);
                                                closeQuietly(onnxTensor2);
                                                closeQuietly(onnxTensor6);
                                                closeQuietly(onnxTensor4);
                                                closeQuietly(onnxTensor3);
                                                closeQuietly(onnxTensor9);
                                                closeQuietly(onnxTensor5);
                                                closeQuietly(onnxTensor11);
                                                closeQuietly(onnxTensor);
                                                closeQuietly(onnxTensor7);
                                                throw th;
                                            }
                                        } else {
                                            sArr = new short[TYPE_STATEMENT];
                                            onnxTensor8 = null;
                                            closeQuietly(null);
                                            closeQuietly(run3);
                                            closeQuietly(null);
                                            closeQuietly(null);
                                        }
                                        closeQuietly(onnxTensor8);
                                        closeQuietly(onnxTensor2);
                                        closeQuietly(onnxTensor6);
                                        closeQuietly(onnxTensor4);
                                        closeQuietly(onnxTensor3);
                                        closeQuietly(onnxTensor9);
                                        closeQuietly(onnxTensor5);
                                        closeQuietly(onnxTensor11);
                                        closeQuietly(createTensor);
                                        closeQuietly(onnxTensor7);
                                        return sArr;
                                    } catch (Throwable th17) {
                                        onnxTensor8 = null;
                                        onnxTensor16 = null;
                                        onnxTensor15 = null;
                                        result = run3;
                                        th = th17;
                                        onnxTensor = createTensor;
                                        onnxTensor10 = onnxTensor15;
                                        onnxTensor13 = onnxTensor16;
                                        onnxTensor12 = onnxTensor15;
                                        closeQuietly(onnxTensor10);
                                        closeQuietly(result);
                                        closeQuietly(onnxTensor12);
                                        closeQuietly(onnxTensor13);
                                        closeQuietly(onnxTensor8);
                                        closeQuietly(onnxTensor2);
                                        closeQuietly(onnxTensor6);
                                        closeQuietly(onnxTensor4);
                                        closeQuietly(onnxTensor3);
                                        closeQuietly(onnxTensor9);
                                        closeQuietly(onnxTensor5);
                                        closeQuietly(onnxTensor11);
                                        closeQuietly(onnxTensor);
                                        closeQuietly(onnxTensor7);
                                        throw th;
                                    }
                                } catch (Throwable th18) {
                                    th = th18;
                                    result = null;
                                    th = th;
                                    onnxTensor8 = null;
                                    onnxTensor14 = onnxTensor8;
                                    onnxTensor15 = onnxTensor14;
                                    onnxTensor16 = onnxTensor14;
                                    onnxTensor = createTensor;
                                    onnxTensor10 = onnxTensor15;
                                    onnxTensor13 = onnxTensor16;
                                    onnxTensor12 = onnxTensor15;
                                    closeQuietly(onnxTensor10);
                                    closeQuietly(result);
                                    closeQuietly(onnxTensor12);
                                    closeQuietly(onnxTensor13);
                                    closeQuietly(onnxTensor8);
                                    closeQuietly(onnxTensor2);
                                    closeQuietly(onnxTensor6);
                                    closeQuietly(onnxTensor4);
                                    closeQuietly(onnxTensor3);
                                    closeQuietly(onnxTensor9);
                                    closeQuietly(onnxTensor5);
                                    closeQuietly(onnxTensor11);
                                    closeQuietly(onnxTensor);
                                    closeQuietly(onnxTensor7);
                                    throw th;
                                }
                            } catch (Throwable th19) {
                                th = th19;
                                onnxTensor9 = onnxTensor17;
                            }
                        } catch (Throwable th20) {
                            onnxTensor9 = onnxTensor17;
                            result = null;
                            th = th20;
                            onnxTensor2 = null;
                            onnxTensor8 = null;
                        }
                    } catch (Throwable th21) {
                        onnxTensor9 = onnxTensor17;
                        result = null;
                        th = th21;
                        onnxTensor2 = null;
                        onnxTensor6 = null;
                        onnxTensor8 = onnxTensor6;
                        onnxTensor14 = onnxTensor8;
                        onnxTensor15 = onnxTensor14;
                        onnxTensor16 = onnxTensor14;
                        onnxTensor = createTensor;
                        onnxTensor10 = onnxTensor15;
                        onnxTensor13 = onnxTensor16;
                        onnxTensor12 = onnxTensor15;
                        closeQuietly(onnxTensor10);
                        closeQuietly(result);
                        closeQuietly(onnxTensor12);
                        closeQuietly(onnxTensor13);
                        closeQuietly(onnxTensor8);
                        closeQuietly(onnxTensor2);
                        closeQuietly(onnxTensor6);
                        closeQuietly(onnxTensor4);
                        closeQuietly(onnxTensor3);
                        closeQuietly(onnxTensor9);
                        closeQuietly(onnxTensor5);
                        closeQuietly(onnxTensor11);
                        closeQuietly(onnxTensor);
                        closeQuietly(onnxTensor7);
                        throw th;
                    }
                } catch (Throwable th22) {
                    onnxTensor9 = onnxTensor17;
                    result = null;
                    th = th22;
                    onnxTensor2 = null;
                    onnxTensor4 = null;
                    onnxTensor6 = onnxTensor4;
                    onnxTensor8 = onnxTensor6;
                    onnxTensor14 = onnxTensor8;
                    onnxTensor15 = onnxTensor14;
                    onnxTensor16 = onnxTensor14;
                    onnxTensor = createTensor;
                    onnxTensor10 = onnxTensor15;
                    onnxTensor13 = onnxTensor16;
                    onnxTensor12 = onnxTensor15;
                    closeQuietly(onnxTensor10);
                    closeQuietly(result);
                    closeQuietly(onnxTensor12);
                    closeQuietly(onnxTensor13);
                    closeQuietly(onnxTensor8);
                    closeQuietly(onnxTensor2);
                    closeQuietly(onnxTensor6);
                    closeQuietly(onnxTensor4);
                    closeQuietly(onnxTensor3);
                    closeQuietly(onnxTensor9);
                    closeQuietly(onnxTensor5);
                    closeQuietly(onnxTensor11);
                    closeQuietly(onnxTensor);
                    closeQuietly(onnxTensor7);
                    throw th;
                }
            } catch (Throwable th23) {
                th = th23;
                onnxTensor9 = onnxTensor17;
                result = null;
                th = th;
                onnxTensor2 = null;
                onnxTensor3 = null;
                onnxTensor4 = null;
                onnxTensor6 = onnxTensor4;
                onnxTensor8 = onnxTensor6;
                onnxTensor14 = onnxTensor8;
                onnxTensor15 = onnxTensor14;
                onnxTensor16 = onnxTensor14;
                onnxTensor = createTensor;
                onnxTensor10 = onnxTensor15;
                onnxTensor13 = onnxTensor16;
                onnxTensor12 = onnxTensor15;
                closeQuietly(onnxTensor10);
                closeQuietly(result);
                closeQuietly(onnxTensor12);
                closeQuietly(onnxTensor13);
                closeQuietly(onnxTensor8);
                closeQuietly(onnxTensor2);
                closeQuietly(onnxTensor6);
                closeQuietly(onnxTensor4);
                closeQuietly(onnxTensor3);
                closeQuietly(onnxTensor9);
                closeQuietly(onnxTensor5);
                closeQuietly(onnxTensor11);
                closeQuietly(onnxTensor);
                closeQuietly(onnxTensor7);
                throw th;
            }
        } catch (Throwable th24) {
            onnxTensor11 = createTensor2;
            result = null;
            th = th24;
            onnxTensor2 = null;
            onnxTensor3 = null;
            onnxTensor4 = null;
            onnxTensor6 = null;
            onnxTensor8 = onnxTensor6;
            onnxTensor9 = onnxTensor8;
            onnxTensor14 = onnxTensor9;
            onnxTensor15 = onnxTensor14;
            onnxTensor16 = onnxTensor14;
            onnxTensor = createTensor;
            onnxTensor10 = onnxTensor15;
            onnxTensor13 = onnxTensor16;
            onnxTensor12 = onnxTensor15;
            closeQuietly(onnxTensor10);
            closeQuietly(result);
            closeQuietly(onnxTensor12);
            closeQuietly(onnxTensor13);
            closeQuietly(onnxTensor8);
            closeQuietly(onnxTensor2);
            closeQuietly(onnxTensor6);
            closeQuietly(onnxTensor4);
            closeQuietly(onnxTensor3);
            closeQuietly(onnxTensor9);
            closeQuietly(onnxTensor5);
            closeQuietly(onnxTensor11);
            closeQuietly(onnxTensor);
            closeQuietly(onnxTensor7);
            throw new RuntimeException(th);
        }
        return new short[0];
    }

    private static long[] buildSentenceTypeIds(List<Integer> list, String str) {
        int i;
        int size = list.size();
        long[] jArr = new long[size];
        if (size <= 2) {
            return jArr;
        }
        int i2 = size - 2;
        StringBuilder sb = new StringBuilder(i2);
        int i3 = TYPE_WH_QUESTION;
        while (true) {
            i = size - 1;
            if (i3 >= i) {
                break;
            }
            sb.append(SYMBOLS.charAt(list.get(i3).intValue()));
            i3 += TYPE_WH_QUESTION;
        }
        String sb2 = sb.toString();
        int length = sb2.length();
        int[] iArr = new int[length];
        Matcher matcher = SENT_SPLIT_RE.matcher(sb2);
        int i4 = TYPE_STATEMENT;
        int i5 = i4;
        while (matcher.find()) {
            Arrays.fill(iArr, i4, matcher.end(), i5);
            i4 = matcher.end();
            i5 += TYPE_WH_QUESTION;
        }
        Arrays.fill(iArr, i4, length, i5);
        int i6 = i5 + TYPE_WH_QUESTION;
        String[] split = SENT_SPLIT_RE.split(str.trim());
        int[] iArr2 = new int[i6];
        if (split.length == i6) {
            for (int i7 = TYPE_STATEMENT; i7 < i6; i7 += TYPE_WH_QUESTION) {
                iArr2[i7] = classifySentenceType(split[i7]);
            }
        } else {
            for (int i8 = TYPE_STATEMENT; i8 < i6; i8 += TYPE_WH_QUESTION) {
                StringBuilder sb3 = new StringBuilder();
                for (int i9 = TYPE_STATEMENT; i9 < length; i9 += TYPE_WH_QUESTION) {
                    if (iArr[i9] == i8) {
                        sb3.append(sb2.charAt(i9));
                    }
                }
                iArr2[i8] = classifySentenceType(sb3.toString().replace("+", ""));
            }
        }
        int i10 = TYPE_STATEMENT;
        while (i10 < length) {
            int i11 = i10 + TYPE_WH_QUESTION;
            jArr[i11] = iArr2[Math.min(iArr[i10], i6 - 1)];
            i10 = i11;
        }
        jArr[TYPE_STATEMENT] = jArr[TYPE_WH_QUESTION];
        jArr[i] = jArr[i2];
        return jArr;
    }

    private static int classifySentenceType(String str) {
        String str2;
        if (str == null) {
            return TYPE_STATEMENT;
        }
        String trim = str.trim();
        if (trim.isEmpty()) {
            return TYPE_STATEMENT;
        }
        if (trim.endsWith("?!") || trim.endsWith("?..") || trim.endsWith("?...") || trim.endsWith("?…")) {
            str2 = trim;
            while (!str2.isEmpty() && (str2.endsWith(".") || str2.endsWith("!") || str2.endsWith("…"))) {
                str2 = str2.substring(TYPE_STATEMENT, str2.length() - TYPE_WH_QUESTION);
            }
        } else {
            str2 = trim;
        }
        if (!str2.endsWith("?")) {
            return trim.endsWith("!") ? TYPE_EXCLAMATION : TYPE_STATEMENT;
        }
        String trim2 = str2.replace("+", "").replace((char) 1105, (char) 1077).replace((char) 1025, (char) 1045).replaceAll("\\s+", " ").trim();
        if (TAG_Q_RE.matcher(trim2).find()) {
            return TYPE_TAG_QUESTION;
        }
        if (hasWhPrefix(trim2)) {
            return TYPE_WH_QUESTION;
        }
        if (ALT_ILI_RE.matcher(trim2).find()) {
            return TYPE_ALTERNATIVE_QUESTION;
        }
        return 2;
    }

    private static boolean hasWhPrefix(String str) {
        Matcher matcher = WORD_RE.matcher(str.toLowerCase(RU));
        int i = TYPE_STATEMENT;
        int i2 = i;
        while (matcher.find() && i < 8 && i2 < TYPE_TAG_QUESTION) {
            i += TYPE_WH_QUESTION;
            String group = matcher.group();
            if (!LEADING_FILLERS.contains(group)) {
                i2 += TYPE_WH_QUESTION;
                if (WH_FORMS.contains(group)) {
                    return true;
                }
            }
        }
        return false;
    }

    /* JADX WARN: Code restructure failed: missing block: B:45:0x00a8, code lost:
    
        r9 = r7;
     */
    /* JADX WARN: Code restructure failed: missing block: B:47:0x00ac, code lost:
    
        if (r9 <= ((r12 / app.lista.reader.SileroNeuralBackend.TYPE_ALTERNATIVE_QUESTION) + r6)) goto L76;
     */
    /* JADX WARN: Code restructure failed: missing block: B:49:0x00b8, code lost:
    
        if (java.lang.Character.isWhitespace(r5.charAt(r9 - 1)) == false) goto L50;
     */
    /* JADX WARN: Code restructure failed: missing block: B:50:0x00bc, code lost:
    
        r9 = r9 - 1;
     */
    /* JADX WARN: Code restructure failed: missing block: B:52:0x00ba, code lost:
    
        r8 = r9;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private static List<String> splitIntoUtterances(String str, int i) {
        String trim = str.trim();
        if (trim.length() <= i) {
            return Collections.singletonList(trim);
        }
        ArrayList arrayList = new ArrayList();
        String[] split = SENT_SPLIT_RE.split(trim);
        StringBuilder sb = new StringBuilder();
        int length = split.length;
        for (int i2 = TYPE_STATEMENT; i2 < length; i2 += TYPE_WH_QUESTION) {
            String trim2 = split[i2].trim();
            if (!trim2.isEmpty()) {
                if (sb.length() > 0 && sb.length() + TYPE_WH_QUESTION + trim2.length() <= i) {
                    sb.append(' ');
                    sb.append(trim2);
                } else {
                    if (sb.length() > 0) {
                        arrayList.add(sb.toString());
                        sb.setLength(TYPE_STATEMENT);
                    }
                    if (trim2.length() <= i) {
                        sb.append(trim2);
                    } else {
                        int i3 = TYPE_STATEMENT;
                        while (i3 < trim2.length()) {
                            int min = Math.min(i3 + i, trim2.length());
                            if (min < trim2.length()) {
                                int i4 = min;
                                while (true) {
                                    if (i4 <= (i / 2) + i3) {
                                        i4 = -1;
                                        break;
                                    }
                                    char charAt = trim2.charAt(i4 - 1);
                                    if (charAt == ',' || charAt == ';' || charAt == ':' || charAt == 8212 || charAt == 8211) {
                                        break;
                                    }
                                    i4--;
                                }
                                if (i4 > i3) {
                                    min = i4;
                                }
                            }
                            String trim3 = trim2.substring(i3, min).trim();
                            if (!trim3.isEmpty()) {
                                arrayList.add(trim3);
                            }
                            i3 = min;
                        }
                    }
                }
            }
        }
        if (sb.length() > 0) {
            arrayList.add(sb.toString());
        }
        return arrayList;
    }

    /* JADX WARN: Removed duplicated region for block: B:15:0x0073  */
    /* JADX WARN: Removed duplicated region for block: B:18:0x0075  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private static short[] floatsToPcm16(float[] samples, float gain) {
        int length = samples.length;
        short[] pcm = new short[length];
        int fadeIn = Math.min(192, length / 8);
        int fadeOut = Math.min(384, length / 6);
        for (int i = 0; i < length; i++) {
            float sample = samples[i];
            if (!Float.isFinite(sample)) sample = 0.0f;
            sample *= gain;
            if (sample > 0.9f || sample < -0.9f) {
                sample = (float) ((Math.signum(sample) * 0.9d)
                        + (Math.tanh((Math.abs(sample) - 0.9d) * 4.0d)
                        * 0.095d * Math.signum(sample)));
            }
            if (fadeIn > 0 && i < fadeIn) {
                sample *= i / (float) fadeIn;
            } else if (fadeOut > 0 && i >= length - fadeOut) {
                sample *= (length - 1 - i) / (float) fadeOut;
            }
            int value = Math.round(sample * 32767.0f);
            value = Math.max(-32768, Math.min(32767, value));
            pcm[i] = (short) value;
        }
        return pcm;
    }

    @Override // app.lista.reader.OfflineTtsBackend
    public void releaseModels() {
        synchronized (this.engineLock) {
            closeQuietly(this.vocoderSession);
            this.vocoderSession = null;
            closeQuietly(this.acousticSession);
            this.acousticSession = null;
            closeQuietly(this.pitchSession);
            this.pitchSession = null;
            closeQuietly(this.durSession);
            this.durSession = null;
            SileroStressEngine sileroStressEngine = this.stressEngine;
            if (sileroStressEngine != null) {
                sileroStressEngine.close();
                this.stressEngine = null;
            }
        }
    }

    private static boolean containsCyrillic(String str) {
        for (int i = TYPE_STATEMENT; i < str.length(); i += TYPE_WH_QUESTION) {
            char charAt = str.charAt(i);
            if (charAt >= 1072 && charAt <= 1103) {
                return true;
            }
            if ((charAt >= 1040 && charAt <= 1071) || charAt == 1105 || charAt == 1025) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> setOf(String... strArr) {
        HashSet hashSet = new HashSet(strArr.length * 2);
        Collections.addAll(hashSet, strArr);
        return Collections.unmodifiableSet(hashSet);
    }

    /* JADX DEBUG: Another duplicated slice has different insns count: {[]}, finally: {[THROW, INVOKE, MOVE_EXCEPTION, THROW, INVOKE, MOVE_EXCEPTION] complete} */
    /* JADX DEBUG: Finally have unexpected throw blocks count: 2, expect 1 */
    /* JADX DEBUG: Incorrect finally slice size: {[INVOKE, INVOKE, INVOKE, CHECK_CAST, INVOKE, INVOKE, INVOKE, INVOKE, INVOKE, IF, INVOKE] complete}, expected: {[INVOKE, INVOKE, INVOKE, CHECK_CAST, INVOKE, INVOKE, INVOKE, IF, INVOKE] complete} */
    /* JADX WARN: Code restructure failed: missing block: B:40:0x0106, code lost:
    
        throw new java.io.IOException("Missing fp16_weights.bin");
     */
    /* JADX WARN: Finally extract failed */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public static void reconstructModelsIfNeeded(File file) throws IOException {
        File file2 = file;
        String str = "COS";
        File file3 = new File(file2, "reconstruct.tsv");
        if (!file3.isFile()) {
            TtsDiag.log("info", "tts_reconstruct", "no_tsv_skip");
            return;
        }
        TtsDiag.log("info", "tts_reconstruct", "start");
        File file4 = new File(file2, "fp16_weights.bin");
        RandomAccessFile randomAccessFile = file4.isFile() ? new RandomAccessFile(file4, "r") : null;
        HashMap hashMap = new HashMap();
        try {
            BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(new FileInputStream(file3), StandardCharsets.UTF_8));
            try {
            byte[] bArr = new byte[65536];
            byte[] bArr2 = new byte[131072];
            int rows = 0;
            while (true) {
                String readLine = bufferedReader.readLine();
                if (readLine != null) {
                    String trim = readLine.trim();
                    if (!trim.isEmpty()) {
                        rows++;
                        String[] split = trim.split("\t");
                            String str2 = split[TYPE_STATEMENT];
                            String str3 = split[TYPE_WH_QUESTION];
                            long parseLong = Long.parseLong(split[2]);
                            RandomAccessFile randomAccessFile2 = (RandomAccessFile) hashMap.get(str3);
                            if (randomAccessFile2 == null) {
                                randomAccessFile2 = new RandomAccessFile(new File(file2, str3), "rw");
                                hashMap.put(str3, randomAccessFile2);
                            }
                            int i = 8;
                            if (!str.equals(str2) && !"SIN".equals(str2)) {
                                if ("FP16".equals(str2)) {
                                    if (randomAccessFile == null) {
                                        TtsDiag.log("warn", "tts_reconstruct", "fp16_source_missing rows=" + rows);
                                        break;
                                    }
                                    int parseInt = Integer.parseInt(split[TYPE_ALTERNATIVE_QUESTION]);
                                    randomAccessFile.seek(Long.parseLong(split[TYPE_TAG_QUESTION]));
                                    randomAccessFile2.seek(parseLong);
                                    while (parseInt > 0) {
                                        int min = Math.min(parseInt, 32768);
                                        randomAccessFile.readFully(bArr, TYPE_STATEMENT, min * 2);
                                        int i2 = TYPE_STATEMENT;
                                        int i3 = TYPE_STATEMENT;
                                        while (i3 < min) {
                                            int i4 = i3 * 2;
                                            int halfToFloatBits = halfToFloatBits(((bArr[i4 + TYPE_WH_QUESTION] & 255) << i) | (bArr[i4] & 255));
                                            int i5 = i2 + TYPE_WH_QUESTION;
                                            bArr2[i2] = (byte) halfToFloatBits;
                                            int i6 = i5 + TYPE_WH_QUESTION;
                                            bArr2[i5] = (byte) (halfToFloatBits >>> 8);
                                            int i7 = i6 + TYPE_WH_QUESTION;
                                            bArr2[i6] = (byte) (halfToFloatBits >>> 16);
                                            i2 = i7 + TYPE_WH_QUESTION;
                                            bArr2[i7] = (byte) (halfToFloatBits >>> 24);
                                            i3 += TYPE_WH_QUESTION;
                                            i = 8;
                                        }
                                        randomAccessFile2.write(bArr2, TYPE_STATEMENT, min * TYPE_TAG_QUESTION);
                                        parseInt -= min;
                                        i = 8;
                                    }
                                    continue;
                                }
                                file2 = file;
                                file3 = file3;
                                bArr = bArr;
                                bArr2 = bArr2;
                                str = str;
                                file4 = file4;
                            }
                            boolean equals = str.equals(str2);
                            int parseInt2 = Integer.parseInt(split[TYPE_ALTERNATIVE_QUESTION]);
                            long[] jArr = new long[parseInt2];
                            double d = 6.283185307179586d / parseInt2;
                            for (int i8 = TYPE_STATEMENT; i8 < parseInt2; i8 += TYPE_WH_QUESTION) {
                                double d2 = i8 * d;
                                jArr[i8] = Double.doubleToRawLongBits(equals ? Math.cos(d2) : Math.sin(d2));
                            }
                            byte[] bArr3 = new byte[parseInt2 * 8];
                            randomAccessFile2.seek(parseLong);
                            int i9 = TYPE_STATEMENT;
                            while (i9 < parseInt2) {
                                int i10 = TYPE_STATEMENT;
                                int i11 = TYPE_STATEMENT;
                                int i12 = TYPE_STATEMENT;
                                while (i10 < parseInt2) {
                                    byte[] bArr4 = bArr;
                                    byte[] bArr5 = bArr2;
                                    long j = jArr[i11];
                                    int i13 = i12 + TYPE_WH_QUESTION;
                                    String str4 = str;
                                    bArr3[i12] = (byte) j;
                                    int i14 = i13 + TYPE_WH_QUESTION;
                                    File file5 = file3;
                                    File file6 = file4;
                                    bArr3[i13] = (byte) (j >>> 8);
                                    int i15 = i14 + TYPE_WH_QUESTION;
                                    RandomAccessFile randomAccessFile3 = randomAccessFile2;
                                    bArr3[i14] = (byte) (j >>> 16);
                                    int i16 = i15 + TYPE_WH_QUESTION;
                                    bArr3[i15] = (byte) (j >>> 24);
                                    int i17 = i16 + TYPE_WH_QUESTION;
                                    bArr3[i16] = (byte) (j >>> 32);
                                    int i18 = i17 + TYPE_WH_QUESTION;
                                    bArr3[i17] = (byte) (j >>> 40);
                                    int i19 = i18 + TYPE_WH_QUESTION;
                                    bArr3[i18] = (byte) (j >>> 48);
                                    i12 = i19 + TYPE_WH_QUESTION;
                                    bArr3[i19] = (byte) (j >>> 56);
                                    i11 += i9;
                                    if (i11 >= parseInt2) {
                                        i11 -= parseInt2;
                                    }
                                    i10 += TYPE_WH_QUESTION;
                                    file3 = file5;
                                    bArr = bArr4;
                                    bArr2 = bArr5;
                                    randomAccessFile2 = randomAccessFile3;
                                    str = str4;
                                    file4 = file6;
                                }
                                String str5 = str;
                                File file7 = file3;
                                File file8 = file4;
                                byte[] bArr6 = bArr;
                                byte[] bArr7 = bArr2;
                                randomAccessFile2.write(bArr3);
                                i9 += TYPE_WH_QUESTION;
                                file3 = file7;
                                bArr = bArr6;
                                bArr2 = bArr7;
                                str = str5;
                                file4 = file8;
                            }
                            file2 = file;
                            file3 = file3;
                            bArr = bArr;
                            bArr2 = bArr2;
                            str = str;
                            file4 = file4;
                        }
                    } else {
                        File file9 = file3;
                        File file10 = file4;
                        TtsDiag.log("info", "tts_reconstruct", "done rows=" + rows);
                        bufferedReader.close();
                        Iterator it = hashMap.values().iterator();
                        while (it.hasNext()) {
                            IoUtils.closeQuietly((RandomAccessFile) it.next());
                        }
                        IoUtils.closeQuietly(randomAccessFile);
                        file10.delete();
                        file9.delete();
                        return;
                    }
                }
            } finally {
            }
        } catch (Throwable th) {
            Iterator it2 = hashMap.values().iterator();
            while (it2.hasNext()) {
                IoUtils.closeQuietly((RandomAccessFile) it2.next());
            }
            IoUtils.closeQuietly(randomAccessFile);
            throw th;
        }
    }

    private static void closeQuietly(AutoCloseable autoCloseable) {
        if (autoCloseable != null) {
            try {
                autoCloseable.close();
            } catch (Throwable unused) {
            }
        }
    }
}
