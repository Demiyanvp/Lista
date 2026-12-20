package app.lista.reader;

import app.lista.reader.BookModel;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.DefaultHandler;

/* loaded from: classes.dex */
public final class Fb2Parser {
    private static final Map<String, String> GENRES;
    private static final Pattern LONE_AMP = Pattern.compile("&(?!#[0-9]+;|#x[0-9a-fA-F]+;|[a-zA-Z][a-zA-Z0-9]+;)");
    private static final int MAX_FB2_BYTES = 37748736;

    static {
        HashMap hashMap = new HashMap();
        GENRES = hashMap;
        hashMap.put("sf", "Фантастика");
        hashMap.put("sf_action", "Боевая фантастика");
        hashMap.put("sf_epic", "Эпическая фантастика");
        hashMap.put("sf_heroic", "Героическая фантастика");
        hashMap.put("sf_detective", "Детективная фантастика");
        hashMap.put("sf_cyberpunk", "Киберпанк");
        hashMap.put("sf_space", "Космическая фантастика");
        hashMap.put("sf_social", "Социальная фантастика");
        hashMap.put("sf_horror", "Ужасы и мистика");
        hashMap.put("sf_humor", "Юмористическая фантастика");
        hashMap.put("sf_fantasy", "Фэнтези");
        hashMap.put("sf_history", "Альтернативная история");
        hashMap.put("sf_postapocalyptic", "Постапокалипсис");
        hashMap.put("sf_litrpg", "ЛитРПГ");
        hashMap.put("detective", "Детектив");
        hashMap.put("det_classic", "Классический детектив");
        hashMap.put("det_police", "Полицейский детектив");
        hashMap.put("det_action", "Боевик");
        hashMap.put("det_irony", "Иронический детектив");
        hashMap.put("det_history", "Исторический детектив");
        hashMap.put("det_espionage", "Шпионский детектив");
        hashMap.put("det_crime", "Криминал");
        hashMap.put("thriller", "Триллер");
        hashMap.put("prose", "Проза");
        hashMap.put("prose_classic", "Классическая проза");
        hashMap.put("prose_rus_classic", "Русская классика");
        hashMap.put("prose_su_classics", "Советская классика");
        hashMap.put("prose_history", "Историческая проза");
        hashMap.put("prose_contemporary", "Современная проза");
        hashMap.put("prose_counter", "Контркультура");
        hashMap.put("prose_military", "Военная проза");
        hashMap.put("love", "Любовный роман");
        hashMap.put("love_contemporary", "Современный любовный роман");
        hashMap.put("love_history", "Исторический любовный роман");
        hashMap.put("love_sf", "Любовное фэнтези");
        hashMap.put("love_short", "Короткие любовные романы");
        hashMap.put("adventure", "Приключения");
        hashMap.put("adv_history", "Исторические приключения");
        hashMap.put("adv_maritime", "Морские приключения");
        hashMap.put("adv_geo", "Путешествия");
        hashMap.put("children", "Детская литература");
        hashMap.put("child_tale", "Сказки");
        hashMap.put("child_sf", "Детская фантастика");
        hashMap.put("child_prose", "Детская проза");
        hashMap.put("poetry", "Поэзия");
        hashMap.put("dramaturgy", "Драматургия");
        hashMap.put("humor", "Юмор");
        hashMap.put("humor_prose", "Юмористическая проза");
        hashMap.put("humor_verse", "Юмористические стихи");
        hashMap.put("nonfiction", "Нон-фикшн");
        hashMap.put("nonf_biography", "Биографии и мемуары");
        hashMap.put("nonf_publicism", "Публицистика");
        hashMap.put("nonf_criticism", "Критика");
        hashMap.put("sci_history", "История");
        hashMap.put("sci_psychology", "Психология");
        hashMap.put("sci_philosophy", "Философия");
        hashMap.put("sci_biology", "Биология");
        hashMap.put("sci_physics", "Физика");
        hashMap.put("sci_math", "Математика");
        hashMap.put("sci_medicine", "Медицина");
        hashMap.put("sci_politics", "Политика");
        hashMap.put("sci_business", "Бизнес");
        hashMap.put("economics", "Экономика");
        hashMap.put("comp_programming", "Программирование");
        hashMap.put("computers", "Компьютеры");
        hashMap.put("home_cooking", "Кулинария");
        hashMap.put("home_health", "Здоровье");
        hashMap.put("reference", "Справочник");
        hashMap.put("guide", "Руководство");
        hashMap.put("religion", "Религия");
        hashMap.put("antique", "Античная литература");
        hashMap.put("design", "Искусство и дизайн");
    }

