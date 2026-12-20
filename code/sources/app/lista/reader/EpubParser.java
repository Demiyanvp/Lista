package app.lista.reader;

import app.lista.reader.BookModel;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/* loaded from: classes.dex */
public final class EpubParser {
    private static final int MAX_ENTRY_BYTES = 12582912;
    private static final Pattern BODY_RE = Pattern.compile("<body[^>]*>(.*)</body>", 34);
    private static final Pattern TITLE_RE = Pattern.compile("<title[^>]*>(.*?)</title>", 34);
    private static final Pattern H_TAG_RE = Pattern.compile("<h[1-3][^>]*>(.*?)</h[1-3]>", 34);
    private static final Pattern DANGER_BLOCK_RE = Pattern.compile("<(script|style|iframe|object|embed|form|link|meta|noscript|audio|video)[^>]*>.*?</\\1>|<(script|link|meta|iframe|embed|base)[^>]*/?>", 34);
    private static final Pattern EVENT_ATTR_RE = Pattern.compile("\\s+on[a-z]+\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[^\\s>]+)", 2);
    private static final Pattern JS_PROTO_RE = Pattern.compile("(href|src)\\s*=\\s*([\"'])\\s*javascript:[^\"']*\\2", 2);
    private static final Pattern IMG_SRC_RE = Pattern.compile("(<(?:img|image)\\b[^>]*?\\b(?:src|xlink:href|href)\\s*=\\s*[\"'])([^\"']+)([\"'])", 2);
    private static final Pattern ANCHOR_HREF_RE = Pattern.compile("<a\\b([^>]*?)\\bhref\\s*=\\s*([\"'])([^\"']+)\\2([^>]*)>", 2);
    private static final Pattern ASIDE_NOTE_RE = Pattern.compile("<(?:aside|div|li|p)\\b[^>]*\\bid\\s*=\\s*[\"']([^\"']+)[\"'][^>]*epub:type\\s*=\\s*[\"'][^\"']*(?:footnote|endnote|rearnote|note)[^\"']*[\"'][^>]*>(.*?)</(?:aside|div|li|p)>", 34);
    private static final Pattern ASIDE_NOTE_REV_RE = Pattern.compile("<(?:aside|div|li|p)\\b[^>]*epub:type\\s*=\\s*[\"'][^\"']*(?:footnote|endnote|rearnote|note)[^\"']*[\"'][^>]*\\bid\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</(?:aside|div|li|p)>", 34);

    private EpubParser() {
    }

