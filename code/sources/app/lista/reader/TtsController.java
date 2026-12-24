package app.lista.reader;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.PlaybackParams;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import app.lista.reader.DialogueSegmenter;
import app.lista.reader.OfflineTtsBackend;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class TtsController {
    private AudioTrack activeTrack;
    private final AudioManager audioManager;
    private final Context context;
    private volatile String engineMode;
    private AudioFocusRequest focusRequest;
    private final Listener listener;
    private final OfflineTtsBackend offlineBackend;
    private volatile float pitch;
    private volatile boolean roleMode;
    private TextToSpeech sysTts;
    private volatile String voiceId;
    private boolean sysInitialized = false;
    private boolean sysInitFailed = false;
    private boolean sysInitializing = false;
    private Runnable sysPendingStart = null;
    private final ExecutorService playExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService synthExecutor = Executors.newSingleThreadExecutor();
    private final Object trackLock = new Object();
    private int activeTrackRate = 0;
    private final List<String> paragraphs = new ArrayList();
    private final AtomicInteger sessionToken = new AtomicInteger(0);
    private volatile boolean playing = false;
    private volatile boolean paused = false;
    private volatile boolean sampleMode = false;
    private volatile int currentIndex = 0;
    private volatile String currentSpeaker = "";
    private volatile float rate = 1.0f;
    private volatile String langTag = "ru";
    private volatile boolean offlineBroken = false;
    private final ListaDb diagDb;
    private String lastDiagState = "";
    private volatile boolean writeLogged = false;
    private volatile boolean consumeLogged = false;
    private final AudioManager.OnAudioFocusChangeListener focusListener = new AudioManager.OnAudioFocusChangeListener() { // from class: app.lista.reader.TtsController.1
        @Override // android.media.AudioManager.OnAudioFocusChangeListener
        public void onAudioFocusChange(int i) {
            if ((i == -1 || i == -2) && TtsController.this.playing) {
                TtsController.this.pause();
            }
        }
    };

    public interface Listener {
        void onTtsEvent(JSONObject jSONObject);
    }

    static /* synthetic */ int access$1308(TtsController ttsController) {
        int i = ttsController.currentIndex;
        ttsController.currentIndex = i + 1;
        return i;
    }

    private static final class QueuedAudio {
        static final QueuedAudio END = new QueuedAudio();
        final boolean isEnd;
        final int paraIndex;
        final float pitchMul;
        final int sampleRate;
        final short[] samples;
        final String speakerLabel;

        QueuedAudio(int i, String str, short[] sArr, int i2, float f) {
            this.isEnd = false;
            this.paraIndex = i;
            this.speakerLabel = str;
            this.samples = sArr;
            this.sampleRate = i2;
            this.pitchMul = f;
        }

        private QueuedAudio() {
            this.isEnd = true;
            this.paraIndex = -1;
            this.speakerLabel = "";
            this.samples = null;
            this.sampleRate = 22050;
            this.pitchMul = 1.0f;
        }
    }

    public TtsController(Context context, ListaDb listaDb, Listener listener) {
        String str = null;
        this.engineMode = "builtin";
        this.voiceId = "";
        this.roleMode = false;
        this.pitch = 1.0f;
        Context applicationContext = context.getApplicationContext();
        this.context = applicationContext;
        this.listener = listener;
        this.diagDb = listaDb;
        TtsDiag.attach(listaDb);
        this.audioManager = (AudioManager) applicationContext.getSystemService("audio");
        OfflineTtsBackend detectOfflineBackend = detectOfflineBackend(applicationContext);
        this.offlineBackend = detectOfflineBackend;
        if (detectOfflineBackend != null) {
            List<OfflineTtsBackend.VoiceOption> voices = detectOfflineBackend.getVoices();
            this.voiceId = voices.isEmpty() ? "" : voices.get(0).id;
            this.engineMode = "builtin";
        } else {
            this.engineMode = "system";
        }
        if (listaDb != null) {
            String setting = listaDb.getSetting("rTtsEngine", "");
            if ("system".equals(setting) || ("builtin".equals(setting) && detectOfflineBackend != null)) {
                this.engineMode = setting;
            }
            String setting2 = listaDb.getSetting("rTtsVoice", "");
            if (detectOfflineBackend != null && hasVoiceId("xenia")) {
                if ("olga".equals(setting2) || "irina".equals(setting2)) {
                    str = "xenia";
                } else if ("tatiana".equals(setting2)) {
                    str = "baya";
                } else if ("sergei".equals(setting2) || "dmitri".equals(setting2)) {
                    str = "eugene";
                } else if ("alexei".equals(setting2)) {
                    str = "aidar";
                }
                if (str != null && hasVoiceId(str)) {
                    listaDb.setSetting("rTtsVoice", str);
                    setting2 = str;
                }
            } else if ("irina".equals(setting2) && detectOfflineBackend != null && hasVoiceId("olga")) {
                listaDb.setSetting("rTtsVoice", "olga");
                setting2 = "olga";
            }
            if (detectOfflineBackend != null && hasVoiceId(setting2)) {
                this.voiceId = setting2;
            }
            String setting3 = listaDb.getSetting("rTtsRoleMode", "");
            if ("true".equals(setting3) || "1".equals(setting3)) {
                this.roleMode = true;
            }
            String setting4 = listaDb.getSetting("rTtsPitch", "");
            if (setting4.isEmpty()) {
                return;
            }
            try {
                this.pitch = clamp(Float.parseFloat(setting4), 0.7f, 1.4f);
            } catch (Exception unused) {
            }
        }
    }

    private static OfflineTtsBackend detectOfflineBackend(Context context) {
        try {
            SileroNeuralBackend sileroNeuralBackend = new SileroNeuralBackend(context);
            if (sileroNeuralBackend.isAvailable()) {
                return sileroNeuralBackend;
            }
        } catch (Throwable unused) {
        }
        try {
            SherpaNeuralBackend sherpaNeuralBackend = new SherpaNeuralBackend(context);
            if (sherpaNeuralBackend.isAvailable()) {
                return sherpaNeuralBackend;
            }
        } catch (Throwable unused2) {
        }
        try {
            RhVoiceBackend rhVoiceBackend = new RhVoiceBackend(context);
            if (rhVoiceBackend.isAvailable()) {
                return rhVoiceBackend;
            }
            return null;
        } catch (Throwable unused3) {
            return null;
        }
    }

    private boolean hasVoiceId(String str) {
        if (this.offlineBackend != null && str != null && !str.isEmpty()) {
            Iterator<OfflineTtsBackend.VoiceOption> it = this.offlineBackend.getVoices().iterator();
            while (it.hasNext()) {
                if (it.next().id.equals(str)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean shouldUseOffline() {
        return (this.offlineBackend == null || this.offlineBroken || "system".equals(this.engineMode)) ? false : true;
    }

    /* JADX WARN: Removed duplicated region for block: B:32:0x007a  */
    /* JADX WARN: Removed duplicated region for block: B:35:0x008d A[Catch: Exception -> 0x010b, all -> 0x010d, TryCatch #0 {Exception -> 0x010b, blocks: (B:5:0x0006, B:7:0x000c, B:10:0x0013, B:12:0x001c, B:13:0x0025, B:15:0x002c, B:16:0x0035, B:18:0x003c, B:19:0x0045, B:21:0x004c, B:25:0x0058, B:27:0x0060, B:30:0x006f, B:33:0x007f, B:35:0x008d, B:36:0x0098, B:39:0x00a3, B:42:0x00b1, B:44:0x00cb, B:45:0x00d5, B:47:0x00db, B:49:0x0106), top: B:4:0x0006 }] */
    /* JADX WARN: Removed duplicated region for block: B:44:0x00cb A[Catch: Exception -> 0x010b, all -> 0x010d, TryCatch #0 {Exception -> 0x010b, blocks: (B:5:0x0006, B:7:0x000c, B:10:0x0013, B:12:0x001c, B:13:0x0025, B:15:0x002c, B:16:0x0035, B:18:0x003c, B:19:0x0045, B:21:0x004c, B:25:0x0058, B:27:0x0060, B:30:0x006f, B:33:0x007f, B:35:0x008d, B:36:0x0098, B:39:0x00a3, B:42:0x00b1, B:44:0x00cb, B:45:0x00d5, B:47:0x00db, B:49:0x0106), top: B:4:0x0006 }] */
    /* JADX WARN: Removed duplicated region for block: B:55:0x0096  */
    /* JADX WARN: Removed duplicated region for block: B:56:0x007d  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public synchronized JSONObject getInfoJson() {
        JSONObject info = new JSONObject();
        boolean hasOffline = this.offlineBackend != null && !this.offlineBroken;
        boolean supportsRoles = hasOffline && this.offlineBackend.getVoices().size() >= 2;
        try {
            info.put("hasBuiltin", hasOffline);
            info.put("engineId", hasOffline ? this.offlineBackend.getEngineId() : "system");
            info.put("engineTitle", hasOffline ? this.offlineBackend.getEngineTitle() : "Системный синтез речи Android");
            info.put("licenseNote", hasOffline ? this.offlineBackend.getLicenseNote() : "");
            info.put("supportsPitch", !hasOffline || this.offlineBackend.supportsPitchControl());
            info.put("supportsRoles", supportsRoles);
            info.put("engineMode", shouldUseOffline() ? "builtin" : "system");
            info.put("voiceId", this.voiceId);
            info.put("voiceLabel", hasOffline ? this.offlineBackend.getVoiceLabel(this.voiceId) : "Системный");
            info.put("roleMode", this.roleMode && supportsRoles);
            info.put("pitch", this.pitch);
            info.put("rate", this.rate);
            JSONArray voices = new JSONArray();
            if (hasOffline) {
                for (OfflineTtsBackend.VoiceOption voice : this.offlineBackend.getVoices()) {
                    JSONObject item = new JSONObject();
                    item.put("id", voice.id);
                    item.put("label", voice.label);
                    item.put("gender", voice.gender);
                    item.put("subtitle", voice.subtitle);
                    voices.put(item);
                }
            }
            info.put("voices", voices);
        } catch (Exception ignored) {
        }
        return info;
    }

    public synchronized JSONObject configureVoice(String str, String str2, Boolean bool, Float f) {
        String str3;
        boolean z = false;
        boolean z2 = true;
        if (str != null) {
            try {
                if (!str.isEmpty()) {
                    if (!"system".equals(str) && this.offlineBackend != null && !this.offlineBroken) {
                        str3 = "builtin";
                        if (!str3.equals(this.engineMode)) {
                            this.engineMode = str3;
                            z = true;
                        }
                    }
                    str3 = "system";
                    if (!str3.equals(this.engineMode)) {
                    }
                }
            } catch (Throwable th) {
                throw th;
            }
        }
        if (str2 != null && hasVoiceId(str2) && !str2.equals(this.voiceId)) {
            this.voiceId = str2;
            z = true;
        }
        if (bool != null && bool.booleanValue() != this.roleMode) {
            this.roleMode = bool.booleanValue();
            z = true;
        }
        if (f != null) {
            float clamp = clamp(f.floatValue(), 0.7f, 1.4f);
            if (Math.abs(clamp - this.pitch) > 0.005f) {
                this.pitch = clamp;
                if (z2 && this.playing && !this.sampleMode) {
                    restartCurrentLocked();
                }
            }
        }
        z2 = z;
        if (z2) {
            restartCurrentLocked();
        }
        return getInfoJson();
    }

    public synchronized void speakSample() {
        stopInternal(false, false);
        JSONArray jSONArray = new JSONArray();
        if (shouldUseOffline() && this.roleMode && this.offlineBackend.getVoices().size() >= 2) {
            String voiceIdForRole = this.offlineBackend.getVoiceIdForRole(DialogueSegmenter.ROLE_FEMALE, this.voiceId);
            String voiceIdForRole2 = this.offlineBackend.getVoiceIdForRole(DialogueSegmenter.ROLE_MALE, this.voiceId);
            String voiceLabel = this.offlineBackend.getVoiceLabel(voiceIdForRole);
            String voiceLabel2 = this.offlineBackend.getVoiceLabel(voiceIdForRole2);
            jSONArray.put("— Добро пожаловать в Листу! — улыбнулась " + voiceLabel + ". — Теперь книги можно слушать без интернета.");
            jSONArray.put("— А в диалогах голоса переключаются автоматически, — ответил " + voiceLabel2 + ".");
        } else {
            jSONArray.put("Добро пожаловать в Листу! Встроенный диктор работает полностью офлайн, без подключения к интернету.");
        }
        this.sampleMode = true;
        startInternal(jSONArray, 0, "ru", this.rate, this.pitch);
    }

    public synchronized void start(JSONArray jSONArray, int i, String str, float f, float f2) {
        TtsDiag.log("info", "tts_start", "n=" + jSONArray.length() + " lang=" + str + " rate=" + f + " pitch=" + f2 + " mode=" + this.engineMode + " broken=" + this.offlineBroken);
        this.sampleMode = false;
        startInternal(jSONArray, i, str, f, f2);
    }

    private void startInternal(JSONArray jSONArray, int i, String str, float f, float f2) {
        this.paragraphs.clear();
        if (jSONArray != null) {
            for (int i2 = 0; i2 < jSONArray.length(); i2++) {
                this.paragraphs.add(DialogueSegmenter.normalizeText(jSONArray.optString(i2, "")));
            }
        }
        this.langTag = (str == null || str.trim().isEmpty()) ? "ru" : str.trim();
        this.rate = clamp(f, 0.5f, 2.5f);
        if (f2 > 0.0f && Math.abs(f2 - 1.0f) > 0.005f) {
            this.pitch = clamp(f2, 0.7f, 1.4f);
        }
        this.currentIndex = Math.max(0, Math.min(i, Math.max(0, this.paragraphs.size() - 1)));
        if (this.paragraphs.isEmpty()) {
            emitError("На этой странице нет текста для озвучки.");
            return;
        }
        skipEmptyForwardLocked();
        if (this.currentIndex >= this.paragraphs.size()) {
            this.playing = false;
            abandonFocus();
            emitState("chapter_done", this.paragraphs.size(), "", "");
        } else if (shouldUseOffline()) {
            startOfflineLocked();
        } else {
            startSystemLocked();
        }
    }

    public synchronized void pause() {
        if (this.playing) {
            this.playing = false;
            this.paused = true;
            this.sessionToken.incrementAndGet();
            stopActiveTrackImmediate();
            TextToSpeech textToSpeech = this.sysTts;
            if (textToSpeech != null && this.sysInitialized) {
                try {
                    textToSpeech.stop();
                } catch (Exception unused) {
                }
            }
            abandonFocus();
            emitState("paused", this.currentIndex, "", "");
        }
    }

    public synchronized void resume() {
        if (!this.playing && !this.paragraphs.isEmpty()) {
            if (this.currentIndex >= this.paragraphs.size()) {
                this.currentIndex = 0;
            }
            if (shouldUseOffline()) {
                startOfflineLocked();
            } else {
                startSystemLocked();
            }
        }
    }

    public synchronized void stop() {
        stopInternal(true, true);
    }

    private void stopInternal(boolean z, boolean z2) {
        OfflineTtsBackend offlineTtsBackend;
        this.playing = false;
        this.paused = false;
        this.sampleMode = false;
        this.currentSpeaker = "";
        this.sessionToken.incrementAndGet();
        this.sysPendingStart = null;
        stopActiveTrackImmediate();
        TextToSpeech textToSpeech = this.sysTts;
        if (textToSpeech != null && this.sysInitialized) {
            try {
                textToSpeech.stop();
            } catch (Exception unused) {
            }
        }
        abandonFocus();
        if (z2 && (offlineTtsBackend = this.offlineBackend) != null && offlineTtsBackend.prefersLookahead()) {
            this.synthExecutor.execute(new Runnable() { // from class: app.lista.reader.TtsController.2
                @Override // java.lang.Runnable
                public void run() {
                    if (TtsController.this.playing || TtsController.this.paused) {
                        return;
                    }
                    TtsController.this.offlineBackend.releaseModels();
                }
            });
        }
        if (z) {
            emitState("stopped", this.currentIndex, "", "");
        }
    }

    public synchronized void jump(int i) {
        if (this.paragraphs.isEmpty()) {
            return;
        }
        this.currentIndex = Math.max(0, Math.min(i, this.paragraphs.size() - 1));
        if (this.playing) {
            restartCurrentLocked();
        } else {
            emitState(this.paused ? "paused" : "stopped", this.currentIndex, "", "");
        }
    }

    public synchronized void setSpeedAndPitch(float f, float f2) {
        this.rate = clamp(f, 0.5f, 2.5f);
        if (f2 > 0.0f && Math.abs(f2 - 1.0f) > 0.005f) {
            this.pitch = clamp(f2, 0.7f, 1.4f);
        }
        if (this.playing) {
            restartCurrentLocked();
        }
    }

    private void restartCurrentLocked() {
        this.sessionToken.incrementAndGet();
        stopActiveTrackImmediate();
        TextToSpeech textToSpeech = this.sysTts;
        if (textToSpeech != null && this.sysInitialized) {
            try {
                textToSpeech.stop();
            } catch (Exception unused) {
            }
        }
        if (shouldUseOffline()) {
            startOfflineLocked();
        } else {
            startSystemLocked();
        }
    }

    private void startOfflineLocked() {
        TtsDiag.log("info", "tts_offline_enter", "token=" + this.sessionToken.get() + " voice=" + this.voiceId + " paras=" + this.paragraphs.size());
        final int incrementAndGet = this.sessionToken.incrementAndGet();
        final ArrayList arrayList = new ArrayList(this.paragraphs);
        final int i = this.currentIndex;
        final String str = this.voiceId;
        final boolean z = this.roleMode && this.offlineBackend.getVoices().size() >= 2;
        final float f = this.rate;
        final float f2 = this.offlineBackend.supportsPitchControl() ? this.pitch : 1.0f;
        final boolean z2 = this.sampleMode;
        requestFocus();
        this.playing = true;
        this.paused = false;
        final OfflineTtsBackend.CancelCheck cancelCheck = new OfflineTtsBackend.CancelCheck() { // from class: app.lista.reader.TtsController.3
            @Override // app.lista.reader.OfflineTtsBackend.CancelCheck
            public boolean isCancelled() {
                return (TtsController.this.sessionToken.get() == incrementAndGet && TtsController.this.playing) ? false : true;
            }
        };
        this.playExecutor.execute(new Runnable() { // from class: app.lista.reader.TtsController.4
            @Override // java.lang.Runnable
            public void run() {
                String str2;
                try {
                    if (cancelCheck.isCancelled()) {
                        return;
                    }
                    TtsController.this.offlineBackend.prepareVoice(str, z, new OfflineTtsBackend.StatusCallback() { // from class: app.lista.reader.TtsController.4.1
                        @Override // app.lista.reader.OfflineTtsBackend.StatusCallback
                        public void onStatus(String str3) {
                            if (cancelCheck.isCancelled()) {
                                return;
                            }
                            TtsController.this.emitState("loading", i, "", str3);
                        }
                    });
                    if (cancelCheck.isCancelled()) {
                        return;
                    }
                    if (TtsController.this.offlineBackend.prefersLookahead()) {
                        TtsController.this.runNeuralLookaheadLoop(incrementAndGet, arrayList, i, str, z, f, cancelCheck);
                    } else {
                        TtsController.this.runStreamingLoop(incrementAndGet, arrayList, i, str, z, f, f2, cancelCheck);
                    }
                    if (cancelCheck.isCancelled()) {
                        return;
                    }
                    synchronized (TtsController.this) {
                        if (TtsController.this.sessionToken.get() == incrementAndGet && TtsController.this.playing) {
                            TtsController.this.playing = false;
                            TtsController.this.paused = false;
                            TtsController.this.sampleMode = false;
                            TtsController.this.currentSpeaker = "";
                            TtsController.this.abandonFocus();
                            TtsController.this.emitState(z2 ? "stopped" : "chapter_done", arrayList.size(), "", "");
                        }
                    }
                } catch (UnsatisfiedLinkError unused) {
                    TtsController.this.handleOfflineFailure(incrementAndGet, "Встроенный диктор несовместим с архитектурой CPU — переключаюсь на системный TTS.", true);
                } catch (Throwable th) {
                    if (cancelCheck.isCancelled()) {
                        return;
                    }
                    String message = th.getMessage();
                    TtsController ttsController = TtsController.this;
                    int i2 = incrementAndGet;
                    StringBuilder sb = new StringBuilder();
                    sb.append("Ошибка встроенного диктора");
                    if (message == null || message.isEmpty()) {
                        str2 = ".";
                    } else {
                        str2 = ": " + message;
                    }
                    sb.append(str2);
                    StackTraceElement[] frames = th.getStackTrace();
                    if (frames.length > 0) {
                        String cls = frames[0].getClassName();
                        int dot = cls.lastIndexOf('.');
                        sb.append(" [").append(dot >= 0 ? cls.substring(dot + 1) : cls)
                          .append('.').append(frames[0].getMethodName())
                          .append(':').append(frames[0].getLineNumber()).append(']');
                    }
                    TtsDiag.log("error", "tts_fail_stack", stackString(th));
                    ttsController.handleOfflineFailure(i2, sb.toString(), false);
                }
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void runStreamingLoop(int i, List<String> list, int i2, String str, boolean z, float f, float f2, final OfflineTtsBackend.CancelCheck cancelCheck) throws Exception {
        DialogueSegmenter dialogueSegmenter;
        List<DialogueSegmenter.Segment> list2;
        List<String> list3 = list;
        String str2 = str;
        DialogueSegmenter dialogueSegmenter2 = new DialogueSegmenter();
        String genderOf = genderOf(str2);
        dialogueSegmenter2.prepareChapter(list3, z, genderOf);
        int maxChunkLength = this.offlineBackend.getMaxChunkLength();
        int i3 = i2;
        while (i3 < list.size()) {
            if (cancelCheck.isCancelled()) {
                return;
            }
            String str3 = list3.get(i3);
            if (DialogueSegmenter.isSpeakable(str3)) {
                this.currentIndex = i3;
                List<DialogueSegmenter.Segment> segmentAt = dialogueSegmenter2.segmentAt(i3, str3, z, genderOf, maxChunkLength);
                int i4 = 0;
                while (i4 < segmentAt.size()) {
                    if (cancelCheck.isCancelled()) {
                        return;
                    }
                    DialogueSegmenter.Segment segment = segmentAt.get(i4);
                    String voiceForRole = voiceForRole(segment.role, str2);
                    this.currentSpeaker = this.offlineBackend.getVoiceLabel(voiceForRole);
                    emitState("playing", i3, "", "");
                    DialogueSegmenter dialogueSegmenter3 = dialogueSegmenter2;
                    int i5 = i4;
                    List<DialogueSegmenter.Segment> list4 = segmentAt;
                    this.offlineBackend.synthesizeStream(segment.text, voiceForRole, clamp(segment.rateMul * f, 0.5f, 2.5f), clamp(segment.pitchMul * f2, 0.55f, 1.7f), cancelCheck, new OfflineTtsBackend.StreamSink() { // from class: app.lista.reader.TtsController.5
                        @Override // app.lista.reader.OfflineTtsBackend.StreamSink
                        public boolean onPcm(short[] sArr, int i6, int i7) {
                            if (cancelCheck.isCancelled()) {
                                return false;
                            }
                            return TtsController.this.writePcmToTrack(sArr, i6, i7, 1.0f, cancelCheck);
                        }
                    });
                    if (cancelCheck.isCancelled()) {
                        return;
                    }
                    i4 = i5 + 1;
                    if (i4 < list4.size()) {
                        list2 = list4;
                        if (!segment.role.equals(list2.get(i4).role)) {
                            int i6 = this.activeTrackRate;
                            if (i6 <= 0) {
                                i6 = 24000;
                            }
                            writeSilence(110, i6, cancelCheck);
                        }
                    } else {
                        list2 = list4;
                    }
                    dialogueSegmenter2 = dialogueSegmenter3;
                    segmentAt = list2;
                    str2 = str;
                }
                dialogueSegmenter = dialogueSegmenter2;
                if (!cancelCheck.isCancelled() && i3 + 1 < list.size()) {
                    int i7 = this.activeTrackRate;
                    if (i7 <= 0) {
                        i7 = 24000;
                    }
                    writeSilence(220, i7, cancelCheck);
                }
            } else {
                dialogueSegmenter = dialogueSegmenter2;
            }
            i3++;
            dialogueSegmenter2 = dialogueSegmenter;
            list3 = list;
            str2 = str;
        }
        drainActiveTrack(cancelCheck);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void runNeuralLookaheadLoop(int i, final List<String> list, final int i2, final String str, final boolean z, final float f, final OfflineTtsBackend.CancelCheck cancelCheck) throws Exception {
        TtsController ttsController;
        OfflineTtsBackend.CancelCheck cancelCheck2;
        final ArrayBlockingQueue arrayBlockingQueue = new ArrayBlockingQueue(2);
        final Throwable[] thArr = new Throwable[1];
        final String genderOf = genderOf(str);
        final int maxChunkLength = this.offlineBackend.getMaxChunkLength();
        emitState("loading", i2, "", "Синтез первой фразы…");
        this.synthExecutor.execute(new Runnable() { // from class: app.lista.reader.TtsController.6
            /* JADX DEBUG: Another duplicated slice has different insns count: {[IGET, INVOKE]}, finally: {[IGET, INVOKE, IF] complete} */
            /* JADX DEBUG: Don't trust debug lines info. Repeating lines: [577=7, 575=7] */
            @Override // java.lang.Runnable
            public void run() {
                boolean z2;

                try {
                    try {
                        DialogueSegmenter dialogueSegmenter = new DialogueSegmenter();
                        dialogueSegmenter.prepareChapter(list, z, genderOf);
                        boolean z3 = false;
                        for (int i3 = i2; i3 < list.size(); i3++) {
                            if (cancelCheck.isCancelled()) {
                                while (!cancelCheck.isCancelled()) {
                                    try {
                                        if (arrayBlockingQueue.offer(QueuedAudio.END, 120L, TimeUnit.MILLISECONDS)) {
                                            return;
                                        }
                                    } catch (InterruptedException unused) {
                                        return;
                                    }
                                }
                                return;
                            }
                            String str2 = (String) list.get(i3);
                            if (DialogueSegmenter.isSpeakable(str2)) {
                                for (DialogueSegmenter.Segment segment : dialogueSegmenter.segmentAt(i3, str2, z, genderOf, maxChunkLength)) {
                                    if (cancelCheck.isCancelled()) {
                                        while (!cancelCheck.isCancelled()) {
                                            try {
                                                if (arrayBlockingQueue.offer(QueuedAudio.END, 120L, TimeUnit.MILLISECONDS)) {
                                                    return;
                                                }
                                            } catch (InterruptedException unused2) {
                                                return;
                                            }
                                        }
                                        return;
                                    }
                                    String voiceForRole = TtsController.this.voiceForRole(segment.role, str);
                                    if (!z || voiceForRole.equals(str) || z3) {
                                        z2 = z3;
                                    } else {
                                        TtsController.this.offlineBackend.prepareVoice(voiceForRole, true, new OfflineTtsBackend.StatusCallback() { // from class: app.lista.reader.TtsController.6.1
                                            @Override // app.lista.reader.OfflineTtsBackend.StatusCallback
                                            public void onStatus(String str3) {
                                                if (cancelCheck.isCancelled() || !arrayBlockingQueue.isEmpty()) {
                                                    return;
                                                }
                                                TtsController.this.emitState("loading", TtsController.this.currentIndex, "", str3);
                                            }
                                        });
                                        if (cancelCheck.isCancelled()) {
                                            while (!cancelCheck.isCancelled()) {
                                                try {
                                                    if (arrayBlockingQueue.offer(QueuedAudio.END, 120L, TimeUnit.MILLISECONDS)) {
                                                        return;
                                                    }
                                                } catch (InterruptedException unused3) {
                                                    return;
                                                }
                                            }
                                            return;
                                        }
                                        z2 = true;
                                    }
                                    OfflineTtsBackend.PcmChunk synthesizeBuffer = TtsController.this.offlineBackend.synthesizeBuffer(segment.text, voiceForRole, TtsController.clamp(f * segment.rateMul, 0.55f, 2.2f), cancelCheck);
                                    if (cancelCheck.isCancelled()) {
                                        while (!arrayBlockingQueue.offer(QueuedAudio.END, 120L, TimeUnit.MILLISECONDS)) {
                                            if (Thread.currentThread().isInterrupted()) return;
                                        }
                                        return;
                                    }
                                    if (synthesizeBuffer != null && synthesizeBuffer.samples != null && synthesizeBuffer.samples.length > 0) {
                                        QueuedAudio queuedAudio = new QueuedAudio(i3, TtsController.this.offlineBackend.getVoiceLabel(voiceForRole), synthesizeBuffer.samples, synthesizeBuffer.sampleRate, TtsController.clamp(((segment.pitchMul - 1.0f) * 0.65f) + 1.0f, 0.96f, 1.04f));
                                        while (!cancelCheck.isCancelled() && !arrayBlockingQueue.offer(queuedAudio, 120L, TimeUnit.MILLISECONDS)) {
                                        }
                                    }
                                    z3 = z2;
                                }
                            }
                        }
                        while (!cancelCheck.isCancelled() && !arrayBlockingQueue.offer(QueuedAudio.END, 120L, TimeUnit.MILLISECONDS)) {
                        }
                    } catch (InterruptedException unused5) {
                    }
                } catch (Throwable th) {
                    try {
                        thArr[0] = th;
                        try {
                            while (!cancelCheck.isCancelled() && !arrayBlockingQueue.offer(QueuedAudio.END, 120L, TimeUnit.MILLISECONDS)) {
                            }
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                        }
                    } finally {
                        while (!cancelCheck.isCancelled()) {
                            try {
                                if (arrayBlockingQueue.offer(QueuedAudio.END, 120L, TimeUnit.MILLISECONDS)) {
                                    break;
                                }
                            } catch (InterruptedException unused6) {
                            }
                        }
                    }
                }
            }
        });
        int i3 = -1;
        String str2 = "";
        int stallTicks = 0;
        while (!cancelCheck.isCancelled()) {
            QueuedAudio queuedAudio = (QueuedAudio) arrayBlockingQueue.poll(120L, TimeUnit.MILLISECONDS);
            if (queuedAudio == null) {
                stallTicks++;
                if (stallTicks >= 250) {
                    TtsDiag.log("error", "tts_stall", "no_chunk_30s lastPara=" + i3);
                    ttsController = this;
                    ttsController.sessionToken.incrementAndGet();
                    ttsController.stopActiveTrackImmediate();
                    ttsController.emitError("Нейросеть не отвечает: звук не пошёл 30 секунд. Откройте книгу заново и повторите.");
                    break;
                }
                continue;
            }
            stallTicks = 0;
            if (!this.consumeLogged) {
                this.consumeLogged = true;
                TtsDiag.log("info", "tts_chunk_first", "para=" + queuedAudio.paraIndex + " samples=" + queuedAudio.samples.length + " rate=" + queuedAudio.sampleRate);
            }
            if (queuedAudio.isEnd || cancelCheck.isCancelled()) {
                break;
            }
                if (i3 >= 0 && queuedAudio.paraIndex != i3) {
                    ttsController = this;
                    cancelCheck2 = cancelCheck;
                    ttsController.writeSilence(220, queuedAudio.sampleRate, cancelCheck2);
                } else {
                    ttsController = this;
                    cancelCheck2 = cancelCheck;
                    if (!str2.isEmpty() && !str2.equals(queuedAudio.speakerLabel)) {
                        ttsController.writeSilence(110, queuedAudio.sampleRate, cancelCheck2);
                    }
                }
                if (cancelCheck.isCancelled()) {
                    break;
                }
                ttsController.currentIndex = queuedAudio.paraIndex;
                ttsController.currentSpeaker = queuedAudio.speakerLabel;
                i3 = queuedAudio.paraIndex;
                str2 = queuedAudio.speakerLabel;
            ttsController.emitState("playing", queuedAudio.paraIndex, "", "");
            writePcmToTrack(queuedAudio.samples, queuedAudio.samples.length, queuedAudio.sampleRate, queuedAudio.pitchMul, cancelCheck);
        }
        ttsController = this;
        cancelCheck2 = cancelCheck;
        if (thArr[0] != null && !cancelCheck.isCancelled()) {
            Throwable th = thArr[0];
            if (!(th instanceof Exception)) {
                throw new RuntimeException(thArr[0]);
            }
            throw ((Exception) th);
        }
        ttsController.drainActiveTrack(cancelCheck2);
    }

    private static String stackString(Throwable th) {
        StringBuilder sb = new StringBuilder(th.toString());
        StackTraceElement[] st = th.getStackTrace();
        for (int i = 0; i < st.length && i < 25; i++) {
            sb.append("\n at ").append(st[i]);
        }
        Throwable cause = th.getCause();
        if (cause != null) {
            sb.append("\n caused by ").append(cause);
            StackTraceElement[] cst = cause.getStackTrace();
            for (int i = 0; i < cst.length && i < 10; i++) {
                sb.append("\n at ").append(cst[i]);
            }
        }
        return sb.toString();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void handleOfflineFailure(int i, String str, boolean z) {
        TtsDiag.log("error", "tts_fail", "code=" + i + " fatal=" + z + " msg=" + str);
        synchronized (this) {
            if (this.sessionToken.get() != i) {
                return;
            }
            if (z) {
                this.offlineBroken = true;
                this.engineMode = "system";
            }
            this.playing = false;
            this.paused = false;
            this.currentSpeaker = "";
            abandonFocus();
            emitError(str);
        }
    }

    private String genderOf(String str) {
        OfflineTtsBackend offlineTtsBackend = this.offlineBackend;
        if (offlineTtsBackend == null) {
            return DialogueSegmenter.ROLE_FEMALE;
        }
        for (OfflineTtsBackend.VoiceOption voiceOption : offlineTtsBackend.getVoices()) {
            if (voiceOption.id.equals(str)) {
                return voiceOption.gender;
            }
        }
        return DialogueSegmenter.ROLE_FEMALE;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public String voiceForRole(String str, String str2) {
        if (DialogueSegmenter.ROLE_FEMALE.equals(str)) {
            return this.offlineBackend.getVoiceIdForRole(DialogueSegmenter.ROLE_FEMALE, str2);
        }
        return DialogueSegmenter.ROLE_MALE.equals(str) ? this.offlineBackend.getVoiceIdForRole(DialogueSegmenter.ROLE_MALE, str2) : str2;
    }

    private AudioTrack ensureTrack(int i) {
        synchronized (this.trackLock) {
            AudioTrack audioTrack = this.activeTrack;
            if (audioTrack != null && this.activeTrackRate == i && audioTrack.getState() == 1) {
                if (this.activeTrack.getPlayState() != 3) {
                    this.activeTrack.play();
                }
                return this.activeTrack;
            }
            releaseTrackLocked();
            int max = Math.max(AudioTrack.getMinBufferSize(i, 4, 2) * 2, (i / 4) * 2);
            AudioAttributes build = new AudioAttributes.Builder().setUsage(1).setContentType(1).build();
            AudioTrack build2 = new AudioTrack.Builder().setAudioAttributes(build).setAudioFormat(new AudioFormat.Builder().setEncoding(2).setSampleRate(i).setChannelMask(4).build()).setBufferSizeInBytes(max).setTransferMode(1).build();
            build2.play();
            this.activeTrack = build2;
            this.activeTrackRate = i;
            TtsDiag.log("info", "tts_track_new", "rate=" + i + " buf=" + max + " state=" + build2.getState() + " play=" + build2.getPlayState());
            return build2;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean writePcmToTrack(short[] sArr, int i, int i2, float f, OfflineTtsBackend.CancelCheck cancelCheck) {
        if (!this.writeLogged) {
            this.writeLogged = true;
            TtsDiag.log("info", "tts_write_first", "samples=" + i + " rate=" + i2 + " pitch=" + f);
        }
        AudioTrack ensureTrack = ensureTrack(i2);
        if (ensureTrack == null || cancelCheck.isCancelled()) {
            TtsDiag.log("warn", "tts_write_reject", "track=" + (ensureTrack != null) + " cancelled=" + cancelCheck.isCancelled());
            return false;
        }
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                PlaybackParams playbackParams = ensureTrack.getPlaybackParams();
                float clamp = clamp(f, 0.9f, 1.15f);
                if (Math.abs(playbackParams.getPitch() - clamp) > 0.008f) {
                    playbackParams.setPitch(clamp);
                    ensureTrack.setPlaybackParams(playbackParams);
                }
            } catch (Exception unused) {
            }
        }
        int max = Math.max(512, i2 / 11);
        int i3 = 0;
        while (i3 < i && !cancelCheck.isCancelled()) {
            try {
                int write = ensureTrack.write(sArr, i3, Math.min(max, i - i3), 0);
                if (write <= 0) {
                    return false;
                }
                i3 += write;
            } catch (IllegalStateException unused2) {
                return false;
            }
        }
        return !cancelCheck.isCancelled();
    }

    private void writeSilence(int i, int i2, OfflineTtsBackend.CancelCheck cancelCheck) {
        if (i <= 0 || cancelCheck.isCancelled()) {
            return;
        }
        int min = Math.min(i2, (i * i2) / 1000);
        writePcmToTrack(new short[min], min, i2, 1.0f, cancelCheck);
    }

    private void drainActiveTrack(OfflineTtsBackend.CancelCheck cancelCheck) {
        if (cancelCheck.isCancelled()) {
            return;
        }
        synchronized (this.trackLock) {
            AudioTrack audioTrack = this.activeTrack;
            if (audioTrack != null && audioTrack.getPlayState() == 3) {
                try {
                    Thread.sleep(160L);
                } catch (InterruptedException unused) {
                }
            }
        }
    }

    private void stopActiveTrackImmediate() {
        synchronized (this.trackLock) {
            AudioTrack audioTrack = this.activeTrack;
            if (audioTrack != null) {
                try {
                    if (audioTrack.getPlayState() == 3) {
                        this.activeTrack.pause();
                    }
                    this.activeTrack.flush();
                } catch (Exception unused) {
                }
            }
        }
    }

    private void releaseTrackLocked() {
        AudioTrack audioTrack = this.activeTrack;
        if (audioTrack != null) {
            try {
                audioTrack.pause();
                this.activeTrack.flush();
                this.activeTrack.stop();
            } catch (Exception unused) {
            }
            try {
                this.activeTrack.release();
            } catch (Exception unused2) {
            }
            this.activeTrack = null;
            this.activeTrackRate = 0;
        }
    }

    private void startSystemLocked() {
        TtsDiag.log("warn", "tts_system_enter", "engine=" + this.engineMode + " broken=" + this.offlineBroken);
        ensureSysInit(new Runnable() { // from class: app.lista.reader.TtsController.7
            @Override // java.lang.Runnable
            public void run() {
                synchronized (TtsController.this) {
                    TtsController.this.applySysVoiceSettingsLocked();
                    TtsController.this.requestFocus();
                    TtsController.this.playing = true;
                    TtsController.this.paused = false;
                    TtsController.this.currentSpeaker = "";
                    TtsController.this.sessionToken.incrementAndGet();
                    TtsController.this.skipEmptyForwardLocked();
                    if (TtsController.this.currentIndex >= TtsController.this.paragraphs.size()) {
                        TtsController.this.playing = false;
                        TtsController.this.abandonFocus();
                        TtsController ttsController = TtsController.this;
                        ttsController.emitState("chapter_done", ttsController.paragraphs.size(), "", "");
                    } else {
                        TtsController.this.speakSysCurrentLocked();
                    }
                }
            }
        });
    }

    private synchronized void ensureSysInit(Runnable runnable) {
        if (this.sysInitialized && this.sysTts != null) {
            runnable.run();
            return;
        }
        if (this.sysInitFailed) {
            emitError("Системный синтезатор речи Android недоступен. Выберите встроенного диктора в кнопке «Голос».");
            return;
        }
        this.sysPendingStart = runnable;
        if (this.sysInitializing) {
            return;
        }
        this.sysInitializing = true;
        emitState("loading", this.currentIndex, "", "Запуск системного TTS…");
        try {
            this.sysTts = new TextToSpeech(this.context, new TextToSpeech.OnInitListener() { // from class: app.lista.reader.TtsController.8
                @Override // android.speech.tts.TextToSpeech.OnInitListener
                public void onInit(int i) {
                    synchronized (TtsController.this) {
                        TtsController.this.sysInitializing = false;
                        if (i != 0 || TtsController.this.sysTts == null) {
                            TtsController.this.sysInitFailed = true;
                            TtsController.this.sysPendingStart = null;
                            TtsController.this.emitError("Не удалось запустить системный TTS. Переключитесь на встроенный голос.");
                        } else {
                            TtsController.this.sysInitialized = true;
                            TtsController.this.setupSysProgressListener();
                            Runnable runnable2 = TtsController.this.sysPendingStart;
                            TtsController.this.sysPendingStart = null;
                            if (runnable2 != null) {
                                runnable2.run();
                            }
                        }
                    }
                }
            });
        } catch (Throwable unused) {
            this.sysInitializing = false;
            this.sysInitFailed = true;
            this.sysPendingStart = null;
            emitError("Служба системной озвучки недоступна.");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void setupSysProgressListener() {
        this.sysTts.setOnUtteranceProgressListener(new UtteranceProgressListener() { // from class: app.lista.reader.TtsController.9
            @Override // android.speech.tts.UtteranceProgressListener
            public void onStart(String str) {
            }

            @Override // android.speech.tts.UtteranceProgressListener
            public void onDone(String str) {
                synchronized (TtsController.this) {
                    if (TtsController.this.playing) {
                        if ((TtsController.this.sessionToken.get() + ":" + TtsController.this.currentIndex).equals(str)) {
                            TtsController.access$1308(TtsController.this);
                            if (TtsController.this.currentIndex < TtsController.this.paragraphs.size()) {
                                TtsController.this.speakSysCurrentLocked();
                            } else {
                                boolean z = TtsController.this.sampleMode;
                                TtsController.this.playing = false;
                                TtsController.this.paused = false;
                                TtsController.this.sampleMode = false;
                                TtsController.this.abandonFocus();
                                TtsController ttsController = TtsController.this;
                                ttsController.emitState(z ? "stopped" : "chapter_done", ttsController.paragraphs.size(), "", "");
                            }
                        }
                    }
                }
            }

            @Override // android.speech.tts.UtteranceProgressListener
            public void onError(String str) {
                onErrorInternal(str);
            }

            @Override // android.speech.tts.UtteranceProgressListener
            public void onError(String str, int i) {
                onErrorInternal(str);
            }

            private void onErrorInternal(String str) {
                synchronized (TtsController.this) {
                    if (TtsController.this.playing) {
                        if ((TtsController.this.sessionToken.get() + ":" + TtsController.this.currentIndex).equals(str)) {
                            TtsController.this.playing = false;
                            TtsController.this.paused = false;
                            TtsController.this.abandonFocus();
                            TtsController.this.emitError("Системный TTS не поддерживает русский язык. Нажмите «Голос» и выберите встроенного диктора.");
                        }
                    }
                }
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void applySysVoiceSettingsLocked() {
        int language;
        if (this.sysTts == null) {
            return;
        }
        Locale forLanguageTag = Locale.forLanguageTag(this.langTag.replace('_', '-'));
        if (forLanguageTag == null || forLanguageTag.getLanguage().isEmpty() || "ru".equalsIgnoreCase(forLanguageTag.getLanguage())) {
            forLanguageTag = new Locale("ru", "RU");
        }
        int language2 = this.sysTts.setLanguage(forLanguageTag);
        if ((language2 == -1 || language2 == -2) && ((language = this.sysTts.setLanguage(new Locale("ru", "RU"))) == -1 || language == -2)) {
            this.sysTts.setLanguage(Locale.getDefault());
        }
        this.sysTts.setSpeechRate(this.rate);
        this.sysTts.setPitch(this.pitch);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void skipEmptyForwardLocked() {
        while (this.currentIndex < this.paragraphs.size() && !DialogueSegmenter.isSpeakable(this.paragraphs.get(this.currentIndex))) {
            this.currentIndex++;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void speakSysCurrentLocked() {
        skipEmptyForwardLocked();
        if (this.currentIndex >= this.paragraphs.size()) {
            boolean z = this.sampleMode;
            this.playing = false;
            this.sampleMode = false;
            abandonFocus();
            emitState(z ? "stopped" : "chapter_done", this.paragraphs.size(), "", "");
            return;
        }
        String process = RussianStressProcessor.process(this.context, this.paragraphs.get(this.currentIndex), false);
        int min = Math.min(3500, TextToSpeech.getMaxSpeechInputLength());
        if (process.length() > min) {
            process = process.substring(0, min);
        }
        String str = this.sessionToken.get() + ":" + this.currentIndex;
        Bundle bundle = new Bundle();
        bundle.putString("utteranceId", str);
        if (this.sysTts.speak(process, 0, bundle, str) == -1) {
            this.playing = false;
            abandonFocus();
            emitError("Ошибка системного TTS. Выберите встроенный голос.");
            return;
        }
        emitState("playing", this.currentIndex, "", "");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void requestFocus() {
        if (this.audioManager == null) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                if (this.focusRequest == null) {
                    this.focusRequest = new AudioFocusRequest.Builder(1).setAudioAttributes(new AudioAttributes.Builder().setUsage(1).setContentType(1).build()).setOnAudioFocusChangeListener(this.focusListener).build();
                }
                this.audioManager.requestAudioFocus(this.focusRequest);
                return;
            }
            this.audioManager.requestAudioFocus(this.focusListener, 3, 1);
        } catch (Exception unused) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void abandonFocus() {
        AudioFocusRequest audioFocusRequest;
        if (this.audioManager == null) {
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= 26 && (audioFocusRequest = this.focusRequest) != null) {
                this.audioManager.abandonAudioFocusRequest(audioFocusRequest);
            } else {
                this.audioManager.abandonAudioFocus(this.focusListener);
            }
        } catch (Exception unused) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void emitState(String str, int i, String str2, String str3) {
        if (!str.equals(this.lastDiagState)) {
            this.lastDiagState = str;
            TtsDiag.log("info", "tts_emit", str + " idx=" + i);
        }
        if (this.listener == null) {
            return;
        }
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("state", str);
            jSONObject.put("index", i);
            jSONObject.put("total", this.paragraphs.size());
            jSONObject.put("rate", this.rate);
            jSONObject.put("pitch", this.pitch);
            jSONObject.put("sample", this.sampleMode);
            if (this.currentSpeaker != null && !this.currentSpeaker.isEmpty()) {
                jSONObject.put("speaker", this.currentSpeaker);
            }
            if (str3 != null && !str3.isEmpty()) {
                jSONObject.put("message", str3);
            }
            if (str2 != null && !str2.isEmpty()) {
                jSONObject.put("error", str2);
            }
        } catch (Exception unused) {
        }
        this.listener.onTtsEvent(jSONObject);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void emitError(String str) {
        emitState("error", this.currentIndex, str, "");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static float clamp(float f, float f2, float f3) {
        return Math.max(f2, Math.min(f3, f));
    }

    public synchronized void shutdown() {
        stopInternal(false, false);
        synchronized (this.trackLock) {
            releaseTrackLocked();
        }
        TextToSpeech textToSpeech = this.sysTts;
        if (textToSpeech != null) {
            try {
                textToSpeech.shutdown();
            } catch (Exception unused) {
            }
            this.sysTts = null;
        }
        this.sysInitialized = false;
        this.playExecutor.shutdownNow();
        this.synthExecutor.shutdownNow();
        OfflineTtsBackend offlineTtsBackend = this.offlineBackend;
        if (offlineTtsBackend != null) {
            offlineTtsBackend.releaseModels();
        }
    }
}