    private Fb2Parser() {
    }

    public static BookModel parseFile(File file, String str, boolean z, boolean z2) throws IOException {
        byte[] readFileBytes;
        if (z) {
            readFileBytes = extractFb2FromZip(file);
        } else {
            readFileBytes = IoUtils.readFileBytes(file, MAX_FB2_BYTES);
        }
        return parseBytes(readFileBytes, str, z ? "fb2.zip" : "fb2", z2);
    }

    public static byte[] extractFb2FromZip(File file) throws IOException {
        ZipFile zipFile = new ZipFile(file);
        ZipEntry zipEntry = null;
        try {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (true) {
                if (!entries.hasMoreElements()) {
                    break;
                }
                ZipEntry nextElement = entries.nextElement();
                if (!nextElement.isDirectory()) {
                    String lowerCase = nextElement.getName().toLowerCase(Locale.ROOT);
                    if (lowerCase.endsWith(".fb2")) {
                        zipEntry = nextElement;
                        break;
                    }
                    if (zipEntry == null && (lowerCase.endsWith(".xml") || nextElement.getSize() > 256)) {
                        zipEntry = nextElement;
                    }
                }
            }
            if (zipEntry == null) {
                throw new IOException("Архив не содержит FB2-файла");
            }
            InputStream inputStream = zipFile.getInputStream(zipEntry);
            try {
                byte[] readBytes = IoUtils.readBytes(inputStream, MAX_FB2_BYTES);
                if (inputStream != null) {
                    inputStream.close();
                }
                return readBytes;
            } finally {
            }
        } finally {
            IoUtils.closeQuietly(zipFile);
        }
    }

    public static BookModel parseBytes(byte[] bArr, String str, String str2, boolean z) throws IOException {
        String stripIllegalXmlChars = stripIllegalXmlChars(CharsetDetector.decodeXml(bArr));
        BookModel bookModel = new BookModel();
        bookModel.format = str2;
        bookModel.renderKind = "reflow";
        try {
            runSax(stripIllegalXmlChars, bookModel, str, z);
        } catch (Exception unused) {
            String replaceAll = LONE_AMP.matcher(stripIllegalXmlChars).replaceAll("&amp;");
            bookModel = new BookModel();
            bookModel.format = str2;
            bookModel.renderKind = "reflow";
            try {
                runSax(replaceAll, bookModel, str, z);
            } catch (Exception e) {
                throw new IOException("Не удалось разобрать FB2: " + e.getMessage(), e);
            }
        }
        if (!z) {
            bookModel.recomputeStats();
            if (bookModel.chapters.isEmpty()) {
                bookModel.chapters.add(new BookModel.Chapter(0, "ch-0", bookModel.title, "<p>Файл не содержит текста.</p>"));
                bookModel.recomputeStats();
            }
        }
        return bookModel;
    }

