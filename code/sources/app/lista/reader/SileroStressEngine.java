package app.lista.reader;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtLoggingLevel;
import ai.onnxruntime.OrtSession;
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/* loaded from: classes.dex */
public final class SileroStressEngine {
    private static final int CLS_ID = 2;
    private static final int HOMO_END_ID = 83829;
    private static final int HOMO_START_ID = 83828;
    private static final int PAD_ID = 0;
    private static final int SEP_ID = 3;
    private static final int UNK_ID = 1;
    private static final int UNK_NGRAM_ID = 126521;
    private static final int WINDOW_SIZE = 300;
    private Map<String, Integer> bertVocab;
    private final OrtEnvironment env;
    private byte[] excBlob;
    private int excCount;
    private int[] excOffsets;
    private int[] excPacked;
    private Map<String, String[]> homodict;
    private byte[] ngBlob;
    private int ngCount;
    private int[] ngIds;
    private int[] ngOffsets;
    private OrtSession ngramSession;
    private Map<String, List<PhraseRule>> phrases;
    private OrtSession stressSession;
    private static final Locale RU = new Locale("ru", "RU");
    private static final Pattern TAG_WORD_RE = Pattern.compile("(?=.*[а-яё])[а-яё+]+", 66);
    private static final Pattern RE_REMOVE_EXTRA = Pattern.compile("[^a-zA-Zа-яА-ЯёЁ0-9\\s.!?,\\-]");
    private static final Pattern RE_SPACES = Pattern.compile("\\s+");
    private static final Pattern RE_DOUBLE_DASH = Pattern.compile("-{2,}");
    private static final Pattern RE_REPEAT_PUNCT = Pattern.compile("([.!?])\\1+");
    private static final Pattern RE_REPEAT_COMMA = Pattern.compile(",{2,}");
    private static final Pattern RE_SPACE_BEFORE_PUNCT = Pattern.compile("\\s+([.,!?])");
    private static final Pattern RE_PUNCT_ADD_SPACE = Pattern.compile("([.,!?])(?=\\S)");
    private static final Pattern NGRAM_SPLIT_RE = Pattern.compile("([\\s.,!?;:<>=()/\\\\]+)");

    private static boolean isPhraseBoundaryChar(char c) {
        return (c >= 1072 && c <= 1103) || (c >= 1040 && c <= 1071) || c == 1105 || c == 1025 || c == '-';
    }

    private static boolean isVowel(char c) {
        if (c == 1072 || c == 1077 || c == 1080 || c == 1086 || c == 1091 || c == 1099 || c == 1105) {
            return true;
        }
        switch (c) {
            case 1101:
            case 1102:
            case 1103:
                return true;
            default:
                return false;
        }
    }

    private static final class PhraseRule {
        final String phrase;
        final String pred;

        PhraseRule(String str, String str2) {
            this.pred = str;
            this.phrase = str2;
        }
    }

    private static final class HomoHit {
        final int end;
        final String lowerWord;
        final String rawWord;
        final String regexPred;
        final int start;

        HomoHit(int i, int i2, String str, String str2, String str3) {
            this.start = i;
            this.end = i2;
            this.rawWord = str;
            this.lowerWord = str2;
            this.regexPred = str3;
        }
    }

    public SileroStressEngine(OrtEnvironment ortEnvironment) {
        this.env = ortEnvironment;
    }

    public synchronized void load(File file, File file2, int i) throws IOException, OrtException {
        if (this.stressSession == null || this.ngramSession == null) {
            loadBertVocab(new File(file2, "bert_vocab.txt.gz"));
            loadNgrams(new File(file2, "ngrams.tsv.gz"));
            loadExceptions(new File(file2, "exceptions.tsv.gz"));
            loadHomodict(new File(file2, "homodict.tsv.gz"));
            loadPhrases(new File(file2, "phrases.tsv.gz"));
            OrtSession.SessionOptions createLowMemOptions = createLowMemOptions(i);
            try {
                this.ngramSession = this.env.createSession(new File(file, "ngram_core.onnx").getAbsolutePath(), createLowMemOptions);
                this.stressSession = this.env.createSession(new File(file, "silero_stress.onnx").getAbsolutePath(), createLowMemOptions);
            } finally {
                createLowMemOptions.close();
            }
        }
    }

    public synchronized void close() {
        OrtSession ortSession = this.stressSession;
        if (ortSession != null) {
            try {
                ortSession.close();
            } catch (Throwable unused) {
            }
            this.stressSession = null;
        }
        OrtSession ortSession2 = this.ngramSession;
        if (ortSession2 != null) {
            try {
                ortSession2.close();
            } catch (Throwable unused2) {
            }
            this.ngramSession = null;
        }
    }

