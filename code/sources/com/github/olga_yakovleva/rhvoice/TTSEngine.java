package com.github.olga_yakovleva.rhvoice;

import android.text.TextUtils;
import java.util.Arrays;
import java.util.List;

/* loaded from: classes.dex */
public final class TTSEngine {
    private long data;

    private native boolean doConfigure(String str, String str2);

    private native String doGetCachedPackageDir();

    private native String doGetPackageDirFromServer();

    private native VoiceInfo[] doGetVoices();

    private native void doSpeak(String str, SynthesisParameters synthesisParameters, TTSClient tTSClient) throws RHVoiceException;

    private static native void onClassInit();

    private native void onInit(String str, String str2, String[] strArr, String str3, Logger logger) throws RHVoiceException;

    private native void onShutdown();

    static {
        System.loadLibrary("RHVoice_jni");
        onClassInit();
    }

    public TTSEngine(String str, String str2, String[] strArr, String str3, Logger logger) throws RHVoiceException {
        onInit(str, str2, strArr, str3, logger);
    }

    public TTSEngine(String str, String str2, List<String> list, String str3, Logger logger) throws RHVoiceException {
        this(str, str2, (String[]) list.toArray(new String[list.size()]), str3, logger);
    }

    public TTSEngine() throws RHVoiceException {
        this("", "", new String[0], "", (Logger) null);
    }

    public void shutdown() {
        onShutdown();
    }

    public List<VoiceInfo> getVoices() {
        return Arrays.asList(doGetVoices());
    }

    public void speak(String str, SynthesisParameters synthesisParameters, TTSClient tTSClient) throws RHVoiceException {
        if (synthesisParameters.getVoiceProfile() == null) {
            throw new RHVoiceException("Voice not set");
        }
        doSpeak(str, synthesisParameters, tTSClient);
    }

    public boolean configure(String str, String str2) {
        if (TextUtils.isEmpty(str) || TextUtils.isEmpty(str2)) {
            return false;
        }
        return doConfigure(str, str2);
    }

    public String getCachedPackageDir() {
        return doGetCachedPackageDir();
    }

    public String getPackageDirFromServer() {
        return doGetPackageDirFromServer();
    }
}
