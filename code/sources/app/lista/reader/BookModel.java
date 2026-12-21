package app.lista.reader;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
public class BookModel {
    public String title = "";
    public String author = "";
    public String series = "";
    public double seriesIndex = 0.0d;
    public String genres = "";
    public String description = "";
    public String language = "ru";
    public String publisher = "";
    public String pubYear = "";
    public String format = "";
    public String renderKind = "reflow";
    public byte[] coverBytes = null;
    public int totalChars = 0;
    public final List<Chapter> chapters = new ArrayList();
    public final List<TocItem> toc = new ArrayList();
    public final Map<String, String> footnotes = new LinkedHashMap();
    public final Map<String, String> anchorToChapter = new HashMap();
    public final List<ImagePage> imagePages = new ArrayList();
    public final Map<String, BinaryAsset> binaries = new HashMap();
    /** PDF only: raw text per page (0-based index) for TTS over pages. */
    public final List<String> pageTexts = new ArrayList();
    /** PDF only: line boxes per page (1-based page number), normalized 0..1. */
    public final Map<Integer, List<LineBox>> pageLines = new HashMap();

    /** One recognized/extracted text line of a PDF page with normalized box. */
    public static class LineBox {
        public String text;
        public float x;
        public float y;
        public float w;
        public float h;

        public LineBox(String text, float x, float y, float w, float h) {
            this.text = text == null ? "" : text;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    public static class Chapter {
        public int charCount;
        public String html;
        public String id;
        public int index;
        public String sourcePath;
        public String title;

        public Chapter(int i, String str, String str2, String str3) {
            this.index = i;
            if (str == null) {
                str = "ch-" + i;
            }
            this.id = str;
            this.title = str2 == null ? "" : str2.trim();
            str3 = str3 == null ? "" : str3;
            this.html = str3;
            this.charCount = IoUtils.stripHtmlTags(str3).length();
        }
    }

    public static class TocItem {
        public String anchor;
        public int chapterIndex;
        public int level;
        public String title;

        public TocItem(String str, int i, int i2, String str2) {
            this.title = str == null ? "" : str.trim();
            this.chapterIndex = Math.max(0, i);
            this.level = Math.max(0, i2);
            this.anchor = str2 == null ? "" : str2;
        }
    }

    public static class ImagePage {
        public String entryPath;
        public int index;
        public String label;
        public String mime;

        public ImagePage(int i, String str, String str2, String str3) {
            this.index = i;
            this.entryPath = str;
            this.label = str2;
            this.mime = str3;
        }
    }

    public static class BinaryAsset {
        public String contentType;
        public byte[] data;
        public String id;

        public BinaryAsset(String str, String str2, byte[] bArr) {
            this.id = str;
            this.contentType = str2;
            this.data = bArr;
        }
    }

    public void recomputeStats() {
        int i = 0;
        for (int i2 = 0; i2 < this.chapters.size(); i2++) {
            this.chapters.get(i2).index = i2;
            i += this.chapters.get(i2).charCount;
        }
        this.totalChars = i;
        if (!this.toc.isEmpty() || this.chapters.isEmpty()) {
            return;
        }
        for (Chapter chapter : this.chapters) {
            this.toc.add(new TocItem(chapter.title.isEmpty() ? "Часть " + (chapter.index + 1) : chapter.title, chapter.index, 0, ""));
        }
    }

    public int getUnitCount() {
        return "images".equals(this.renderKind) ? Math.max(1, this.imagePages.size()) : Math.max(1, this.chapters.size());
    }

    public JSONArray tocToJson() {
        JSONArray jSONArray = new JSONArray();
        try {
            for (TocItem tocItem : this.toc) {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("title", tocItem.title);
                jSONObject.put("chapterIndex", tocItem.chapterIndex);
                jSONObject.put("level", tocItem.level);
                jSONObject.put("anchor", tocItem.anchor);
                jSONArray.put(jSONObject);
            }
        } catch (JSONException unused) {
        }
        return jSONArray;
    }

    public JSONArray chapterMetaToJson() {
        JSONArray jSONArray = new JSONArray();
        int i = 0;
        try {
            for (Chapter chapter : this.chapters) {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("index", chapter.index);
                jSONObject.put("title", chapter.title);
                jSONObject.put("charCount", chapter.charCount);
                jSONObject.put("charOffset", i);
                jSONArray.put(jSONObject);
                i += chapter.charCount;
            }
        } catch (JSONException unused) {
        }
        return jSONArray;
    }

    public JSONArray search(String str, int i) {
        int indexOf;
        String str2;
        Iterator<Chapter> it;
        Chapter chapter;
        double d;
        JSONArray jSONArray = new JSONArray();
        if (str == null) {
            return jSONArray;
        }
        String trim = str.trim();
        if (trim.length() < 2) {
            return jSONArray;
        }
        String lowerCase = trim.toLowerCase();
        try {
            Iterator<Chapter> it2 = this.chapters.iterator();
            while (it2.hasNext()) {
                Chapter next = it2.next();
                String stripHtmlTags = IoUtils.stripHtmlTags(next.html);
                String lowerCase2 = stripHtmlTags.toLowerCase();
                int i2 = 0;
                int i3 = 0;
                int i4 = 0;
                while (i3 < lowerCase2.length() && jSONArray.length() < i && i4 < 12 && (indexOf = lowerCase2.indexOf(lowerCase, i3)) >= 0) {
                    int max = Math.max(i2, indexOf - 48);
                    int min = Math.min(stripHtmlTags.length(), trim.length() + indexOf + 64);
                    StringBuilder sb = new StringBuilder();
                    String str3 = "…";
                    sb.append(max > 0 ? "…" : "");
                    sb.append(stripHtmlTags.substring(max, indexOf));
                    String sb2 = sb.toString();
                    String substring = stripHtmlTags.substring(indexOf, trim.length() + indexOf);
                    StringBuilder sb3 = new StringBuilder();
                    String str4 = lowerCase;
                    sb3.append(stripHtmlTags.substring(indexOf + trim.length(), min));
                    if (min >= stripHtmlTags.length()) {
                        str3 = "";
                    }
                    sb3.append(str3);
                    String sb4 = sb3.toString();
                    JSONObject jSONObject = new JSONObject();
                    jSONObject.put("chapterIndex", next.index);
                    if (next.title.isEmpty()) {
                        str2 = "Глава " + (next.index + 1);
                    } else {
                        str2 = next.title;
                    }
                    jSONObject.put("chapterTitle", str2);
                    jSONObject.put("occurrence", i4);
                    if (stripHtmlTags.length() > 0) {
                        it = it2;
                        chapter = next;
                        d = indexOf / stripHtmlTags.length();
                    } else {
                        it = it2;
                        chapter = next;
                        d = 0.0d;
                    }
                    jSONObject.put("charRatio", d);
                    jSONObject.put("before", sb2);
                    jSONObject.put("match", substring);
                    jSONObject.put("after", sb4);
                    jSONArray.put(jSONObject);
                    i3 = indexOf + Math.max(1, trim.length());
                    i4++;
                    it2 = it;
                    lowerCase = str4;
                    next = chapter;
                    i2 = 0;
                }
                String str5 = lowerCase;
                Iterator<Chapter> it3 = it2;
                if (jSONArray.length() >= i) {
                    break;
                }
                it2 = it3;
                lowerCase = str5;
            }
        } catch (JSONException unused) {
        }
        return jSONArray;
    }
}