    static OrtSession.SessionOptions createLowMemOptions(int i) throws OrtException {
        OrtSession.SessionOptions sessionOptions = new OrtSession.SessionOptions();
        sessionOptions.setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR);
        sessionOptions.setIntraOpNumThreads(Math.max(UNK_ID, i));
        sessionOptions.setInterOpNumThreads(UNK_ID);
        sessionOptions.setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL);
        sessionOptions.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
        sessionOptions.setCPUArenaAllocator(false);
        sessionOptions.setMemoryPatternOptimization(false);
        return sessionOptions;
    }

    public String accentuate(String str) throws OrtException {
        return (str == null || str.isEmpty()) ? "" : applyNgramAccentor(solveHomographs(str));
    }

    /* JADX WARN: Removed duplicated region for block: B:154:0x0231  */
    /* JADX WARN: Removed duplicated region for block: B:156:0x0236  */
    /* JADX WARN: Removed duplicated region for block: B:158:0x023b  */
    /* JADX WARN: Removed duplicated region for block: B:160:0x0240  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private String solveHomographs(String str) throws OrtException {
        ArrayList<HomoHit> arrayList;
        int[] iArr;
        int i;
        int i2;
        String str2;
        int i3;
        OnnxTensor onnxTensor;
        OnnxTensor onnxTensor2;
        OnnxTensor onnxTensor3;
        OrtSession.Result result;
        String str3 = str;
        ArrayList arrayList2 = new ArrayList();
        ArrayList<int[]> arrayList3 = new ArrayList();
        ArrayList arrayList4 = new ArrayList();
        ArrayList arrayList5 = new ArrayList();
        Matcher matcher = TAG_WORD_RE.matcher(str3);
        while (matcher.find()) {
            String group = matcher.group();
            if (group.indexOf(43) < 0) {
                Locale locale = RU;
                String lowerCase = group.toLowerCase(locale);
                boolean containsKey = this.homodict.containsKey(lowerCase);
                List<PhraseRule> list = this.phrases.get(lowerCase);
                if (containsKey || list != null) {
                    int start = matcher.start();
                    int end = matcher.end();
                    Matcher matcher2 = matcher;
                    String cleanContext = cleanContext(str3.substring(PAD_ID, start), true);
                    if (cleanContext.length() > 150) {
                        cleanContext = cleanContext.substring(cleanContext.length() - 150);
                    }
                    String cleanContext2 = cleanContext(str3.substring(end), false);
                    ArrayList arrayList6 = arrayList5;
                    if (cleanContext2.length() > 150) {
                        cleanContext2 = cleanContext2.substring(PAD_ID, 150);
                    }
                    String trim = (cleanContext + " [HOMO] " + lowerCase + " [/HOMO] " + cleanContext2).trim();
                    String matchPhraseRule = list != null ? matchPhraseRule(list, trim.toLowerCase(locale)) : null;
                    if (matchPhraseRule != null) {
                        arrayList2.add(new HomoHit(start, end, group, lowerCase, matchPhraseRule));
                    } else if (containsKey) {
                        int[] bertEncode = bertEncode(trim);
                        int i4 = -1;
                        int i5 = -1;
                        int i6 = PAD_ID;
                        while (true) {
                            if (i6 >= bertEncode.length) {
                                break;
                            }
                            int i7 = bertEncode[i6];
                            if (i7 != HOMO_START_ID || i5 >= 0) {
                                if (i7 == HOMO_END_ID) {
                                    i4 = i6;
                                    break;
                                }
                            } else {
                                i5 = i6;
                            }
                            i6 += UNK_ID;
                        }
                        if (i5 >= 0 && i4 >= 0) {
                            arrayList3.add(bertEncode);
                            arrayList4.add(Long.valueOf(i5));
                            Long valueOf = Long.valueOf(i4);
                            arrayList5 = arrayList6;
                            arrayList5.add(valueOf);
                            arrayList2.add(new HomoHit(start, end, group, lowerCase, null));
                            str3 = str;
                            matcher = matcher2;
                        }
                    }
                    arrayList5 = arrayList6;
                    str3 = str;
                    matcher = matcher2;
                }
            }
        }
        if (arrayList2.isEmpty()) {
            return str;
        }
        if (arrayList3.isEmpty()) {
            arrayList = arrayList2;
            iArr = null;
        } else {
            int size = arrayList3.size();
            int i8 = PAD_ID;
            for (int[] iArr2 : arrayList3) {
                if (iArr2.length > i8) {
                    i8 = iArr2.length;
                }
            }
            long[] jArr = new long[size * i8];
            long[] jArr2 = new long[size];
            long[] jArr3 = new long[size];
            int i9 = PAD_ID;
            while (i9 < size) {
                int[] iArr3 = (int[]) arrayList3.get(i9);
                int i10 = i9 * i8;
                int i11 = PAD_ID;
                while (i11 < iArr3.length) {
                    jArr[i10 + i11] = iArr3[i11];
                    i11 += UNK_ID;
                    arrayList2 = arrayList2;
                    arrayList3 = arrayList3;
                }
                jArr2[i9] = ((Long) arrayList4.get(i9)).longValue();
                jArr3[i9] = ((Long) arrayList5.get(i9)).longValue();
                i9 += UNK_ID;
                arrayList2 = arrayList2;
                arrayList3 = arrayList3;
            }
            arrayList = arrayList2;
            try {
                long j = size;
                onnxTensor = OnnxTensor.createTensor(this.env, LongBuffer.wrap(jArr), new long[]{j, i8});
                try {
                    onnxTensor2 = OnnxTensor.createTensor(this.env, LongBuffer.wrap(jArr2), new long[]{j});
                    try {
                        onnxTensor3 = OnnxTensor.createTensor(this.env, LongBuffer.wrap(jArr3), new long[]{j});
                        try {
                            HashMap hashMap = new HashMap(4);
                            hashMap.put("input_ids", onnxTensor);
                            hashMap.put("homo_start_ids", onnxTensor2);
                            hashMap.put("homo_end_ids", onnxTensor3);
                            result = this.stressSession.run(hashMap);
                            try {
                                FloatBuffer floatBuffer = ((OnnxTensor) result.get(PAD_ID)).getFloatBuffer();
                                int[] iArr4 = new int[size];
                                for (int i12 = PAD_ID; i12 < size; i12 += UNK_ID) {
                                    iArr4[i12] = 1.0d / (Math.exp(-((double) floatBuffer.get(i12))) + 1.0d) >= 0.5d ? UNK_ID : PAD_ID;
                                }
                                if (result != null) {
                                    result.close();
                                }
                                if (onnxTensor != null) {
                                    onnxTensor.close();
                                }
                                if (onnxTensor2 != null) {
                                    onnxTensor2.close();
                                }
                                if (onnxTensor3 != null) {
                                    onnxTensor3.close();
                                }
                                iArr = iArr4;
                            } catch (Throwable th) {
                                th = th;
                                if (result != null) {
                                    result.close();
                                }
                                if (onnxTensor != null) {
                                    onnxTensor.close();
                                }
                                if (onnxTensor2 != null) {
                                    onnxTensor2.close();
                                }
                                if (onnxTensor3 != null) {
                                    onnxTensor3.close();
                                }
                                throw th;
                            }
                        } catch (Throwable th2) {
                            th = th2;
                            result = null;
                            if (result != null) {
                            }
                            if (onnxTensor != null) {
                            }
                            if (onnxTensor2 != null) {
                            }
                            if (onnxTensor3 != null) {
                            }
                            throw th;
                        }
                    } catch (Throwable th3) {
                        th = th3;
                        onnxTensor3 = null;
                        result = null;
                        if (result != null) {
                        }
                        if (onnxTensor != null) {
                        }
                        if (onnxTensor2 != null) {
                        }
                        if (onnxTensor3 != null) {
                        }
                        throw th;
                    }
                } catch (Throwable th4) {
                    th = th4;
                    onnxTensor2 = null;
                    onnxTensor3 = null;
                    result = null;
                    if (result != null) {
                    }
                    if (onnxTensor != null) {
                    }
                    if (onnxTensor2 != null) {
                    }
                    if (onnxTensor3 != null) {
                    }
                    throw th;
                }
            } catch (Throwable th5) {
                th = th5;
                onnxTensor = null;
            }
        }
        StringBuilder sb = new StringBuilder(str.length() + arrayList.size() + 4);
        int i13 = PAD_ID;
        int i14 = PAD_ID;
        for (HomoHit homoHit : arrayList) {
            sb.append((CharSequence) str, i14, homoHit.start);
            if (homoHit.regexPred != null) {
                str2 = homoHit.regexPred;
            } else {
                String[] strArr = this.homodict.get(homoHit.lowerWord);
                if (iArr == null || i13 >= iArr.length) {
                    i = UNK_ID;
                    i2 = PAD_ID;
                } else {
                    int i15 = i13 + UNK_ID;
                    i2 = iArr[i13];
                    i13 = i15;
                    i = UNK_ID;
                }
                str2 = strArr[i2 == i ? (char) 1 : (char) 0];
            }
            int indexOf = str2.indexOf(43);
            if (indexOf >= 0) {
                StringBuilder sb2 = new StringBuilder();
                i3 = PAD_ID;
                sb2.append(str2.substring(PAD_ID, indexOf));
                sb2.append(str2.substring(indexOf + UNK_ID));
                str2 = sb2.toString();
            } else {
                i3 = PAD_ID;
            }
            StringBuilder sb3 = new StringBuilder(str2.length() + UNK_ID);
            int min = Math.min(homoHit.rawWord.length(), str2.length());
            for (int i16 = i3; i16 < min; i16 += UNK_ID) {
                char charAt = homoHit.rawWord.charAt(i16);
                char charAt2 = str2.charAt(i16);
                sb3.append(Character.isUpperCase(charAt) ? Character.toUpperCase(charAt2) : Character.toLowerCase(charAt2));
            }
            if (str2.length() > min) {
                sb3.append((CharSequence) str2, min, str2.length());
            }
            if (indexOf >= 0 && indexOf <= sb3.length()) {
                sb3.insert(indexOf, '+');
            }
            sb.append((CharSequence) sb3);
            i14 = homoHit.end;
        }
        sb.append((CharSequence) str, i14, str.length());
        return sb.toString();
    }

    private static String matchPhraseRule(List<PhraseRule> list, String str) {
        int length = str.length();
        for (int i = PAD_ID; i < list.size(); i += UNK_ID) {
            PhraseRule phraseRule = list.get(i);
            String str2 = phraseRule.phrase;
            int length2 = str2.length();
            int indexOf = str.indexOf(str2);
            while (indexOf >= 0) {
                boolean z = true;
                boolean z2 = (indexOf == 0 || !isPhraseBoundaryChar(str.charAt(indexOf + (-1)))) ? UNK_ID : PAD_ID;
                int i2 = indexOf + length2;
                if (i2 != length && isPhraseBoundaryChar(str.charAt(i2))) {
                    z = PAD_ID;
                }
                if (z2 && z) {
                    return phraseRule.pred;
                }
                indexOf = str.indexOf(str2, indexOf + UNK_ID);
            }
        }
        return null;
    }

    private static String cleanContext(String str, boolean z) {
        char charAt;
        if (str == null || str.isEmpty()) {
            return "";
        }
        String replaceAll = RE_REMOVE_EXTRA.matcher(str).replaceAll("");
        Pattern pattern = RE_SPACES;
        String replaceAll2 = RE_DOUBLE_DASH.matcher(pattern.matcher(replaceAll).replaceAll(" ")).replaceAll(" - ");
        Pattern pattern2 = RE_REPEAT_PUNCT;
        String replaceAll3 = pattern2.matcher(replaceAll2).replaceAll("$1");
        Pattern pattern3 = RE_REPEAT_COMMA;
        String trim = pattern.matcher(RE_PUNCT_ADD_SPACE.matcher(pattern3.matcher(pattern2.matcher(RE_SPACE_BEFORE_PUNCT.matcher(pattern3.matcher(replaceAll3).replaceAll(",")).replaceAll("$1")).replaceAll("$1")).replaceAll(",")).replaceAll("$1 ")).replaceAll(" ").trim();
        if (z) {
            int i = PAD_ID;
            while (i < trim.length() && ((charAt = trim.charAt(i)) == ' ' || charAt == '.' || charAt == ',' || charAt == '!' || charAt == '?' || charAt == '-')) {
                i += UNK_ID;
            }
            String substring = trim.substring(i);
            if (substring.isEmpty()) {
                return substring;
            }
            return Character.toUpperCase(substring.charAt(PAD_ID)) + substring.substring(UNK_ID).toLowerCase(RU);
        }
        if (trim.isEmpty()) {
            return trim;
        }
        String str2 = trim.charAt(PAD_ID) + trim.substring(UNK_ID).toLowerCase(RU);
        char charAt2 = str2.charAt(str2.length() - UNK_ID);
        if (charAt2 == '.' || charAt2 == '!' || charAt2 == '?') {
            return str2;
        }
        return str2 + ".";
    }

    private int[] bertEncode(String str) {
        List<String> basicTokenize = basicTokenize(str);
        ArrayList arrayList = new ArrayList(basicTokenize.size() + 8);
        arrayList.add(Integer.valueOf(CLS_ID));
        for (int i = PAD_ID; i < basicTokenize.size(); i += UNK_ID) {
            String str2 = basicTokenize.get(i);
            if ("[HOMO]".equals(str2)) {
                arrayList.add(Integer.valueOf(HOMO_START_ID));
            } else if ("[/HOMO]".equals(str2)) {
                arrayList.add(Integer.valueOf(HOMO_END_ID));
            } else {
                wordpieceAppend(str2, arrayList);
            }
        }
        arrayList.add(Integer.valueOf(SEP_ID));
        int size = arrayList.size();
        int[] iArr = new int[size];
        for (int i2 = PAD_ID; i2 < size; i2 += UNK_ID) {
            iArr[i2] = arrayList.get(i2).intValue();
        }
        return iArr;
    }

    private static List<String> basicTokenize(String str) {
        StringBuilder sb = new StringBuilder(str.length());
        for (int i = PAD_ID; i < str.length(); i += UNK_ID) {
            char charAt = str.charAt(i);
            if (charAt != 0 && charAt != 65533) {
                if (charAt == ' ' || charAt == '\t' || charAt == '\n' || charAt == '\r' || Character.getType(charAt) == 12) {
                    sb.append(' ');
                } else {
                    int type = Character.getType(charAt);
                    if (type != 15 && type != 16 && type != 19 && type != 18 && type != 0) {
                        sb.append(charAt);
                    }
                }
            }
        }
        ArrayList arrayList = new ArrayList();
        String trim = sb.toString().trim();
        if (trim.isEmpty()) {
            return arrayList;
        }
        String[] split = trim.split("\\s+");
        int length = split.length;
        for (int i2 = PAD_ID; i2 < length; i2 += UNK_ID) {
            String str2 = split[i2];
            if ("[HOMO]".equals(str2) || "[/HOMO]".equals(str2)) {
                arrayList.add(str2);
            } else {
                StringBuilder sb2 = new StringBuilder();
                for (int i3 = PAD_ID; i3 < str2.length(); i3 += UNK_ID) {
                    char charAt2 = str2.charAt(i3);
                    if (isBertPunct(charAt2)) {
                        if (sb2.length() > 0) {
                            arrayList.add(sb2.toString());
                            sb2.setLength(PAD_ID);
                        }
                        arrayList.add(String.valueOf(charAt2));
                    } else {
                        sb2.append(charAt2);
                    }
                }
                if (sb2.length() > 0) {
                    arrayList.add(sb2.toString());
                }
            }
        }
        return arrayList;
    }

    private static boolean isBertPunct(char c) {
        int type;
        return (c >= '!' && c <= '/') || (c >= ':' && c <= '@') || ((c >= '[' && c <= '`') || ((c >= '{' && c <= '~') || (type = Character.getType(c)) == 23 || type == 20 || type == 21 || type == 22 || type == 29 || type == 30 || type == 24));
    }

    private void wordpieceAppend(String str, List<Integer> list) {
        String substring;
        int length = str.length();
        Integer valueOf = Integer.valueOf(UNK_ID);
        if (length > 100) {
            list.add(valueOf);
            return;
        }
        ArrayList arrayList = new ArrayList(4);
        int i = PAD_ID;
        while (i < length) {
            Integer num = null;
            int i2 = length;
            while (i < i2) {
                if (i > 0) {
                    substring = "##" + str.substring(i, i2);
                } else {
                    substring = str.substring(i, i2);
                }
                num = this.bertVocab.get(substring);
                if (num != null) {
                    break;
                } else {
                    i2--;
                }
            }
            if (num == null) {
                list.add(valueOf);
                return;
            } else {
                arrayList.add(num);
                i = i2;
            }
        }
        list.addAll(arrayList);
    }

    private String applyNgramAccentor(String str) throws OrtException {
        ArrayList arrayList;
        ArrayList arrayList2;
        ArrayList arrayList3;
        int i;
        int i2;
        float[] fArr;
        ArrayList arrayList4;
        float[] fArr2;
        int i3;
        int i4;
        OnnxTensor onnxTensor;
        OnnxTensor onnxTensor2;
        SileroStressEngine sileroStressEngine = this;
        ArrayList arrayList5 = new ArrayList();
        ArrayList arrayList6 = new ArrayList();
        ArrayList arrayList7 = new ArrayList();
        Matcher matcher = NGRAM_SPLIT_RE.matcher(str);
        ArrayList<String> arrayList8 = new ArrayList();
        int i5 = PAD_ID;
        while (matcher.find()) {
            arrayList8.add(str.substring(i5, matcher.start()));
            arrayList8.add(matcher.group(UNK_ID));
            i5 = matcher.end();
        }
        arrayList8.add(str.substring(i5));
        for (String str2 : arrayList8) {
            String[] split = str2.split("-", -1);
            if (split.length == UNK_ID) {
                String stripNonCyrillicLower = stripNonCyrillicLower(str2);
                arrayList5.add(str2);
                arrayList6.add(stripNonCyrillicLower);
                arrayList7.add(Boolean.valueOf(stripNonCyrillicLower.isEmpty() ^ UNK_ID));
            } else {
                int i6 = PAD_ID;
                while (i6 < split.length) {
                    String str3 = i6 < split.length - UNK_ID ? split[i6] + "-" : split[i6];
                    boolean z = (i6 < split.length - UNK_ID || !"то".equals(split[i6])) ? UNK_ID : false;
                    String stripNonCyrillicLower2 = stripNonCyrillicLower(str3);
                    arrayList5.add(str3);
                    arrayList6.add(stripNonCyrillicLower2);
                    arrayList7.add(Boolean.valueOf((stripNonCyrillicLower2.isEmpty() || !z) ? false : UNK_ID));
                    i6 += UNK_ID;
                }
            }
        }
        if (arrayList5.isEmpty()) {
            return str;
        }
        int size = arrayList5.size();
        int[] iArr = new int[size];
        float[] fArr3 = new float[size];
        int[] iArr2 = new int[size];
        float[] fArr4 = new float[size];
        ArrayList arrayList9 = new ArrayList();
        for (int i7 = PAD_ID; i7 < size; i7 += UNK_ID) {
            if (((Boolean) arrayList7.get(i7)).booleanValue()) {
                String lowerCase = ((String) arrayList5.get(i7)).toLowerCase(RU);
                String str4 = (String) arrayList6.get(i7);
                boolean z2 = lowerCase.indexOf(43) >= 0;
                boolean z3 = lowerCase.indexOf(1105) >= 0;
                if ((!z2 || !z3) && ((z2 || !z3) && sileroStressEngine.lookupException(str4) == -1)) {
                    arrayList9.add(Integer.valueOf(i7));
                }
            }
        }
        if (arrayList9.isEmpty()) {
            arrayList = arrayList5;
            arrayList2 = arrayList6;
            arrayList3 = arrayList7;
            i = size;
        } else {
            int size2 = arrayList9.size();
            long[] jArr = new long[size2];
            ArrayList arrayList10 = new ArrayList(size2 * 16);
            int i8 = PAD_ID;
            while (i8 < size2) {
                ArrayList arrayList11 = arrayList7;
                int i9 = size;
                jArr[i8] = arrayList10.size();
                String str5 = "<" + ((String) arrayList6.get(((Integer) arrayList9.get(i8)).intValue())) + ">";
                int length = str5.length();
                int size3 = arrayList10.size();
                ArrayList arrayList12 = arrayList6;
                int i10 = UNK_ID;
                while (i10 <= 4) {
                    ArrayList arrayList13 = arrayList5;
                    int i11 = PAD_ID;
                    while (i11 <= length - i10) {
                        int lookupNgram = sileroStressEngine.lookupNgram(str5.substring(i11, i11 + i10));
                        String str6 = str5;
                        int i12 = length;
                        if (lookupNgram >= 0) {
                            arrayList10.add(Long.valueOf(lookupNgram));
                        }
                        i11 += UNK_ID;
                        str5 = str6;
                        length = i12;
                    }
                    i10 += UNK_ID;
                    arrayList5 = arrayList13;
                }
                ArrayList arrayList14 = arrayList5;
                if (arrayList10.size() == size3) {
                    arrayList10.add(126521L);
                }
                i8 += UNK_ID;
                arrayList7 = arrayList11;
                size = i9;
                arrayList6 = arrayList12;
                arrayList5 = arrayList14;
            }
            arrayList = arrayList5;
            arrayList2 = arrayList6;
            arrayList3 = arrayList7;
            i = size;
            int size4 = arrayList10.size();
            long[] jArr2 = new long[size4];
            for (int i13 = PAD_ID; i13 < size4; i13 += UNK_ID) {
                jArr2[i13] = ((Long) arrayList10.get(i13)).longValue();
            }
            OrtSession.Result result = null;
            try {
                onnxTensor = OnnxTensor.createTensor(sileroStressEngine.env, LongBuffer.wrap(jArr2), new long[]{size4});
                try {
                    onnxTensor2 = OnnxTensor.createTensor(sileroStressEngine.env, LongBuffer.wrap(jArr), new long[]{size2});
                    try {
                        HashMap hashMap = new HashMap(4);
                        hashMap.put("ind", onnxTensor);
                        hashMap.put("offsets", onnxTensor2);
                        result = sileroStressEngine.ngramSession.run(hashMap);
                        FloatBuffer floatBuffer = ((OnnxTensor) result.get(PAD_ID)).getFloatBuffer();
                        FloatBuffer floatBuffer2 = ((OnnxTensor) result.get(UNK_ID)).getFloatBuffer();
                        for (int i14 = PAD_ID; i14 < size2; i14 += UNK_ID) {
                            int intValue = ((Integer) arrayList9.get(i14)).intValue();
                            iArr[intValue] = softmaxArgmax(floatBuffer, i14 * 10, 10, fArr3, intValue);
                            iArr2[intValue] = softmaxArgmax(floatBuffer2, i14 * 7, 7, fArr4, intValue);
                        }
                        if (result != null) {
                            result.close();
                        }
                        if (onnxTensor != null) {
                            onnxTensor.close();
                        }
                        if (onnxTensor2 != null) {
                            onnxTensor2.close();
                        }
                    } catch (Throwable th) {
                        th = th;
                        if (result != null) {
                            result.close();
                        }
                        if (onnxTensor != null) {
                            onnxTensor.close();
                        }
                        if (onnxTensor2 != null) {
                            onnxTensor2.close();
                        }
                        throw th;
                    }
                } catch (Throwable th2) {
                    th = th2;
                    onnxTensor2 = null;
                }
            } catch (Throwable th3) {
                th = th3;
                onnxTensor = null;
                onnxTensor2 = null;
            }
        }
        StringBuilder sb = new StringBuilder(str.length() + i);
        int i15 = i;
        int i16 = PAD_ID;
        while (i16 < i15) {
            ArrayList arrayList15 = arrayList;
            String str7 = (String) arrayList15.get(i16);
            ArrayList arrayList16 = arrayList3;
            if (!((Boolean) arrayList16.get(i16)).booleanValue()) {
                sb.append(str7);
                i2 = i15;
                arrayList = arrayList15;
                arrayList3 = arrayList16;
                fArr2 = fArr4;
                arrayList4 = arrayList2;
                fArr = fArr3;
            } else {
                String lowerCase2 = str7.toLowerCase(RU);
                ArrayList arrayList17 = arrayList2;
                String str8 = (String) arrayList17.get(i16);
                boolean z4 = lowerCase2.indexOf(43) >= 0;
                boolean z5 = lowerCase2.indexOf(1105) >= 0;
                if (z4 && z5) {
                    sb.append(str7);
                    i2 = i15;
                } else if (!z4 && z5) {
                    StringBuilder sb2 = new StringBuilder(str7);
                    int i17 = PAD_ID;
                    int i18 = PAD_ID;
                    while (i17 < lowerCase2.length()) {
                        int i19 = i15;
                        if (lowerCase2.charAt(i17) == 1105) {
                            sb2.insert(i17 + i18, '+');
                            i18 += UNK_ID;
                        }
                        i17 += UNK_ID;
                        i15 = i19;
                    }
                    i2 = i15;
                    sb.append((CharSequence) sb2);
                } else {
                    i2 = i15;
                    int lookupException = sileroStressEngine.lookupException(str8);
                    if (lookupException != -1) {
                        sb.append(accentuateException(str7, 65535 & lookupException, (lookupException >>> 16) - UNK_ID, z4));
                    } else {
                        ArrayList arrayList18 = new ArrayList();
                        ArrayList arrayList19 = new ArrayList();
                        int i20 = PAD_ID;
                        while (true) {
                            arrayList = arrayList15;
                            if (i20 >= lowerCase2.length()) {
                                break;
                            }
                            char charAt = lowerCase2.charAt(i20);
                            if (isVowel(charAt)) {
                                arrayList18.add(Integer.valueOf(i20));
                            }
                            if (charAt == 1077) {
                                arrayList19.add(Integer.valueOf(i20));
                            }
                            i20 += UNK_ID;
                            arrayList15 = arrayList;
                        }
                        int size5 = arrayList18.size();
                        if (size5 == 0) {
                            sb.append(str7);
                            arrayList3 = arrayList16;
                            fArr = fArr3;
                            arrayList4 = arrayList17;
                            fArr2 = fArr4;
                        } else {
                            boolean z6 = fArr3[i16] > 0.5f && !z4;
                            boolean z7 = fArr4[i16] > 0.5f;
                            ArrayList arrayList20 = new ArrayList();
                            if (z4) {
                                arrayList3 = arrayList16;
                                fArr = fArr3;
                                String[] split2 = lowerCase2.split("\\+", -1);
                                int length2 = split2.length;
                                arrayList4 = arrayList17;
                                int i21 = PAD_ID;
                                while (i21 < length2) {
                                    int i22 = length2;
                                    String str9 = split2[i21];
                                    String[] strArr = split2;
                                    float[] fArr5 = fArr4;
                                    int i23 = PAD_ID;
                                    for (int i24 = PAD_ID; i24 < str9.length(); i24 += UNK_ID) {
                                        if (isVowel(str9.charAt(i24))) {
                                            i23 += UNK_ID;
                                        }
                                    }
                                    arrayList20.add(Integer.valueOf(i23));
                                    i21 += UNK_ID;
                                    length2 = i22;
                                    split2 = strArr;
                                    fArr4 = fArr5;
                                }
                                fArr2 = fArr4;
                            } else {
                                arrayList3 = arrayList16;
                                fArr = fArr3;
                                arrayList4 = arrayList17;
                                fArr2 = fArr4;
                                arrayList20.add(Integer.valueOf(iArr[i16]));
                            }
                            ArrayList arrayList21 = new ArrayList();
                            Iterator it = arrayList20.iterator();
                            while (it.hasNext()) {
                                int intValue2 = ((Integer) it.next()).intValue();
                                if (intValue2 >= 0 && intValue2 < size5) {
                                    arrayList21.add((Integer) arrayList18.get(intValue2));
                                }
                            }
                            int i25 = iArr2[i16];
                            int intValue3 = (i25 <= 0 || (i4 = i25 + (-1)) >= arrayList19.size()) ? -1 : ((Integer) arrayList19.get(i4)).intValue();
                            char[] charArray = str7.toCharArray();
                            if (z7 && intValue3 >= 0 && arrayList21.contains(Integer.valueOf(intValue3)) && lowerCase2.charAt(intValue3) == 1077) {
                                charArray[intValue3] = Character.isLowerCase(charArray[intValue3]) ? (char) 1105 : (char) 1025;
                            }
                            String str10 = new String(charArray);
                            if (size5 == UNK_ID) {
                                arrayList21.clear();
                                i3 = PAD_ID;
                                arrayList21.add((Integer) arrayList18.get(PAD_ID));
                                z6 = UNK_ID;
                            } else {
                                i3 = PAD_ID;
                            }
                            if (!z4 && z6 && !arrayList21.isEmpty()) {
                                StringBuilder sb3 = new StringBuilder(str10);
                                for (int i26 = i3; i26 < arrayList21.size(); i26 += UNK_ID) {
                                    sb3.insert(((Integer) arrayList21.get(i26)).intValue() + i26, '+');
                                }
                                str10 = sb3.toString();
                            }
                            sb.append(str10);
                            i16 += UNK_ID;
                            sileroStressEngine = this;
                            i15 = i2;
                            fArr3 = fArr;
                            arrayList2 = arrayList4;
                            fArr4 = fArr2;
                        }
                    }
                }
                arrayList = arrayList15;
                arrayList3 = arrayList16;
                fArr = fArr3;
                arrayList4 = arrayList17;
                fArr2 = fArr4;
            }
            i16 += UNK_ID;
            sileroStressEngine = this;
            i15 = i2;
            fArr3 = fArr;
            arrayList2 = arrayList4;
            fArr4 = fArr2;
        }
        return sb.toString();
    }

    private static String accentuateException(String str, int i, int i2, boolean z) {
        if (z) {
            ArrayList arrayList = new ArrayList();
            StringBuilder sb = new StringBuilder(str.length());
            for (int i3 = PAD_ID; i3 < str.length(); i3 += UNK_ID) {
                char charAt = str.charAt(i3);
                if (charAt == '+') {
                    arrayList.add(Integer.valueOf(i3));
                } else {
                    sb.append(charAt);
                }
            }
            if (i2 >= 0 && i2 < sb.length() && arrayList.contains(Integer.valueOf(i2 + UNK_ID))) {
                sb.setCharAt(i2, Character.isLowerCase(sb.charAt(i2)) ? (char) 1105 : (char) 1025);
            }
            Iterator it = arrayList.iterator();
            while (it.hasNext()) {
                int intValue = ((Integer) it.next()).intValue();
                if (intValue >= 0 && intValue <= sb.length()) {
                    sb.insert(intValue, '+');
                }
            }
            return sb.toString();
        }
        StringBuilder sb2 = new StringBuilder(str);
        if (i2 >= 0 && i2 < sb2.length()) {
            sb2.setCharAt(i2, Character.isLowerCase(sb2.charAt(i2)) ? (char) 1105 : (char) 1025);
        }
        if (i >= 0 && i <= sb2.length()) {
            sb2.insert(i, '+');
        }
        return sb2.toString();
    }

    private static int softmaxArgmax(FloatBuffer floatBuffer, int i, int i2, float[] fArr, int i3) {
        double d = Double.NEGATIVE_INFINITY;
        int i4 = PAD_ID;
        int i5 = i4;
        while (i4 < i2) {
            double d2 = floatBuffer.get(i + i4);
            if (d2 > d) {
                i5 = i4;
                d = d2;
            }
            i4 += UNK_ID;
        }
        double d3 = 0.0d;
        for (int i6 = PAD_ID; i6 < i2; i6 += UNK_ID) {
            d3 += Math.exp(floatBuffer.get(i + i6) - d);
        }
        fArr[i3] = (float) (1.0d / d3);
        return i5;
    }

    private static String stripNonCyrillicLower(String str) {
        StringBuilder sb = new StringBuilder(str.length());
        for (int i = PAD_ID; i < str.length(); i += UNK_ID) {
            char charAt = str.charAt(i);
            if ((charAt >= 1072 && charAt <= 1103) || charAt == 1105) {
                sb.append(charAt);
            } else if (charAt >= 1040 && charAt <= 1071) {
                sb.append((char) (charAt + ' '));
            } else if (charAt == 1025) {
                sb.append((char) 1105);
            }
        }
        return sb.toString();
    }

    private void loadBertVocab(File file) throws IOException {
        HashMap hashMap = new HashMap(115000);
        BufferedReader openGzReader = openGzReader(file);
        int i = PAD_ID;
        while (true) {
            try {
                String readLine = openGzReader.readLine();
                if (readLine == null) {
                    break;
                }
                int i2 = i + UNK_ID;
                hashMap.put(readLine, Integer.valueOf(i));
                i = i2;
            } catch (Throwable th) {
                if (openGzReader != null) {
                    try {
                        openGzReader.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        }
        if (openGzReader != null) {
            openGzReader.close();
        }
        this.bertVocab = hashMap;
    }

    private void loadNgrams(File file) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream(1050000);
        int[] iArr = new int[128001];
        int i = 128000;
        int[] iArr2 = new int[128000];
        BufferedReader openGzReader = openGzReader(file);
        int i2 = PAD_ID;
        while (true) {
            try {
                String readLine = openGzReader.readLine();
                if (readLine == null) {
                    break;
                }
                int indexOf = readLine.indexOf(9);
                if (indexOf > 0) {
                    if (i2 >= i) {
                        i += i >> UNK_ID;
                        iArr = Arrays.copyOf(iArr, i + UNK_ID);
                        iArr2 = Arrays.copyOf(iArr2, i);
                    }
                    iArr[i2] = byteArrayOutputStream.size();
                    byte[] bytes = readLine.substring(PAD_ID, indexOf).getBytes(StandardCharsets.UTF_8);
                    byteArrayOutputStream.write(bytes, PAD_ID, bytes.length);
                    iArr2[i2] = Integer.parseInt(readLine.substring(indexOf + UNK_ID));
                    i2 += UNK_ID;
                }
            } catch (Throwable th) {
                if (openGzReader != null) {
                    try {
                        openGzReader.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        }
        if (openGzReader != null) {
            openGzReader.close();
        }
        iArr[i2] = byteArrayOutputStream.size();
        this.ngBlob = byteArrayOutputStream.toByteArray();
        this.ngOffsets = Arrays.copyOf(iArr, i2 + UNK_ID);
        this.ngIds = Arrays.copyOf(iArr2, i2);
        this.ngCount = i2;
    }

    private void loadExceptions(File file) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream(360000);
        int[] iArr = new int[21001];
        int i = 21000;
        int[] iArr2 = new int[21000];
        BufferedReader openGzReader = openGzReader(file);
        int i2 = PAD_ID;
        while (true) {
            try {
                String readLine = openGzReader.readLine();
                if (readLine == null) {
                    break;
                }
                int indexOf = readLine.indexOf(9);
                int indexOf2 = indexOf > 0 ? readLine.indexOf(9, indexOf + UNK_ID) : -1;
                if (indexOf2 > indexOf) {
                    if (i2 >= i) {
                        i += i >> UNK_ID;
                        iArr = Arrays.copyOf(iArr, i + UNK_ID);
                        iArr2 = Arrays.copyOf(iArr2, i);
                    }
                    iArr[i2] = byteArrayOutputStream.size();
                    byte[] bytes = readLine.substring(PAD_ID, indexOf).getBytes(StandardCharsets.UTF_8);
                    byteArrayOutputStream.write(bytes, PAD_ID, bytes.length);
                    iArr2[i2] = ((Integer.parseInt(readLine.substring(indexOf2 + UNK_ID)) + UNK_ID) << 16) | (65535 & Integer.parseInt(readLine.substring(indexOf + UNK_ID, indexOf2)));
                    i2 += UNK_ID;
                }
            } catch (Throwable th) {
                if (openGzReader != null) {
                    try {
                        openGzReader.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        }
        if (openGzReader != null) {
            openGzReader.close();
        }
        iArr[i2] = byteArrayOutputStream.size();
        this.excBlob = byteArrayOutputStream.toByteArray();
        this.excOffsets = Arrays.copyOf(iArr, i2 + UNK_ID);
        this.excPacked = Arrays.copyOf(iArr2, i2);
        this.excCount = i2;
    }

    private void loadHomodict(File file) throws IOException {
        HashMap hashMap = new HashMap(4096);
        BufferedReader openGzReader = openGzReader(file);
        while (true) {
            try {
                String readLine = openGzReader.readLine();
                if (readLine == null) {
                    break;
                }
                int indexOf = readLine.indexOf(9);
                int indexOf2 = indexOf > 0 ? readLine.indexOf(9, indexOf + UNK_ID) : -1;
                if (indexOf2 > indexOf) {
                    hashMap.put(readLine.substring(PAD_ID, indexOf), new String[]{readLine.substring(indexOf + UNK_ID, indexOf2), readLine.substring(indexOf2 + UNK_ID)});
                }
            } catch (Throwable th) {
                if (openGzReader != null) {
                    try {
                        openGzReader.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        }
        if (openGzReader != null) {
            openGzReader.close();
        }
        this.homodict = hashMap;
    }

    private void loadPhrases(File file) throws IOException {
        HashMap hashMap = new HashMap(2048);
        BufferedReader openGzReader = openGzReader(file);
        while (true) {
            try {
                String readLine = openGzReader.readLine();
                if (readLine == null) {
                    break;
                }
                int indexOf = readLine.indexOf(9);
                int indexOf2 = indexOf > 0 ? readLine.indexOf(9, indexOf + UNK_ID) : -1;
                if (indexOf2 > indexOf) {
                    String substring = readLine.substring(PAD_ID, indexOf);
                    String intern = readLine.substring(indexOf + UNK_ID, indexOf2).intern();
                    String substring2 = readLine.substring(indexOf2 + UNK_ID);
                    List list = (List) hashMap.get(substring);
                    if (list == null) {
                        list = new ArrayList(8);
                        hashMap.put(substring, list);
                    }
                    list.add(new PhraseRule(intern, substring2));
                }
            } catch (Throwable th) {
                if (openGzReader != null) {
                    try {
                        openGzReader.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        }
        if (openGzReader != null) {
            openGzReader.close();
        }
        this.phrases = hashMap;
    }

    private int lookupNgram(String str) {
        return binarySearchFlat(this.ngBlob, this.ngOffsets, this.ngIds, this.ngCount, str, -1);
    }

    private int lookupException(String str) {
        return binarySearchFlat(this.excBlob, this.excOffsets, this.excPacked, this.excCount, str, -1);
    }

    private static int binarySearchFlat(byte[] bArr, int[] iArr, int[] iArr2, int i, String str, int i2) {
        int i3;
        if (i == 0) {
            return i2;
        }
        byte[] bytes = str.getBytes(StandardCharsets.UTF_8);
        int length = bytes.length;
        int i4 = i - 1;
        int i5 = PAD_ID;
        while (i5 <= i4) {
            int i6 = (i5 + i4) >>> UNK_ID;
            int i7 = iArr[i6];
            int i8 = i6 + UNK_ID;
            int i9 = iArr[i8] - i7;
            int i10 = i9 < length ? i9 : length;
            int i11 = PAD_ID;
            while (true) {
                if (i11 >= i10) {
                    i3 = PAD_ID;
                    break;
                }
                int i12 = bArr[i7 + i11] & 255;
                int i13 = bytes[i11] & 255;
                if (i12 != i13) {
                    i3 = i12 - i13;
                    break;
                }
                i11 += UNK_ID;
            }
            if (i3 == 0) {
                i3 = i9 - length;
            }
            if (i3 < 0) {
                i5 = i8;
            } else {
                if (i3 <= 0) {
                    return iArr2[i6];
                }
                i4 = i6 - 1;
            }
        }
        return i2;
    }

    private static BufferedReader openGzReader(File file) throws IOException {
        return new BufferedReader(new InputStreamReader(new GZIPInputStream(new BufferedInputStream(new FileInputStream(file), 32768), 32768), StandardCharsets.UTF_8), 32768);
    }
}