    public static BookModel parseFile(File file, String str, boolean z) throws IOException {
        BookModel bookModel;
        byte[] readZipEntry;
        byte[] readZipEntry2;
        ManifestItem manifestItem;
        BookModel bookModel2;
        NodeList nodeList;
        BookModel bookModel3 = new BookModel();
        bookModel3.format = "epub";
        bookModel3.renderKind = "reflow";
        ZipFile zipFile = new ZipFile(file);
        try {
            Map<String, ZipEntry> buildEntryIndex = buildEntryIndex(zipFile);
            String findOpfPath = findOpfPath(zipFile, buildEntryIndex);
            if (findOpfPath == null) {
                throw new IOException("В EPUB не найден файл пакета (OPF)");
            }
            String parentDir = parentDir(findOpfPath);
            byte[] readZipEntry3 = readZipEntry(zipFile, buildEntryIndex, findOpfPath);
            if (readZipEntry3 == null) {
                throw new IOException("Не удалось прочитать OPF");
            }
            try {
                Document parseXmlDom = parseXmlDom(CharsetDetector.decodeXml(readZipEntry3));
                ArrayList arrayList = new ArrayList();
                LinkedHashSet linkedHashSet = new LinkedHashSet();
                NodeList elementsByTagName = parseXmlDom.getElementsByTagName("*");
                String str2 = "";
                int i = 0;
                String str3 = "";
                int i2 = 0;
                while (i2 < elementsByTagName.getLength()) {
                    Element element = (Element) elementsByTagName.item(i2);
                    String localTag = localTag(element);
                    if ("title".equals(localTag) && isInMetadata(element)) {
                        String textOf = textOf(element);
                        if (!textOf.isEmpty() && bookModel3.title.isEmpty()) {
                            bookModel3.title = textOf;
                        }
                    } else if ("creator".equals(localTag) && isInMetadata(element)) {
                        String textOf2 = textOf(element);
                        if (!textOf2.isEmpty() && !arrayList.contains(textOf2)) {
                            arrayList.add(textOf2);
                        }
                    } else if ("description".equals(localTag) && isInMetadata(element)) {
                        String stripHtmlTags = IoUtils.stripHtmlTags(textOf(element));
                        if (!stripHtmlTags.isEmpty() && bookModel3.description.isEmpty()) {
                            bookModel3.description = stripHtmlTags;
                        }
                    } else if ("language".equals(localTag) && isInMetadata(element)) {
                        String textOf3 = textOf(element);
                        if (!textOf3.isEmpty()) {
                            bookModel3.language = textOf3;
                        }
                    } else if ("publisher".equals(localTag) && isInMetadata(element)) {
                        String textOf4 = textOf(element);
                        if (!textOf4.isEmpty() && bookModel3.publisher.isEmpty()) {
                            bookModel3.publisher = textOf4;
                        }
                    } else if ("date".equals(localTag) && isInMetadata(element)) {
                        String textOf5 = textOf(element);
                        if (!textOf5.isEmpty() && bookModel3.pubYear.isEmpty()) {
                            if (textOf5.length() >= 4) {
                                textOf5 = textOf5.substring(i, 4);
                            }
                            bookModel3.pubYear = textOf5;
                        }
                    } else if ("subject".equals(localTag) && isInMetadata(element)) {
                        String textOf6 = textOf(element);
                        if (!textOf6.isEmpty() && textOf6.length() < 60) {
                            linkedHashSet.add(textOf6);
                        }
                    } else if ("meta".equals(localTag) && isInMetadata(element)) {
                        String attribute = element.getAttribute("name");
                        String attribute2 = element.getAttribute("content");
                        String attribute3 = element.getAttribute("property");
                        if ("cover".equalsIgnoreCase(attribute) && !attribute2.isEmpty()) {
                            str3 = attribute2.trim();
                        } else if ("calibre:series".equalsIgnoreCase(attribute) && !attribute2.isEmpty()) {
                            bookModel3.series = attribute2.trim();
                        } else if ("calibre:series_index".equalsIgnoreCase(attribute) && !attribute2.isEmpty()) {
                            try {
                                bookModel3.seriesIndex = Double.parseDouble(attribute2.trim().replace(',', '.'));
                            } catch (Exception unused) {
                            }
                        } else if ("belongs-to-collection".equalsIgnoreCase(attribute3)) {
                            String textOf7 = textOf(element);
                            if (!textOf7.isEmpty() && bookModel3.series.isEmpty()) {
                                bookModel3.series = textOf7;
                            }
                        } else if ("group-position".equalsIgnoreCase(attribute3)) {
                            bookModel3.seriesIndex = Double.parseDouble(textOf(element).replace(',', '.'));
                        }
                    }
                    i2++;
                    i = 0;
                }
                bookModel3.author = join(arrayList, ", ");
                bookModel3.genres = join(new ArrayList(linkedHashSet), ", ");
                HashMap hashMap = new HashMap();
                String str4 = "";
                String str5 = str4;
                String str6 = str5;
                int i3 = 0;
                while (i3 < elementsByTagName.getLength()) {
                    Element element2 = (Element) elementsByTagName.item(i3);
                    String str7 = str2;
                    if ("item".equals(localTag(element2))) {
                        String attribute4 = element2.getAttribute("id");
                        String attribute5 = element2.getAttribute("href");
                        nodeList = elementsByTagName;
                        String attribute6 = element2.getAttribute("media-type");
                        bookModel2 = bookModel3;
                        String attribute7 = element2.getAttribute("properties");
                        if (!attribute4.isEmpty() && !attribute5.isEmpty()) {
                            String normalizePath = normalizePath(parentDir, decodeUri(attribute5));
                            hashMap.put(attribute4, new ManifestItem(attribute4, normalizePath, attribute6, attribute7));
                            if (attribute7 != null && attribute7.contains("cover-image") && str4.isEmpty()) {
                                str4 = normalizePath;
                            }
                            if (!str3.isEmpty() && str3.equals(attribute4) && attribute6.startsWith("image/")) {
                                str4 = normalizePath;
                            }
                            if (attribute7 != null && attribute7.contains("nav") && str5.isEmpty()) {
                                str5 = normalizePath;
                            }
                            if ("application/x-dtbncx+xml".equalsIgnoreCase(attribute6) && str6.isEmpty()) {
                                str6 = normalizePath;
                            }
                        }
                    } else {
                        bookModel2 = bookModel3;
                        nodeList = elementsByTagName;
                    }
                    i3++;
                    str2 = str7;
                    elementsByTagName = nodeList;
                    bookModel3 = bookModel2;
                }
                BookModel bookModel4 = bookModel3;
                NodeList nodeList2 = elementsByTagName;
                String str8 = str2;
                if (str4.isEmpty()) {
                    for (Object item : hashMap.values()) {
                        ManifestItem manifestItem2 = (ManifestItem) item;
                        if (manifestItem2.mediaType.startsWith("image/") && (manifestItem2.id.toLowerCase(Locale.ROOT).contains("cover") || manifestItem2.path.toLowerCase(Locale.ROOT).contains("cover"))) {
                            str4 = manifestItem2.path;
                            break;
                        }
                    }
                }
                if (str4.isEmpty()) {
                    bookModel = bookModel4;
                } else {
                    bookModel = bookModel4;
                    bookModel.coverBytes = readZipEntry(zipFile, buildEntryIndex, str4);
                }
                ArrayList arrayList2 = new ArrayList();
                HashMap hashMap2 = new HashMap();
                int i4 = 0;
                while (i4 < nodeList2.getLength()) {
                    NodeList nodeList3 = nodeList2;
                    Element element3 = (Element) nodeList3.item(i4);
                    if ("spine".equals(localTag(element3))) {
                        String attribute8 = element3.getAttribute("toc");
                        if (str6.isEmpty() && !attribute8.isEmpty() && hashMap.containsKey(attribute8)) {
                            str6 = ((ManifestItem) hashMap.get(attribute8)).path;
                        }
                    } else if ("itemref".equals(localTag(element3)) && (manifestItem = (ManifestItem) hashMap.get(element3.getAttribute("idref"))) != null) {
                        hashMap2.put(manifestItem.path.toLowerCase(Locale.ROOT), Integer.valueOf(arrayList2.size()));
                        arrayList2.add(manifestItem.path);
                    }
                    i4++;
                    nodeList2 = nodeList3;
                }
                if (z) {
                    int i5 = 0;
                    while (i5 < arrayList2.size()) {
                        String str9 = str8;
                        bookModel.chapters.add(new BookModel.Chapter(i5, "sp-" + i5, str9, str9));
                        i5++;
                        str8 = str9;
                    }
                    return bookModel;
                }
                for (int i6 = 0; i6 < arrayList2.size(); i6++) {
                    String str10 = (String) arrayList2.get(i6);
                    byte[] readZipEntry4 = readZipEntry(zipFile, buildEntryIndex, str10);
                    if (readZipEntry4 != null) {
                        String decodeHtml = CharsetDetector.decodeHtml(readZipEntry4);
                        String extractChapterTitle = extractChapterTitle(decodeHtml);
                        extractInlineFootnotes(decodeHtml, bookModel.footnotes);
                        String sanitizeChapterHtml = sanitizeChapterHtml(extractBody(decodeHtml), parentDir(str10), str, hashMap2);
                        BookModel.Chapter chapter = new BookModel.Chapter(bookModel.chapters.size(), "sp-" + i6, extractChapterTitle, sanitizeChapterHtml);
                        chapter.sourcePath = str10;
                        hashMap2.put(str10.toLowerCase(Locale.ROOT), Integer.valueOf(chapter.index));
                        bookModel.chapters.add(chapter);
                    }
                }
                if (!str5.isEmpty() && (readZipEntry2 = readZipEntry(zipFile, buildEntryIndex, str5)) != null) {
                    parseNavToc(CharsetDetector.decodeHtml(readZipEntry2), parentDir(str5), hashMap2, bookModel);
                }
                if (bookModel.toc.isEmpty() && !str6.isEmpty() && (readZipEntry = readZipEntry(zipFile, buildEntryIndex, str6)) != null) {
                    parseNcxToc(CharsetDetector.decodeXml(readZipEntry), parentDir(str6), hashMap2, bookModel);
                }
                for (BookModel.TocItem tocItem : bookModel.toc) {
                    if (tocItem.chapterIndex >= 0 && tocItem.chapterIndex < bookModel.chapters.size()) {
                        BookModel.Chapter chapter2 = bookModel.chapters.get(tocItem.chapterIndex);
                        if (chapter2.title.isEmpty() && !tocItem.title.isEmpty()) {
                            chapter2.title = tocItem.title;
                        }
                    }
                }
                bookModel.recomputeStats();
                if (bookModel.chapters.isEmpty()) {
                    bookModel.chapters.add(new BookModel.Chapter(0, "ch-0", bookModel.title, "<p>EPUB не содержит читаемых глав.</p>"));
                    bookModel.recomputeStats();
                }
                return bookModel;
            } catch (Exception e) {
                throw new IOException("Повреждённый OPF в EPUB: " + e.getMessage(), e);
            }
        } finally {
            IoUtils.closeQuietly(zipFile);
        }
    }

