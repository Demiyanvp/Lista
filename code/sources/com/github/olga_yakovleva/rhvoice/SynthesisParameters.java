package com.github.olga_yakovleva.rhvoice;

/* loaded from: classes.dex */
public final class SynthesisParameters {
    private String voiceProfile;
    private boolean ssml_mode = false;
    private double rate = 1.0d;
    private double pitch = 1.0d;
    private double volume = 1.0d;

    public void setVoiceProfile(String str) {
        this.voiceProfile = str;
    }

    public String getVoiceProfile() {
        return this.voiceProfile;
    }

    public void setSSMLMode(boolean z) {
        this.ssml_mode = z;
    }

    public boolean getSSMLMode() {
        return this.ssml_mode;
    }

    public void setRate(double d) {
        this.rate = d;
    }

    public double getRate() {
        return this.rate;
    }

    public void setPitch(double d) {
        this.pitch = d;
    }

    public double getPitch() {
        return this.pitch;
    }

    public void setVolume(double d) {
        this.volume = d;
    }

    public double getVolume() {
        return this.volume;
    }
}
