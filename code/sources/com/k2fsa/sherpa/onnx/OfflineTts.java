package com.k2fsa.sherpa.onnx;

/* loaded from: classes.dex */
public final class OfflineTts {
    private long ptr;

    public interface AudioCallback {
        Integer invoke(float[] fArr);
    }

    private native void delete(long j);

    private native GeneratedAudio generateImpl(long j, String str, int i, float f);

    private native GeneratedAudio generateWithCallbackImpl(long j, String str, int i, float f, Object obj);

    private native int getNumSpeakers(long j);

    private native int getSampleRate(long j);

    private native long newFromFile(OfflineTtsConfig offlineTtsConfig);

    static {
        System.loadLibrary("sherpa-onnx-jni");
    }

    public OfflineTts(OfflineTtsConfig offlineTtsConfig) {
        long newFromFile = newFromFile(offlineTtsConfig);
        this.ptr = newFromFile;
        if (newFromFile == 0) {
            throw new IllegalStateException("sherpa-onnx OfflineTts initialization failed");
        }
    }

    public int getSampleRate() {
        long j = this.ptr;
        if (j != 0) {
            return getSampleRate(j);
        }
        return 22050;
    }

    public int getNumSpeakers() {
        long j = this.ptr;
        if (j != 0) {
            return getNumSpeakers(j);
        }
        return 1;
    }

    public GeneratedAudio generate(String str, int i, float f) {
        long j = this.ptr;
        return j == 0 ? new GeneratedAudio(new float[0], 22050) : generateImpl(j, str, i, f);
    }

    public GeneratedAudio generateWithCallback(String str, int i, float f, AudioCallback audioCallback) {
        long j = this.ptr;
        return j == 0 ? new GeneratedAudio(new float[0], 22050) : generateWithCallbackImpl(j, str, i, f, audioCallback);
    }

    public synchronized void release() {
        long j = this.ptr;
        if (j != 0) {
            delete(j);
            this.ptr = 0L;
        }
    }
}