    public static byte[] readAssetBytes(File file, String str) throws IOException {
        ZipFile zipFile = new ZipFile(file);
        try {
            return readZipEntry(zipFile, buildEntryIndex(zipFile), str);
        } finally {
            IoUtils.closeQuietly(zipFile);
        }
    }

    private static void parseNavToc(String str, String str2, Map<String, Integer> map, BookModel bookModel) {
        try {
            Matcher matcher = Pattern.compile("<nav\\b[^>]*toc[^>]*>(.*?)</nav>", 34).matcher(str);
            if (matcher.find()) {
                str = matcher.group(1);
            }
            Matcher matcher2 = Pattern.compile("<a\\b[^>]*href\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", 34).matcher(str);
            while (matcher2.find()) {
                String decodeUri = decodeUri(matcher2.group(1).trim());
                String stripHtmlTags = IoUtils.stripHtmlTags(matcher2.group(2));
                if (!stripHtmlTags.isEmpty()) {
                    String[] splitAnchor = splitAnchor(decodeUri);
                    Integer num = map.get(normalizePath(str2, splitAnchor[0]).toLowerCase(Locale.ROOT));
                    if (num != null) {
                        bookModel.toc.add(new BookModel.TocItem(stripHtmlTags, num.intValue(), 0, splitAnchor[1]));
                    }
                }
            }
        } catch (Exception unused) {
        }
    }

