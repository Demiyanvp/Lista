package com.github.olga_yakovleva.rhvoice;

/* loaded from: classes.dex */
public final class VoiceInfo {
    private String id;
    private String name = null;
    private LanguageInfo language = null;

    void setName(String str) {
        this.name = str;
    }

    public String getName() {
        return this.name;
    }

    void setId(String str) {
        this.id = str;
    }

    public String getId() {
        return this.id;
    }

    void setLanguage(LanguageInfo languageInfo) {
        this.language = languageInfo;
    }

    public LanguageInfo getLanguage() {
        return this.language;
    }
}