    private static void runSax(String str, BookModel bookModel, String str2, boolean z) throws Exception {
        SAXParserFactory newInstance = SAXParserFactory.newInstance();
        newInstance.setNamespaceAware(true);
        try {
            newInstance.setFeature("http://xml.org/sax/features/external-general-entities", false);
            newInstance.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            newInstance.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false);
        } catch (Exception unused) {
        }
        SAXParser newSAXParser = newInstance.newSAXParser();
        Handler handler = new Handler(bookModel, str2, z);
        newSAXParser.parse(new InputSource(new StringReader(str)), handler);
        handler.finish();
    }

    private static String stripIllegalXmlChars(String str) {
        int length = str.length();
        StringBuilder sb = null;
        for (int i = 0; i < length; i++) {
            char charAt = str.charAt(i);
            if (!(charAt >= ' ' || charAt == '\t' || charAt == '\n' || charAt == '\r') || charAt == 65534 || charAt == 65535) {
                if (sb == null) {
                    sb = new StringBuilder(length);
                    sb.append((CharSequence) str, 0, i);
                }
            } else if (sb != null) {
                sb.append(charAt);
            }
        }
        return sb == null ? str : sb.toString();
    }

    private static final class Handler extends DefaultHandler {
        private final String bookId;
        private final boolean metadataOnly;
        private final BookModel model;
        private boolean inTitleInfo = false;
        private boolean inPublishInfo = false;
        private boolean inAuthor = false;
        private boolean inAnnotation = false;
        private boolean inCoverpage = false;
        private String coverId = "";
        private String curFirst = "";
        private String curMid = "";
        private String curLast = "";
        private String curNick = "";
        private final List<String> authors = new ArrayList();
        private final Set<String> genreLabels = new LinkedHashSet();
        private final StringBuilder metaBuf = new StringBuilder();
        private final StringBuilder annotationBuf = new StringBuilder();
        private int bodyIndex = -1;
        private boolean inMainBody = false;
        private boolean inNotesBody = false;
        private int sectionDepth = 0;
        private final StringBuilder chapterHtml = new StringBuilder();
        private String currentChapterTitle = "";
        private String currentChapterId = "";
        private boolean inTitle = false;
        private boolean inBodyTitle = false;
        private final StringBuilder titleBuf = new StringBuilder();
        private int titleTargetDepth = 0;
        private int subHeadingCounter = 0;
        private final StringBuilder bodyIntroHtml = new StringBuilder();
        private String curNoteId = "";
        private final StringBuilder noteBuf = new StringBuilder();
        private boolean inBinary = false;
        private String curBinId = "";
        private String curBinType = "";
        private final StringBuilder binBuf = new StringBuilder();

        Handler(BookModel bookModel, String str, boolean z) {
            this.model = bookModel;
            this.bookId = str;
            this.metadataOnly = z;
        }

        private static String tagName(String str, String str2) {
            if (str != null && !str.isEmpty()) {
                return str.toLowerCase(Locale.ROOT);
            }
            int indexOf = str2.indexOf(58);
            if (indexOf >= 0) {
                str2 = str2.substring(indexOf + 1);
            }
            return str2.toLowerCase(Locale.ROOT);
        }

        private static String findHref(Attributes attributes) {
            for (int i = 0; i < attributes.getLength(); i++) {
                String localName = attributes.getLocalName(i);
                String qName = attributes.getQName(i);
                if ("href".equalsIgnoreCase(localName) || qName.toLowerCase(Locale.ROOT).endsWith(":href") || "href".equalsIgnoreCase(qName)) {
                    return attributes.getValue(i);
                }
            }
            return "";
        }

        private static String cleanRef(String str) {
            if (str == null) {
                return "";
            }
            String trim = str.trim();
            return trim.startsWith("#") ? trim.substring(1) : trim;
        }

        @Override // org.xml.sax.helpers.DefaultHandler, org.xml.sax.ContentHandler
        public void startElement(String str, String str2, String str3, Attributes attributes) {
            String str4;
            String str5;
            String str6;
            String tagName = tagName(str2, str3);
            if ("title-info".equals(tagName)) {
                this.inTitleInfo = true;
                return;
            }
            if ("publish-info".equals(tagName)) {
                this.inPublishInfo = true;
                return;
            }
            if (this.inTitleInfo) {
                if ("author".equals(tagName)) {
                    this.inAuthor = true;
                    this.curNick = "";
                    this.curLast = "";
                    this.curMid = "";
                    this.curFirst = "";
                    return;
                }
                if ("annotation".equals(tagName)) {
                    this.inAnnotation = true;
                    return;
                }
                if ("coverpage".equals(tagName)) {
                    this.inCoverpage = true;
                    return;
                }
                if (this.inCoverpage && "image".equals(tagName)) {
                    String cleanRef = cleanRef(findHref(attributes));
                    if (cleanRef.isEmpty() || !this.coverId.isEmpty()) {
                        return;
                    }
                    this.coverId = cleanRef;
                    return;
                }
                if ("sequence".equals(tagName)) {
                    String value = attributes.getValue("name");
                    if (value == null || value.trim().isEmpty() || !this.model.series.isEmpty()) {
                        return;
                    }
                    this.model.series = value.trim();
                    String value2 = attributes.getValue("number");
                    if (value2 != null) {
                        try {
                            this.model.seriesIndex = Double.parseDouble(value2.trim().replace(',', '.'));
                            return;
                        } catch (Exception unused) {
                            return;
                        }
                    }
                    return;
                }
                if ("book-title".equals(tagName) || "genre".equals(tagName) || "lang".equals(tagName) || "first-name".equals(tagName) || "middle-name".equals(tagName) || "last-name".equals(tagName) || "nickname".equals(tagName) || "date".equals(tagName)) {
                    this.metaBuf.setLength(0);
                    return;
                } else {
                    if (this.inAnnotation && "p".equals(tagName) && this.annotationBuf.length() > 0) {
                        this.annotationBuf.append("\n");
                        return;
                    }
                    return;
                }
            }
            if (this.inPublishInfo) {
                if ("publisher".equals(tagName) || "year".equals(tagName)) {
                    this.metaBuf.setLength(0);
                    return;
                }
                return;
            }
            if ("binary".equals(tagName)) {
                this.curBinId = attributes.getValue("id");
                String value3 = attributes.getValue("content-type");
                this.curBinType = value3;
                if (this.curBinId == null) {
                    this.curBinId = "";
                }
                if (value3 == null) {
                    this.curBinType = "image/jpeg";
                }
                if (!this.metadataOnly || (!this.coverId.isEmpty() && this.coverId.equals(this.curBinId))) {
                    this.inBinary = true;
                    this.binBuf.setLength(0);
                    return;
                }
                return;
            }
            if (this.metadataOnly) {
                return;
            }
            if ("body".equals(tagName)) {
                this.bodyIndex++;
                String value4 = attributes.getValue("name");
                if (value4 != null && (value4.toLowerCase(Locale.ROOT).contains("note") || value4.toLowerCase(Locale.ROOT).contains("comment"))) {
                    this.inNotesBody = true;
                    this.inMainBody = false;
                } else {
                    this.inMainBody = true;
                    this.inNotesBody = false;
                    this.bodyIntroHtml.setLength(0);
                }
                this.sectionDepth = 0;
                return;
            }
            if (this.inNotesBody) {
                if ("section".equals(tagName)) {
                    String value5 = attributes.getValue("id");
                    if (value5 == null || value5.isEmpty()) {
                        return;
                    }
                    this.curNoteId = value5;
                    this.noteBuf.setLength(0);
                    return;
                }
                if (this.curNoteId.isEmpty()) {
                    return;
                }
                if ("title".equals(tagName)) {
                    this.noteBuf.append("<strong>");
                    return;
                }
                if ("p".equals(tagName)) {
                    this.noteBuf.append("<p>");
                    return;
                } else if ("emphasis".equals(tagName)) {
                    this.noteBuf.append("<em>");
                    return;
                } else {
                    if ("strong".equals(tagName)) {
                        this.noteBuf.append("<strong>");
                        return;
                    }
                    return;
                }
            }
            if (this.inMainBody) {
                if ("section".equals(tagName)) {
                    this.sectionDepth++;
                    String value6 = attributes.getValue("id");
                    if (this.sectionDepth == 1) {
                        this.chapterHtml.setLength(0);
                        if (this.bodyIntroHtml.length() > 0 && this.model.chapters.isEmpty()) {
                            this.chapterHtml.append((CharSequence) this.bodyIntroHtml);
                            this.bodyIntroHtml.setLength(0);
                        }
                        this.currentChapterTitle = "";
                        if (value6 == null || value6.isEmpty()) {
                            str6 = "sec-" + this.model.chapters.size();
                        } else {
                            str6 = value6;
                        }
                        this.currentChapterId = str6;
                        if (value6 == null || value6.isEmpty()) {
                            return;
                        }
                        this.model.anchorToChapter.put(value6, String.valueOf(this.model.chapters.size()));
                        StringBuilder sb = this.chapterHtml;
                        sb.append("<span id=\"");
                        sb.append(IoUtils.escapeHtml(value6));
                        sb.append("\"></span>");
                        return;
                    }
                    this.chapterHtml.append("<section class=\"fb2-sub\"");
                    if (value6 != null && !value6.isEmpty()) {
                        this.model.anchorToChapter.put(value6, String.valueOf(this.model.chapters.size()));
                        StringBuilder sb2 = this.chapterHtml;
                        sb2.append(" id=\"");
                        sb2.append(IoUtils.escapeHtml(value6));
                        sb2.append("\"");
                    }
                    this.chapterHtml.append(">");
                    return;
                }
                StringBuilder sb3 = this.sectionDepth == 0 ? this.bodyIntroHtml : this.chapterHtml;
                String value7 = attributes.getValue("id");
                if (value7 == null || value7.isEmpty()) {
                    str4 = "";
                    str5 = str4;
                } else {
                    str4 = "";
                    str5 = " id=\"" + IoUtils.escapeHtml(value7) + "\"";
                }
                if (value7 != null && !value7.isEmpty() && this.sectionDepth >= 1) {
                    this.model.anchorToChapter.put(value7, String.valueOf(this.model.chapters.size()));
                }
                if ("title".equals(tagName)) {
                    this.inTitle = true;
                    int i = this.sectionDepth;
                    this.inBodyTitle = i == 0;
                    this.titleTargetDepth = i;
                    this.titleBuf.setLength(0);
                    return;
                }
                if ("subtitle".equals(tagName)) {
                    sb3.append("<h4 class=\"fb2-subtitle\"");
                    sb3.append(str5);
                    sb3.append(">");
                    return;
                }
                if ("epigraph".equals(tagName)) {
                    sb3.append("<blockquote class=\"fb2-epigraph\"");
                    sb3.append(str5);
                    sb3.append(">");
                    return;
                }
                if ("cite".equals(tagName)) {
                    sb3.append("<blockquote class=\"fb2-cite\"");
                    sb3.append(str5);
                    sb3.append(">");
                    return;
                }
                if ("poem".equals(tagName)) {
                    sb3.append("<div class=\"fb2-poem\"");
                    sb3.append(str5);
                    sb3.append(">");
                    return;
                }
                if ("stanza".equals(tagName)) {
                    sb3.append("<div class=\"fb2-stanza\">");
                    return;
                }
                if ("v".equals(tagName)) {
                    sb3.append("<p class=\"fb2-verse\">");
                    return;
                }
                if ("text-author".equals(tagName)) {
                    sb3.append("<p class=\"fb2-text-author\">");
                    return;
                }
                if ("date".equals(tagName)) {
                    sb3.append("<p class=\"fb2-date\">");
                    return;
                }
                if ("p".equals(tagName)) {
                    if (this.inTitle) {
                        if (this.titleBuf.length() > 0) {
                            this.titleBuf.append(" — ");
                            return;
                        }
                        return;
                    } else {
                        sb3.append("<p");
                        sb3.append(str5);
                        sb3.append(">");
                        return;
                    }
                }
                if ("empty-line".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb3.append("<div class=\"fb2-break\" aria-hidden=\"true\"></div>");
                    return;
                }
                if ("emphasis".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb3.append("<em>");
                    return;
                }
                if ("strong".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb3.append("<strong>");
                    return;
                }
                if ("strikethrough".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb3.append("<del>");
                    return;
                }
                if ("sup".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb3.append("<sup>");
                    return;
                }
                if ("sub".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb3.append("<sub>");
                    return;
                }
                if ("code".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb3.append("<code>");
                    return;
                }
                if ("a".equals(tagName)) {
                    String findHref = findHref(attributes);
                    String value8 = attributes.getValue("type");
                    String cleanRef2 = cleanRef(findHref);
                    if (this.inTitle) {
                        return;
                    }
                    if ("note".equalsIgnoreCase(value8) || findHref.startsWith("#")) {
                        sb3.append("<a href=\"#\" class=\"lista-note-ref\" data-lista-note=\"");
                        sb3.append(IoUtils.escapeHtml(cleanRef2));
                        sb3.append("\">");
                        return;
                    } else {
                        if (findHref.startsWith("http://") || findHref.startsWith("https://")) {
                            sb3.append("<a href=\"");
                            sb3.append(IoUtils.escapeHtml(findHref));
                            sb3.append("\" rel=\"noopener\">");
                            return;
                        }
                        sb3.append("<span>");
                        return;
                    }
                }
                if ("image".equals(tagName)) {
                    String cleanRef3 = cleanRef(findHref(attributes));
                    if (cleanRef3.isEmpty() || this.inTitle) {
                        return;
                    }
                    String value9 = attributes.getValue("alt");
                    String value10 = attributes.getValue("title");
                    String buildAssetUrl = Fb2Parser.buildAssetUrl(this.bookId, cleanRef3);
                    sb3.append("<figure class=\"fb2-figure\"><img loading=\"lazy\" src=\"");
                    sb3.append(IoUtils.escapeHtml(buildAssetUrl));
                    sb3.append("\" alt=\"");
                    sb3.append(IoUtils.escapeHtml(value9 == null ? str4 : value9));
                    sb3.append("\">");
                    if (value10 != null && !value10.trim().isEmpty()) {
                        sb3.append("<figcaption>");
                        sb3.append(IoUtils.escapeHtml(value10.trim()));
                        sb3.append("</figcaption>");
                    }
                    sb3.append("</figure>");
                    return;
                }
                if ("table".equals(tagName)) {
                    sb3.append("<div class=\"table-scroll\"><table>");
                    return;
                }
                if ("tr".equals(tagName)) {
                    sb3.append("<tr>");
                } else if ("th".equals(tagName)) {
                    sb3.append("<th>");
                } else if ("td".equals(tagName)) {
                    sb3.append("<td>");
                }
            }
        }

        @Override // org.xml.sax.helpers.DefaultHandler, org.xml.sax.ContentHandler
        public void characters(char[] cArr, int i, int i2) {
            if (this.inBinary) {
                this.binBuf.append(cArr, i, i2);
                return;
            }
            if (this.inTitleInfo) {
                if (this.inAnnotation) {
                    this.annotationBuf.append(cArr, i, i2);
                    return;
                } else {
                    this.metaBuf.append(cArr, i, i2);
                    return;
                }
            }
            if (this.inPublishInfo) {
                this.metaBuf.append(cArr, i, i2);
                return;
            }
            if (this.metadataOnly) {
                return;
            }
            if (this.inNotesBody) {
                if (this.curNoteId.isEmpty()) {
                    return;
                }
                this.noteBuf.append(IoUtils.escapeHtml(new String(cArr, i, i2)));
            } else if (this.inMainBody) {
                if (this.inTitle) {
                    this.titleBuf.append(cArr, i, i2);
                } else {
                    (this.sectionDepth == 0 ? this.bodyIntroHtml : this.chapterHtml).append(IoUtils.escapeHtml(new String(cArr, i, i2)));
                }
            }
        }

        @Override // org.xml.sax.helpers.DefaultHandler, org.xml.sax.ContentHandler
        public void endElement(String str, String str2, String str3) {
            String tagName = tagName(str2, str3);
            if ("binary".equals(tagName)) {
                if (this.inBinary) {
                    byte[] decodeBase64 = Fb2Parser.decodeBase64(this.binBuf.toString());
                    if (decodeBase64.length > 0) {
                        if (!this.coverId.isEmpty() && this.coverId.equals(this.curBinId)) {
                            this.model.coverBytes = decodeBase64;
                        }
                        if (!this.metadataOnly) {
                            Map<String, BookModel.BinaryAsset> map = this.model.binaries;
                            String str4 = this.curBinId;
                            map.put(str4, new BookModel.BinaryAsset(str4, this.curBinType, decodeBase64));
                        }
                    }
                    this.binBuf.setLength(0);
                    this.inBinary = false;
                    return;
                }
                return;
            }
            if (this.inTitleInfo) {
                if ("title-info".equals(tagName)) {
                    this.inTitleInfo = false;
                } else if ("annotation".equals(tagName)) {
                    this.inAnnotation = false;
                    this.model.description = this.annotationBuf.toString().replaceAll("[ \\t]+", " ").replaceAll("\\n{3,}", "\n\n").trim();
                } else if ("coverpage".equals(tagName)) {
                    this.inCoverpage = false;
                } else if ("book-title".equals(tagName)) {
                    String trim = this.metaBuf.toString().replaceAll("\\s+", " ").trim();
                    if (!trim.isEmpty() && this.model.title.isEmpty()) {
                        this.model.title = trim;
                    }
                } else if ("genre".equals(tagName)) {
                    String lowerCase = this.metaBuf.toString().trim().toLowerCase(Locale.ROOT);
                    if (!lowerCase.isEmpty()) {
                        String str5 = (String) Fb2Parser.GENRES.get(lowerCase);
                        Set<String> set = this.genreLabels;
                        if (str5 != null) {
                            lowerCase = str5;
                        }
                        set.add(lowerCase);
                    }
                } else if ("lang".equals(tagName)) {
                    String trim2 = this.metaBuf.toString().trim();
                    if (!trim2.isEmpty()) {
                        this.model.language = trim2;
                    }
                } else if ("date".equals(tagName)) {
                    String trim3 = this.metaBuf.toString().trim();
                    if (!trim3.isEmpty() && this.model.pubYear.isEmpty()) {
                        this.model.pubYear = trim3;
                    }
                } else if (this.inAuthor) {
                    String trim4 = this.metaBuf.toString().trim();
                    if ("first-name".equals(tagName)) {
                        this.curFirst = trim4;
                    } else if ("middle-name".equals(tagName)) {
                        this.curMid = trim4;
                    } else if ("last-name".equals(tagName)) {
                        this.curLast = trim4;
                    } else if ("nickname".equals(tagName)) {
                        this.curNick = trim4;
                    } else if ("author".equals(tagName)) {
                        this.inAuthor = false;
                        String joinNonEmpty = Fb2Parser.joinNonEmpty(" ", this.curFirst, this.curMid, this.curLast);
                        if (joinNonEmpty.isEmpty()) {
                            joinNonEmpty = this.curNick;
                        }
                        if (!joinNonEmpty.isEmpty() && !this.authors.contains(joinNonEmpty)) {
                            this.authors.add(joinNonEmpty);
                        }
                    }
                }
                this.metaBuf.setLength(0);
                return;
            }
            if (this.inPublishInfo) {
                if ("publish-info".equals(tagName)) {
                    this.inPublishInfo = false;
                } else if ("publisher".equals(tagName)) {
                    String trim5 = this.metaBuf.toString().trim();
                    if (!trim5.isEmpty()) {
                        this.model.publisher = trim5;
                    }
                } else if ("year".equals(tagName)) {
                    String trim6 = this.metaBuf.toString().trim();
                    if (!trim6.isEmpty()) {
                        this.model.pubYear = trim6;
                    }
                }
                this.metaBuf.setLength(0);
                return;
            }
            if (this.metadataOnly) {
                return;
            }
            if ("body".equals(tagName)) {
                if (this.inMainBody && this.bodyIntroHtml.length() > 0 && this.model.chapters.isEmpty()) {
                    this.model.chapters.add(new BookModel.Chapter(0, "intro", this.model.title.isEmpty() ? "Начало" : this.model.title, this.bodyIntroHtml.toString()));
                    this.bodyIntroHtml.setLength(0);
                }
                this.inMainBody = false;
                this.inNotesBody = false;
                return;
            }
            if (this.inNotesBody) {
                if ("section".equals(tagName) && !this.curNoteId.isEmpty()) {
                    String trim7 = this.noteBuf.toString().trim();
                    if (!trim7.isEmpty()) {
                        this.model.footnotes.put(this.curNoteId, trim7);
                    }
                    this.curNoteId = "";
                    this.noteBuf.setLength(0);
                    return;
                }
                if (this.curNoteId.isEmpty()) {
                    return;
                }
                if ("title".equals(tagName)) {
                    this.noteBuf.append("</strong> ");
                    return;
                }
                if ("p".equals(tagName)) {
                    this.noteBuf.append("</p>");
                    return;
                } else if ("emphasis".equals(tagName)) {
                    this.noteBuf.append("</em>");
                    return;
                } else {
                    if ("strong".equals(tagName)) {
                        this.noteBuf.append("</strong>");
                        return;
                    }
                    return;
                }
            }
            if (this.inMainBody) {
                if ("section".equals(tagName)) {
                    int i = this.sectionDepth;
                    int i2 = 1;
                    if (i == 1) {
                        int size = this.model.chapters.size();
                        String str6 = this.currentChapterTitle;
                        if (str6.isEmpty()) {
                            if (size != 0 || this.model.title.isEmpty()) {
                                str6 = "Глава " + (size + 1);
                            } else {
                                str6 = this.model.title;
                            }
                        }
                        String trim8 = this.chapterHtml.toString().trim();
                        if (!trim8.isEmpty()) {
                            this.model.chapters.add(new BookModel.Chapter(size, this.currentChapterId, str6, trim8));
                            if (this.model.toc.isEmpty() || this.model.toc.get(this.model.toc.size() - 1).chapterIndex != size || this.model.toc.get(this.model.toc.size() - 1).level > 0) {
                                this.model.toc.add(new BookModel.TocItem(str6, size, 0, ""));
                            }
                        }
                        this.chapterHtml.setLength(0);
                        i2 = 1;
                    } else if (i > 1) {
                        this.chapterHtml.append("</section>");
                    }
                    this.sectionDepth = Math.max(0, this.sectionDepth - i2);
                    return;
                }
                StringBuilder sb = this.sectionDepth == 0 ? this.bodyIntroHtml : this.chapterHtml;
                if ("title".equals(tagName)) {
                    this.inTitle = false;
                    String trim9 = this.titleBuf.toString().replaceAll("\\s+", " ").trim();
                    if (!trim9.isEmpty()) {
                        if (this.inBodyTitle) {
                            sb.append("<h1 class=\"book-head-title\">");
                            sb.append(IoUtils.escapeHtml(trim9));
                            sb.append("</h1>");
                        } else if (this.titleTargetDepth == 1 && this.currentChapterTitle.isEmpty()) {
                            this.currentChapterTitle = trim9;
                            this.model.toc.add(new BookModel.TocItem(trim9, this.model.chapters.size(), 0, ""));
                            sb.append("<h2 class=\"chapter-title\">");
                            sb.append(IoUtils.escapeHtml(trim9));
                            sb.append("</h2>");
                        } else {
                            StringBuilder sb2 = new StringBuilder();
                            sb2.append("sub-");
                            int i3 = this.subHeadingCounter + 1;
                            this.subHeadingCounter = i3;
                            sb2.append(i3);
                            String sb3 = sb2.toString();
                            int min = Math.min(4, Math.max(2, this.titleTargetDepth + 1));
                            sb.append("<h");
                            sb.append(min);
                            sb.append(" id=\"");
                            sb.append(sb3);
                            sb.append("\">");
                            sb.append(IoUtils.escapeHtml(trim9));
                            sb.append("</h");
                            sb.append(min);
                            sb.append(">");
                            if (this.titleTargetDepth <= 3) {
                                this.model.toc.add(new BookModel.TocItem(trim9, this.model.chapters.size(), this.titleTargetDepth - 1, sb3));
                            }
                        }
                    }
                    this.titleBuf.setLength(0);
                    this.inBodyTitle = false;
                    return;
                }
                if ("subtitle".equals(tagName)) {
                    sb.append("</h4>");
                    return;
                }
                if ("epigraph".equals(tagName) || "cite".equals(tagName)) {
                    sb.append("</blockquote>");
                    return;
                }
                if ("poem".equals(tagName) || "stanza".equals(tagName)) {
                    sb.append("</div>");
                    return;
                }
                if ("v".equals(tagName) || "text-author".equals(tagName) || "date".equals(tagName)) {
                    sb.append("</p>");
                    return;
                }
                if ("p".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb.append("</p>");
                    return;
                }
                if ("emphasis".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb.append("</em>");
                    return;
                }
                if ("strong".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb.append("</strong>");
                    return;
                }
                if ("strikethrough".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb.append("</del>");
                    return;
                }
                if ("sup".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb.append("</sup>");
                    return;
                }
                if ("sub".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb.append("</sub>");
                    return;
                }
                if ("code".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb.append("</code>");
                    return;
                }
                if ("a".equals(tagName)) {
                    if (this.inTitle) {
                        return;
                    }
                    sb.append("</a>");
                } else {
                    if ("table".equals(tagName)) {
                        sb.append("</table></div>");
                        return;
                    }
                    if ("tr".equals(tagName)) {
                        sb.append("</tr>");
                    } else if ("th".equals(tagName)) {
                        sb.append("</th>");
                    } else if ("td".equals(tagName)) {
                        sb.append("</td>");
                    }
                }
            }
        }

        void finish() {
            if (!this.authors.isEmpty()) {
                this.model.author = Fb2Parser.joinList(", ", this.authors);
            }
            if (!this.genreLabels.isEmpty()) {
                this.model.genres = Fb2Parser.joinList(", ", new ArrayList(this.genreLabels));
            }
            if (this.model.coverBytes != null || this.model.binaries.isEmpty()) {
                return;
            }
            for (BookModel.BinaryAsset binaryAsset : this.model.binaries.values()) {
                if (binaryAsset.contentType != null && binaryAsset.contentType.startsWith("image/") && binaryAsset.data.length > 512) {
                    this.model.coverBytes = binaryAsset.data;
                    return;
                }
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String buildAssetUrl(String str, String str2) {
        try {
            return "https://appassets.lista.app/asset/" + str + "/" + URLEncoder.encode(str2, "UTF-8").replace("+", "%20");
        } catch (Exception unused) {
            return "https://appassets.lista.app/asset/" + str + "/" + str2;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String joinNonEmpty(String str, String... strArr) {
        StringBuilder sb = new StringBuilder();
        for (String str2 : strArr) {
            if (str2 != null && !str2.trim().isEmpty()) {
                if (sb.length() > 0) {
                    sb.append(str);
                }
                sb.append(str2.trim());
            }
        }
        return sb.toString();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String joinList(String str, List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String str2 : list) {
            if (sb.length() > 0) {
                sb.append(str);
            }
            sb.append(str2);
        }
        return sb.toString();
    }

    public static byte[] decodeBase64(String str) {
        int i = 0;
        if (str == null || str.isEmpty()) {
            return new byte[0];
        }
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream((str.length() * 3) / 4);
        int i2 = 0;
        int i3 = 0;
        for (int i4 = 0; i4 < str.length(); i4++) {
            char charAt = str.charAt(i4);
            if (charAt >= 'A' && charAt <= 'Z') {
                i = charAt - 'A';
            } else if (charAt >= 'a' && charAt <= 'z') {
                i = (charAt - 'a') + 26;
            } else if (charAt >= '0' && charAt <= '9') {
                i = (charAt - '0') + 52;
            } else if (charAt == '+') {
                i = 62;
            } else if (charAt == '/') {
                i = 63;
            } else {
                if (charAt == '=') {
                    break;
                }
            }
            i2 = (i2 << 6) | i;
            i3 += 6;
            if (i3 >= 8) {
                i3 -= 8;
                byteArrayOutputStream.write((i2 >> i3) & 255);
            }
        }
        return byteArrayOutputStream.toByteArray();
    }
}