    private static void parseNcxToc(String str, String str2, Map<String, Integer> map, BookModel bookModel) {
        try {
            NodeList elementsByTagName = parseXmlDom(str).getElementsByTagName("*");
            for (int i = 0; i < elementsByTagName.getLength(); i++) {
                Element element = (Element) elementsByTagName.item(i);
                if ("navMap".equalsIgnoreCase(localTag(element))) {
                    walkNavPoints(element, str2, map, bookModel, 0);
                    return;
                }
            }
        } catch (Exception unused) {
        }
    }

    private static void walkNavPoints(Element element, String str, Map<String, Integer> map, BookModel bookModel, int i) {
        NodeList childNodes = element.getChildNodes();
        for (int i2 = 0; i2 < childNodes.getLength(); i2++) {
            Node item = childNodes.item(i2);
            if (item instanceof Element) {
                Element element2 = (Element) item;
                if ("navPoint".equalsIgnoreCase(localTag(element2))) {
                    NodeList childNodes2 = element2.getChildNodes();
                    String str2 = "";
                    String str3 = "";
                    for (int i3 = 0; i3 < childNodes2.getLength(); i3++) {
                        Node item2 = childNodes2.item(i3);
                        if (item2 instanceof Element) {
                            Element element3 = (Element) item2;
                            String localTag = localTag(element3);
                            if ("navLabel".equalsIgnoreCase(localTag)) {
                                str2 = textOf(element3);
                            } else if ("content".equalsIgnoreCase(localTag)) {
                                str3 = element3.getAttribute("src");
                            }
                        }
                    }
                    if (!str2.isEmpty() && !str3.isEmpty()) {
                        String[] splitAnchor = splitAnchor(decodeUri(str3));
                        Integer num = map.get(normalizePath(str, splitAnchor[0]).toLowerCase(Locale.ROOT));
                        if (num != null) {
                            bookModel.toc.add(new BookModel.TocItem(str2, num.intValue(), Math.min(i, 3), splitAnchor[1]));
                        }
                    }
                    walkNavPoints(element2, str, map, bookModel, i + 1);
                }
            }
        }
    }

    private static void extractInlineFootnotes(String str, Map<String, String> map) {
        Matcher matcher = ASIDE_NOTE_RE.matcher(str);
        while (matcher.find()) {
            String group = matcher.group(1);
            String stripHtmlTags = IoUtils.stripHtmlTags(matcher.group(2));
            if (!group.isEmpty() && !stripHtmlTags.isEmpty()) {
                map.put(group, "<p>" + IoUtils.escapeHtml(stripHtmlTags) + "</p>");
            }
        }
        Matcher matcher2 = ASIDE_NOTE_REV_RE.matcher(str);
        while (matcher2.find()) {
            String group2 = matcher2.group(1);
            String stripHtmlTags2 = IoUtils.stripHtmlTags(matcher2.group(2));
            if (!group2.isEmpty() && !stripHtmlTags2.isEmpty()) {
                map.put(group2, "<p>" + IoUtils.escapeHtml(stripHtmlTags2) + "</p>");
            }
        }
    }

    private static String extractBody(String str) {
        Matcher matcher = BODY_RE.matcher(str);
        return matcher.find() ? matcher.group(1) : str;
    }

    private static String extractChapterTitle(String str) {
        Matcher matcher = H_TAG_RE.matcher(str);
        if (matcher.find()) {
            String stripHtmlTags = IoUtils.stripHtmlTags(matcher.group(1));
            if (!stripHtmlTags.isEmpty() && stripHtmlTags.length() <= 140) {
                return stripHtmlTags;
            }
        }
        Matcher matcher2 = TITLE_RE.matcher(str);
        if (!matcher2.find()) {
            return "";
        }
        String stripHtmlTags2 = IoUtils.stripHtmlTags(matcher2.group(1));
        return (stripHtmlTags2.isEmpty() || stripHtmlTags2.length() > 140 || stripHtmlTags2.equalsIgnoreCase("unknown")) ? "" : stripHtmlTags2;
    }

    private static String sanitizeChapterHtml(String str, String str2, String str3, Map<String, Integer> map) {
        int i;
        int i2;
        int i3;
        int i4;
        int i5;
        String str4;
        Matcher matcher = IMG_SRC_RE.matcher(JS_PROTO_RE.matcher(EVENT_ATTR_RE.matcher(DANGER_BLOCK_RE.matcher(str).replaceAll("")).replaceAll("")).replaceAll("$1=$2#$2").replaceAll("(?i)(?:background(?:-color)?|color|font-family|font-size|line-height)\\s*:[^;\"']+;?", ""));
        StringBuffer stringBuffer = new StringBuffer();
        while (true) {
            i = 3;
            i2 = 0;
            i3 = 1;
            if (!matcher.find()) {
                break;
            }
            String trim = matcher.group(2).trim();
            if (trim.startsWith("data:") || trim.startsWith("https://appassets.lista.app/")) {
                matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(matcher.group(0)));
            } else if (trim.startsWith("http://") || trim.startsWith("https://")) {
                matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(matcher.group(1) + "" + matcher.group(3)));
            } else {
                matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(matcher.group(1) + ("https://appassets.lista.app/asset/" + str3 + "/" + encodePath(normalizePath(str2, decodeUri(splitAnchor(trim)[0])))) + matcher.group(3)));
            }
        }
        matcher.appendTail(stringBuffer);
        Matcher matcher2 = ANCHOR_HREF_RE.matcher(stringBuffer.toString());
        StringBuffer stringBuffer2 = new StringBuffer();
        while (matcher2.find()) {
            String group = matcher2.group(i3);
            String trim2 = matcher2.group(i).trim();
            String group2 = matcher2.group(4);
            if (trim2.startsWith("http://") || trim2.startsWith("https://")) {
                i4 = i3;
                i5 = 0;
            } else if (trim2.startsWith("mailto:")) {
                i5 = i2;
                i4 = i3;
            } else {
                String[] splitAnchor = splitAnchor(decodeUri(trim2));
                boolean contains = (group + group2).toLowerCase(Locale.ROOT).contains("noteref");
                if (splitAnchor[i2].isEmpty() && !splitAnchor[i3].isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    sb.append("<a");
                    sb.append(group);
                    sb.append(" href=\"#\" data-lista-note=\"");
                    sb.append(IoUtils.escapeHtml(splitAnchor[i3]));
                    sb.append("\"");
                    sb.append(contains ? " class=\"lista-note-ref\"" : "");
                    sb.append(group2);
                    sb.append(">");
                    matcher2.appendReplacement(stringBuffer2, Matcher.quoteReplacement(sb.toString()));
                    i5 = i2;
                    i4 = i3;
                } else {
                    Integer num = map.get(normalizePath(str2, splitAnchor[i2]).toLowerCase(Locale.ROOT));
                    if (num != null) {
                        StringBuilder sb2 = new StringBuilder();
                        sb2.append("<a");
                        sb2.append(group);
                        sb2.append(" href=\"#\" data-lista-ch=\"");
                        sb2.append(num);
                        sb2.append("\" data-lista-anchor=\"");
                        i4 = 1;
                        sb2.append(IoUtils.escapeHtml(splitAnchor[1]));
                        sb2.append("\"");
                        if (contains) {
                            str4 = " class=\"lista-note-ref\" data-lista-note=\"" + IoUtils.escapeHtml(splitAnchor[1]) + "\"";
                        } else {
                            str4 = "";
                        }
                        sb2.append(str4);
                        sb2.append(group2);
                        sb2.append(">");
                        matcher2.appendReplacement(stringBuffer2, Matcher.quoteReplacement(sb2.toString()));
                    } else {
                        i4 = i3;
                        matcher2.appendReplacement(stringBuffer2, Matcher.quoteReplacement("<a" + group + " href=\"#\"" + group2 + ">"));
                    }
                    i5 = 0;
                }
                i3 = i4;
                i = 3;
                i2 = i5;
            }
            matcher2.appendReplacement(stringBuffer2, Matcher.quoteReplacement(matcher2.group(i5)));
            i3 = i4;
            i = 3;
            i2 = i5;
        }
        matcher2.appendTail(stringBuffer2);
        return stringBuffer2.toString();
    }

    private static String findOpfPath(ZipFile zipFile, Map<String, ZipEntry> map) throws IOException {
        String attribute;
        byte[] readZipEntry = readZipEntry(zipFile, map, "META-INF/container.xml");
        if (readZipEntry != null) {
            try {
                NodeList elementsByTagName = parseXmlDom(CharsetDetector.decodeXml(readZipEntry)).getElementsByTagName("*");
                for (int i = 0; i < elementsByTagName.getLength(); i++) {
                    Element element = (Element) elementsByTagName.item(i);
                    if ("rootfile".equalsIgnoreCase(localTag(element)) && (attribute = element.getAttribute("full-path")) != null && !attribute.trim().isEmpty()) {
                        return attribute.trim();
                    }
                }
            } catch (Exception unused) {
            }
        }
        for (ZipEntry zipEntry : map.values()) {
            if (zipEntry.getName().toLowerCase(Locale.ROOT).endsWith(".opf")) {
                return zipEntry.getName();
            }
        }
        return null;
    }

    private static Map<String, ZipEntry> buildEntryIndex(ZipFile zipFile) {
        HashMap hashMap = new HashMap();
        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        while (entries.hasMoreElements()) {
            ZipEntry nextElement = entries.nextElement();
            if (!nextElement.isDirectory()) {
                hashMap.put(nextElement.getName().toLowerCase(Locale.ROOT), nextElement);
            }
        }
        return hashMap;
    }

    private static byte[] readZipEntry(ZipFile zipFile, Map<String, ZipEntry> map, String str) throws IOException {
        if (str == null || str.isEmpty()) {
            return null;
        }
        ZipEntry entry = zipFile.getEntry(str);
        if (entry == null) {
            entry = map.get(str.toLowerCase(Locale.ROOT));
        }
        if (entry == null) {
            if (str.startsWith("/")) {
                str = str.substring(1);
            }
            entry = map.get(str.toLowerCase(Locale.ROOT));
        }
        if (entry == null) {
            return null;
        }
        InputStream inputStream = zipFile.getInputStream(entry);
        try {
            byte[] readBytes = IoUtils.readBytes(inputStream, MAX_ENTRY_BYTES);
            if (inputStream != null) {
                inputStream.close();
            }
            return readBytes;
        } catch (Throwable th) {
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
            }
            throw th;
        }
    }

    private static Document parseXmlDom(String str) throws Exception {
        DocumentBuilderFactory newInstance = DocumentBuilderFactory.newInstance();
        newInstance.setNamespaceAware(true);
        try {
            newInstance.setFeature("http://xml.org/sax/features/external-general-entities", false);
            newInstance.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        } catch (Exception unused) {
        }
        return newInstance.newDocumentBuilder().parse(new InputSource(new StringReader(str)));
    }

    private static boolean isInMetadata(Element element) {
        for (Node parentNode = element.getParentNode(); parentNode instanceof Element; parentNode = parentNode.getParentNode()) {
            if ("metadata".equalsIgnoreCase(localTag((Element) parentNode))) {
                return true;
            }
        }
        return false;
    }

    private static String localTag(Element element) {
        String localName = element.getLocalName();
        if (localName != null && !localName.isEmpty()) {
            return localName.toLowerCase(Locale.ROOT);
        }
        String tagName = element.getTagName();
        int indexOf = tagName.indexOf(58);
        if (indexOf >= 0) {
            tagName = tagName.substring(indexOf + 1);
        }
        return tagName.toLowerCase(Locale.ROOT);
    }

    private static String textOf(Element element) {
        String textContent = element.getTextContent();
        return textContent == null ? "" : textContent.replaceAll("\\s+", " ").trim();
    }

    private static String parentDir(String str) {
        int lastIndexOf;
        return (str != null && (lastIndexOf = str.lastIndexOf(47)) >= 0) ? str.substring(0, lastIndexOf + 1) : "";
    }

    public static String normalizePath(String str, String str2) {
        if (str2 == null) {
            return "";
        }
        String[] split = (str2.startsWith("/") ? str2.substring(1) : str + str2).replace('\\', '/').split("/");
        ArrayList arrayList = new ArrayList();
        for (String str3 : split) {
            if (!str3.isEmpty() && !".".equals(str3)) {
                if ("..".equals(str3)) {
                    if (!arrayList.isEmpty()) {
                        arrayList.remove(arrayList.size() - 1);
                    }
                } else {
                    arrayList.add(str3);
                }
            }
        }
        return join(arrayList, "/");
    }

    private static String[] splitAnchor(String str) {
        int indexOf = str.indexOf(35);
        return indexOf < 0 ? new String[]{str, ""} : new String[]{str.substring(0, indexOf), str.substring(indexOf + 1)};
    }

    private static String decodeUri(String str) {
        try {
            return URLDecoder.decode(str.replace("+", "%2B"), "UTF-8");
        } catch (Exception unused) {
            return str;
        }
    }

    private static String encodePath(String str) {
        try {
            return URLEncoder.encode(str, "UTF-8").replace("+", "%20");
        } catch (Exception unused) {
            return str;
        }
    }

    private static String join(List<String> list, String str) {
        StringBuilder sb = new StringBuilder();
        for (String str2 : list) {
            if (sb.length() > 0) {
                sb.append(str);
            }
            sb.append(str2);
        }
        return sb.toString();
    }

    private static final class ManifestItem {
        final String id;
        final String mediaType;
        final String path;
        final String properties;

        ManifestItem(String str, String str2, String str3, String str4) {
            this.id = str;
            this.path = str2;
            this.mediaType = str3 == null ? "" : str3;
            this.properties = str4 == null ? "" : str4;
        }
    }
}
