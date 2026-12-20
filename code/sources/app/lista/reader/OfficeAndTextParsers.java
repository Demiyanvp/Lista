package app.lista.reader;

import app.lista.reader.BookModel;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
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
public final class OfficeAndTextParsers {
    private static final int MAX_TEXT_BYTES = 25165824;
    private static final int TARGET_TXT_CHAPTER_CHARS = 18000;
    private static final Pattern TXT_HEADING_RE = Pattern.compile("^(?:глава|часть|раздел|книга|том|пролог|эпилог|введение|предисловие|заключение|chapter|part|section|book|prologue|epilogue)\\b.{0,80}$", 66);
    private static final Pattern ROMAN_HEADING_RE = Pattern.compile("^(?:[IVXLCDM]{1,7}|\\d{1,3})\\.?$");
    public static final Comparator<String> NATURAL_ORDER = new Comparator<String>() { // from class: app.lista.reader.OfficeAndTextParsers.1
        /* JADX DEBUG: Method merged with bridge method: compare(Ljava/lang/Object;Ljava/lang/Object;)I */
        @Override // java.util.Comparator
        public int compare(String str, String str2) {
            int length = str.length();
            int length2 = str2.length();
            int i = 0;
            int i2 = 0;
            while (i < length && i2 < length2) {
                char charAt = str.charAt(i);
                char charAt2 = str2.charAt(i2);
                if (Character.isDigit(charAt) && Character.isDigit(charAt2)) {
                    int i3 = i;
                    while (i3 < length && Character.isDigit(str.charAt(i3))) {
                        i3++;
                    }
                    int i4 = i2;
                    while (i4 < length2 && Character.isDigit(str2.charAt(i4))) {
                        i4++;
                    }
                    String replaceFirst = str.substring(i, i3).replaceFirst("^0+", "");
                    String replaceFirst2 = str2.substring(i2, i4).replaceFirst("^0+", "");
                    if (replaceFirst.length() != replaceFirst2.length()) {
                        return replaceFirst.length() - replaceFirst2.length();
                    }
                    int compareTo = replaceFirst.compareTo(replaceFirst2);
                    if (compareTo != 0) {
                        return compareTo;
                    }
                    i = i3;
                    i2 = i4;
                } else {
                    int lowerCase = Character.toLowerCase(charAt) - Character.toLowerCase(charAt2);
                    if (lowerCase != 0) {
                        return lowerCase;
                    }
                    i++;
                    i2++;
                }
            }
            return length - length2;
        }
    };

    private OfficeAndTextParsers() {
    }

    public static String sniffZipFormat(File file) {
        ZipFile zipFile;
        ZipFile zipFile2 = null;
        try {
            zipFile = new ZipFile(file);
        } catch (Exception unused) {
        } catch (Throwable th) {
            th = th;
        }
        try {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            int i = 0;
            int i2 = 0;
            int i3 = 0;
            while (entries.hasMoreElements()) {
                ZipEntry nextElement = entries.nextElement();
                if (!nextElement.isDirectory()) {
                    String lowerCase = nextElement.getName().toLowerCase(Locale.ROOT);
                    if (lowerCase.equals("meta-inf/container.xml")) {
                        i++;
                    } else if (lowerCase.endsWith(".fb2")) {
                        i2++;
                    } else if (isImageFileName(lowerCase)) {
                        i3++;
                    }
                }
            }
            if (i > 0) {
                IoUtils.closeQuietly(zipFile);
                return "epub";
            }
            if (i2 > 0) {
                IoUtils.closeQuietly(zipFile);
                return "fb2.zip";
            }
            if (i3 > 0) {
                IoUtils.closeQuietly(zipFile);
                return "cbz";
            }
            IoUtils.closeQuietly(zipFile);
            return "";
        } catch (Exception unused2) {
            zipFile2 = zipFile;
            IoUtils.closeQuietly(zipFile2);
            return "";
        } catch (Throwable th2) {
            th = th2;
            zipFile2 = zipFile;
            IoUtils.closeQuietly(zipFile2);
            throw th;
        }
    }

    public static boolean isImageFileName(String str) {
        String lowerCase = str.toLowerCase(Locale.ROOT);
        if (lowerCase.contains("__macosx/") || lowerCase.startsWith(".")) {
            return false;
        }
        int lastIndexOf = lowerCase.lastIndexOf(47);
        if ((lastIndexOf >= 0 ? lowerCase.substring(lastIndexOf + 1) : lowerCase).startsWith(".")) {
            return false;
        }
        return lowerCase.endsWith(".jpg") || lowerCase.endsWith(".jpeg") || lowerCase.endsWith(".png") || lowerCase.endsWith(".webp") || lowerCase.endsWith(".gif") || lowerCase.endsWith(".bmp");
    }

    /* JADX DEBUG: Another duplicated slice has different insns count: {[]}, finally: {[THROW, INVOKE, MOVE_EXCEPTION, THROW, INVOKE, MOVE_EXCEPTION, THROW, IF] complete} */
    /* JADX DEBUG: Finally have unexpected throw blocks count: 3, expect 1 */
    public static BookModel parseDocx(File file, String str, boolean z) throws IOException {
        ZipFile zipFile;
        Throwable th;
        Exception exc;
        InputStream inputStream;
        ZipFile zipFile2;
        HashMap hashMap;
        String str2;
        int i;
        boolean z2;
        String str3;
        String str4 = str;
        BookModel bookModel = new BookModel();
        bookModel.format = "docx";
        bookModel.renderKind = "reflow";
        ZipFile zipFile3 = new ZipFile(file);
        try {
            try {
                ZipEntry entry = zipFile3.getEntry("docProps/core.xml");
                if (entry != null) {
                    try {
                        try {
                            InputStream inputStream2 = zipFile3.getInputStream(entry);
                            try {
                                Document parseXml = parseXml(CharsetDetector.decodeXml(IoUtils.readBytes(inputStream2, 262144)));
                                bookModel.title = firstTagText(parseXml, "title");
                                bookModel.author = firstTagText(parseXml, "creator");
                                bookModel.description = firstTagText(parseXml, "description");
                                if (inputStream2 != null) {
                                    inputStream2.close();
                                }
                            } finally {
                                if (inputStream2 == null) {
                                    throw th;
                                }
                                try {
                                    inputStream2.close();
                                    throw th;
                                } catch (Throwable th2) {
                                    th.addSuppressed(th2);
                                }
                            }
                        } catch (Exception unused) {
                        }
                    } catch (IOException e) {
                        throw e;
                    } catch (Throwable th3) {
                        th = th3;
                        zipFile = zipFile3;
                        IoUtils.closeQuietly(zipFile);
                        throw th;
                    }
                }
                try {
                    if (z) {
                        bookModel.chapters.add(new BookModel.Chapter(0, "ch-0", bookModel.title, ""));
                        IoUtils.closeQuietly(zipFile3);
                        return bookModel;
                    }
                    HashMap hashMap2 = new HashMap();
                    ZipEntry entry2 = zipFile3.getEntry("word/_rels/document.xml.rels");
                    if (entry2 != null) {
                        try {
                            inputStream = zipFile3.getInputStream(entry2);
                            try {
                                NodeList elementsByTagName = parseXml(CharsetDetector.decodeXml(IoUtils.readBytes(inputStream, 1048576))).getElementsByTagName("*");
                                for (int i2 = 0; i2 < elementsByTagName.getLength(); i2++) {
                                    Element element = (Element) elementsByTagName.item(i2);
                                    if ("Relationship".equals(localTag(element))) {
                                        hashMap2.put(element.getAttribute("Id"), element.getAttribute("Target"));
                                    }
                                }
                                if (inputStream != null) {
                                    inputStream.close();
                                }
                            } finally {
                                if (inputStream == null) {
                                    throw th;
                                }
                                try {
                                    inputStream.close();
                                    throw th;
                                } catch (Throwable th4) {
                                    th.addSuppressed(th4);
                                }
                            }
                        } catch (Exception unused2) {
                        }
                    }
                    ZipEntry entry3 = zipFile3.getEntry("word/footnotes.xml");
                    String str5 = "</p>";
                    if (entry3 != null) {
                        try {
                            InputStream inputStream3 = zipFile3.getInputStream(entry3);
                            try {
                                NodeList elementsByTagName2 = parseXml(CharsetDetector.decodeXml(IoUtils.readBytes(inputStream3, 2097152))).getElementsByTagName("*");
                                for (int i3 = 0; i3 < elementsByTagName2.getLength(); i3++) {
                                    Element element2 = (Element) elementsByTagName2.item(i3);
                                    if ("footnote".equals(localTag(element2))) {
                                        String attribute = element2.getAttribute("w:id");
                                        if (attribute.isEmpty()) {
                                            attribute = element2.getAttribute("id");
                                        }
                                        String textContent = element2.getTextContent();
                                        if (!attribute.isEmpty() && textContent != null && !textContent.trim().isEmpty()) {
                                            bookModel.footnotes.put("fn-" + attribute, "<p>" + IoUtils.escapeHtml(textContent.trim()) + "</p>");
                                        }
                                    }
                                }
                                if (inputStream3 != null) {
                                    inputStream3.close();
                                }
                            } finally {
                            }
                        } catch (Exception unused3) {
                        }
                    }
                    ZipEntry entry4 = zipFile3.getEntry("word/document.xml");
                    try {
                        if (entry4 == null) {
                            throw new IOException("DOCX не содержит word/document.xml");
                        }
                        inputStream = zipFile3.getInputStream(entry4);
                        try {
                            Document parseXml2 = parseXml(CharsetDetector.decodeXml(IoUtils.readBytes(inputStream, MAX_TEXT_BYTES)));
                            if (inputStream != null) {
                                inputStream.close();
                            }
                            Element findFirstElement = findFirstElement(parseXml2, "body");
                            if (findFirstElement == null) {
                                throw new IOException("Пустой DOCX-документ");
                            }
                            StringBuilder sb = new StringBuilder();
                            String str6 = bookModel.title.isEmpty() ? "Документ" : bookModel.title;
                            NodeList childNodes = findFirstElement.getChildNodes();
                            int i4 = 0;
                            boolean z3 = false;
                            int i5 = 0;
                            while (i4 < childNodes.getLength()) {
                                Node item = childNodes.item(i4);
                                NodeList nodeList = childNodes;
                                if (item instanceof Element) {
                                    Element element3 = (Element) item;
                                    String localTag = localTag(element3);
                                    zipFile2 = zipFile3;
                                    if ("p".equals(localTag)) {
                                        String docxParagraphStyle = getDocxParagraphStyle(element3);
                                        int detectDocxHeadingLevel = detectDocxHeadingLevel(docxParagraphStyle);
                                        i = i4;
                                        String str7 = str5;
                                        boolean z4 = findFirstElement(element3, "numPr") != null;
                                        String renderDocxParagraphInner = renderDocxParagraphInner(element3, hashMap2, str4);
                                        if (renderDocxParagraphInner.trim().isEmpty()) {
                                            str3 = str4;
                                            str2 = str7;
                                        } else {
                                            if (z3 && !z4) {
                                                sb.append("</ul>");
                                                z3 = false;
                                            }
                                            if (detectDocxHeadingLevel != 1 || sb.length() <= 1500) {
                                                hashMap = hashMap2;
                                                z2 = false;
                                            } else {
                                                hashMap = hashMap2;
                                                bookModel.chapters.add(new BookModel.Chapter(bookModel.chapters.size(), "dx-" + bookModel.chapters.size(), str6, sb.toString()));
                                                z2 = false;
                                                sb.setLength(0);
                                                str6 = IoUtils.stripHtmlTags(renderDocxParagraphInner);
                                            }
                                            if (detectDocxHeadingLevel > 0) {
                                                StringBuilder sb2 = new StringBuilder();
                                                sb2.append("dxh-");
                                                i5++;
                                                sb2.append(i5);
                                                String sb3 = sb2.toString();
                                                int min = Math.min(4, detectDocxHeadingLevel);
                                                String stripHtmlTags = IoUtils.stripHtmlTags(renderDocxParagraphInner);
                                                if (detectDocxHeadingLevel == 1 && bookModel.chapters.isEmpty() && sb.length() < 80) {
                                                    str6 = stripHtmlTags;
                                                }
                                                bookModel.toc.add(new BookModel.TocItem(stripHtmlTags, bookModel.chapters.size(), detectDocxHeadingLevel - 1, sb3));
                                                sb.append("<h");
                                                sb.append(min);
                                                sb.append(" id=\"");
                                                sb.append(sb3);
                                                sb.append("\">");
                                                sb.append(renderDocxParagraphInner);
                                                sb.append("</h");
                                                sb.append(min);
                                                sb.append(">");
                                            } else {
                                                boolean z5 = true;
                                                if (z4) {
                                                    if (z3) {
                                                        z5 = z3;
                                                    } else {
                                                        sb.append("<ul>");
                                                    }
                                                    sb.append("<li>");
                                                    sb.append(renderDocxParagraphInner);
                                                    sb.append("</li>");
                                                    z3 = z5;
                                                } else if (docxParagraphStyle.toLowerCase(Locale.ROOT).contains("quote")) {
                                                    sb.append("<blockquote><p>");
                                                    sb.append(renderDocxParagraphInner);
                                                    sb.append("</p></blockquote>");
                                                } else {
                                                    sb.append("<p>");
                                                    sb.append(renderDocxParagraphInner);
                                                    str2 = str7;
                                                    sb.append(str2);
                                                }
                                            }
                                            str2 = str7;
                                        }
                                    } else {
                                        hashMap = hashMap2;
                                        str2 = str5;
                                        i = i4;
                                        z2 = false;
                                        if ("tbl".equals(localTag)) {
                                            if (z3) {
                                                sb.append("</ul>");
                                                str3 = str;
                                                z3 = false;
                                            } else {
                                                str3 = str;
                                            }
                                            hashMap2 = hashMap;
                                            sb.append(renderDocxTable(element3, hashMap2, str3));
                                            i4 = i + 1;
                                            childNodes = nodeList;
                                            str5 = str2;
                                            zipFile3 = zipFile2;
                                            str4 = str3;
                                        }
                                    }
                                    str3 = str;
                                    hashMap2 = hashMap;
                                    i4 = i + 1;
                                    childNodes = nodeList;
                                    str5 = str2;
                                    zipFile3 = zipFile2;
                                    str4 = str3;
                                } else {
                                    str3 = str4;
                                    zipFile2 = zipFile3;
                                    str2 = str5;
                                    i = i4;
                                }
                                z2 = false;
                                i4 = i + 1;
                                childNodes = nodeList;
                                str5 = str2;
                                zipFile3 = zipFile2;
                                str4 = str3;
                            }
                            ZipFile zipFile4 = zipFile3;
                            if (z3) {
                                sb.append("</ul>");
                            }
                            if (sb.length() > 0 || bookModel.chapters.isEmpty()) {
                                bookModel.chapters.add(new BookModel.Chapter(bookModel.chapters.size(), "dx-" + bookModel.chapters.size(), str6, sb.toString()));
                            }
                            bookModel.recomputeStats();
                            IoUtils.closeQuietly(zipFile4);
                            return bookModel;
                        } finally {
                        }
                    } catch (IOException e2) {
                        e = e2;
                        throw e;
                    } catch (Exception e3) {
                        e = e3;
                        exc = e;
                        throw new IOException("Ошибка чтения DOCX: " + exc.getMessage(), exc);
                    }
                } catch (Exception e4) {
                    exc = e4;
                    throw new IOException("Ошибка чтения DOCX: " + exc.getMessage(), exc);
                }
            } catch (Throwable th5) {
                th = th5;
                th = th;
                IoUtils.closeQuietly(zipFile);
                throw th;
            }
        } catch (IOException e5) {
            e = e5;
        } catch (Exception e6) {
            e = e6;
        } catch (Throwable th6) {
            th = th6;
            zipFile = zipFile3;
            th = th;
            IoUtils.closeQuietly(zipFile);
            throw th;
        }
    }

    private static String getDocxParagraphStyle(Element element) {
        Element directChild;
        Element directChild2 = directChild(element, "pPr");
        if (directChild2 == null || (directChild = directChild(directChild2, "pStyle")) == null) {
            return "";
        }
        String attribute = directChild.getAttribute("w:val");
        return attribute.isEmpty() ? directChild.getAttribute("val") : attribute;
    }

    private static int detectDocxHeadingLevel(String str) {
        if (str == null || str.isEmpty()) {
            return 0;
        }
        String replace = str.toLowerCase(Locale.ROOT).replace(" ", "");
        if (replace.equals("title")) {
            return 1;
        }
        if (!replace.startsWith("heading") && !replace.startsWith("заголовок")) {
            return 0;
        }
        for (int i = 1; i <= 4; i++) {
            if (replace.endsWith(String.valueOf(i))) {
                return i;
            }
        }
        return 2;
    }

    private static String renderDocxParagraphInner(Element element, Map<String, String> map, String str) {
        StringBuilder sb = new StringBuilder();
        NodeList childNodes = element.getChildNodes();
        for (int i = 0; i < childNodes.getLength(); i++) {
            Node item = childNodes.item(i);
            if (item instanceof Element) {
                Element element2 = (Element) item;
                String localTag = localTag(element2);
                if ("r".equals(localTag)) {
                    sb.append(renderDocxRun(element2, map, str));
                } else if ("hyperlink".equals(localTag)) {
                    String attribute = element2.getAttribute("r:id");
                    if (attribute.isEmpty()) {
                        attribute = element2.getAttribute("id");
                    }
                    String str2 = map.get(attribute);
                    StringBuilder sb2 = new StringBuilder();
                    NodeList childNodes2 = element2.getChildNodes();
                    for (int i2 = 0; i2 < childNodes2.getLength(); i2++) {
                        if ((childNodes2.item(i2) instanceof Element) && "r".equals(localTag((Element) childNodes2.item(i2)))) {
                            sb2.append(renderDocxRun((Element) childNodes2.item(i2), map, str));
                        }
                    }
                    if (str2 != null && (str2.startsWith("http://") || str2.startsWith("https://"))) {
                        sb.append("<a href=\"");
                        sb.append(IoUtils.escapeHtml(str2));
                        sb.append("\" rel=\"noopener\">");
                        sb.append((CharSequence) sb2);
                        sb.append("</a>");
                    } else {
                        sb.append((CharSequence) sb2);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static String renderDocxRun(Element element, Map<String, String> map, String str) {
        boolean z;
        boolean z2;
        boolean z3;
        boolean z4;
        Element findFirstElement;
        String str2;
        Element directChild = directChild(element, "rPr");
        boolean z5 = true;
        if (directChild != null) {
            z2 = hasOnProp(directChild, "b");
            z3 = hasOnProp(directChild, "i");
            z4 = hasOnProp(directChild, "strike");
            Element directChild2 = directChild(directChild, "vertAlign");
            if (directChild2 != null) {
                String attribute = directChild2.getAttribute("w:val");
                if (attribute.isEmpty()) {
                    attribute = directChild2.getAttribute("val");
                }
                if ("superscript".equalsIgnoreCase(attribute)) {
                    z = false;
                } else if ("subscript".equalsIgnoreCase(attribute)) {
                    z = true;
                    z5 = false;
                }
            }
            z = false;
            z5 = false;
        } else {
            z = false;
            z5 = false;
            z2 = false;
            z3 = false;
            z4 = false;
        }
        StringBuilder sb = new StringBuilder();
        NodeList childNodes = element.getChildNodes();
        for (int i = 0; i < childNodes.getLength(); i++) {
            Node item = childNodes.item(i);
            if (item instanceof Element) {
                Element element2 = (Element) item;
                String localTag = localTag(element2);
                if ("t".equals(localTag)) {
                    sb.append(IoUtils.escapeHtml(element2.getTextContent()));
                } else if ("br".equals(localTag) || "cr".equals(localTag)) {
                    sb.append("<br>");
                } else if ("tab".equals(localTag)) {
                    sb.append("&emsp;");
                } else if ("footnoteReference".equals(localTag)) {
                    String attribute2 = element2.getAttribute("w:id");
                    if (attribute2.isEmpty()) {
                        attribute2 = element2.getAttribute("id");
                    }
                    if (!attribute2.isEmpty()) {
                        sb.append("<a href=\"#\" class=\"lista-note-ref\" data-lista-note=\"fn-");
                        sb.append(IoUtils.escapeHtml(attribute2));
                        sb.append("\">[");
                        sb.append(IoUtils.escapeHtml(attribute2));
                        sb.append("]</a>");
                    }
                } else if (("drawing".equals(localTag) || "pict".equals(localTag)) && (findFirstElement = findFirstElement(element2, "blip")) != null && (str2 = map.get(attrByLocal(findFirstElement, "embed"))) != null && !str2.startsWith("http")) {
                    String normalizePath = EpubParser.normalizePath("word/", str2);
                    sb.append("<figure class=\"fb2-figure\"><img loading=\"lazy\" src=\"");
                    sb.append(assetUrl(str, normalizePath));
                    sb.append("\" alt=\"\"></figure>");
                }
            }
        }
        String sb2 = sb.toString();
        if (sb2.isEmpty()) {
            return "";
        }
        if (z2) {
            sb2 = "<strong>" + sb2 + "</strong>";
        }
        if (z3) {
            sb2 = "<em>" + sb2 + "</em>";
        }
        if (z4) {
            sb2 = "<del>" + sb2 + "</del>";
        }
        if (z5) {
            sb2 = "<sup>" + sb2 + "</sup>";
        }
        if (!z) {
            return sb2;
        }
        return "<sub>" + sb2 + "</sub>";
    }

    private static String renderDocxTable(Element element, Map<String, String> map, String str) {
        StringBuilder sb = new StringBuilder("<div class=\"table-scroll\"><table>");
        NodeList childNodes = element.getChildNodes();
        boolean z = true;
        for (int i = 0; i < childNodes.getLength(); i++) {
            if (childNodes.item(i) instanceof Element) {
                Element element2 = (Element) childNodes.item(i);
                if ("tr".equals(localTag(element2))) {
                    sb.append("<tr>");
                    NodeList childNodes2 = element2.getChildNodes();
                    for (int i2 = 0; i2 < childNodes2.getLength(); i2++) {
                        if (childNodes2.item(i2) instanceof Element) {
                            Element element3 = (Element) childNodes2.item(i2);
                            if ("tc".equals(localTag(element3))) {
                                String str2 = z ? "th" : "td";
                                sb.append("<");
                                sb.append(str2);
                                sb.append(">");
                                NodeList childNodes3 = element3.getChildNodes();
                                boolean z2 = true;
                                for (int i3 = 0; i3 < childNodes3.getLength(); i3++) {
                                    if ((childNodes3.item(i3) instanceof Element) && "p".equals(localTag((Element) childNodes3.item(i3)))) {
                                        if (!z2) {
                                            sb.append("<br>");
                                        }
                                        sb.append(renderDocxParagraphInner((Element) childNodes3.item(i3), map, str));
                                        z2 = false;
                                    }
                                }
                                sb.append("</");
                                sb.append(str2);
                                sb.append(">");
                            }
                        }
                    }
                    sb.append("</tr>");
                    z = false;
                }
            }
        }
        sb.append("</table></div>");
        return sb.toString();
    }

    /* JADX DEBUG: Another duplicated slice has different insns count: {[]}, finally: {[THROW, INVOKE, MOVE_EXCEPTION, THROW, INVOKE, MOVE_EXCEPTION, THROW, IF] complete} */
    /* JADX DEBUG: Finally have unexpected throw blocks count: 3, expect 1 */
    /* JADX WARN: Removed duplicated region for block: B:152:0x0312  */
    /* JADX WARN: Unreachable blocks removed: 2, instructions: 3 */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public static BookModel parseXlsx(File file, boolean z) throws IOException {
        int i;
        ZipFile zipFile;
        ArrayList arrayList;
        ArrayList arrayList2;
        String str;
        String str2;
        String str3;
        NodeList nodeList;
        int i2;
        ZipFile zipFile2;
        String str4;
        NodeList nodeList2;
        ZipFile zipFile3;
        int i3;
        String str5;
        int parseInt;
        String str6;
        InputStream inputStream;
        BookModel bookModel = new BookModel();
        bookModel.format = "xlsx";
        bookModel.renderKind = "reflow";
        ZipFile zipFile4 = new ZipFile(file);
        try {
        } catch (Throwable th) {
            th = th;
        }
        try {
            try {
                ArrayList arrayList3 = new ArrayList();
                ArrayList arrayList4 = new ArrayList();
                HashMap hashMap = new HashMap();
                ZipEntry entry = zipFile4.getEntry("xl/_rels/workbook.xml.rels");
                String str7 = "*";
                if (entry != null) {
                    inputStream = zipFile4.getInputStream(entry);
                    try {
                        NodeList elementsByTagName = parseXml(CharsetDetector.decodeXml(IoUtils.readBytes(inputStream, 524288))).getElementsByTagName("*");
                        for (int i4 = 0; i4 < elementsByTagName.getLength(); i4++) {
                            Element element = (Element) elementsByTagName.item(i4);
                            if ("Relationship".equals(localTag(element))) {
                                hashMap.put(element.getAttribute("Id"), element.getAttribute("Target"));
                            }
                        }
                        if (inputStream != null) {
                            inputStream.close();
                        }
                    } finally {
                    }
                }
                ZipEntry entry2 = zipFile4.getEntry("xl/workbook.xml");
                if (entry2 != null) {
                    inputStream = zipFile4.getInputStream(entry2);
                    try {
                        NodeList elementsByTagName2 = parseXml(CharsetDetector.decodeXml(IoUtils.readBytes(inputStream, 524288))).getElementsByTagName("*");
                        for (int i5 = 0; i5 < elementsByTagName2.getLength(); i5++) {
                            Element element2 = (Element) elementsByTagName2.item(i5);
                            if ("sheet".equals(localTag(element2))) {
                                String attribute = element2.getAttribute("name");
                                String str8 = (String) hashMap.get(attrByLocal(element2, "id"));
                                if (str8 != null) {
                                    if (attribute.isEmpty()) {
                                        attribute = "Лист " + (arrayList3.size() + 1);
                                    }
                                    arrayList3.add(attribute);
                                    arrayList4.add(EpubParser.normalizePath("xl/", str8));
                                }
                            }
                        }
                        if (inputStream != null) {
                            inputStream.close();
                        }
                    } finally {
                    }
                }
                String str9 = "";
                if (z) {
                    int i6 = 0;
                    while (i6 < Math.max(1, arrayList3.size())) {
                        bookModel.chapters.add(new BookModel.Chapter(i6, "sh-" + i6, i6 < arrayList3.size() ? (String) arrayList3.get(i6) : "Таблица", ""));
                        i6++;
                    }
                    IoUtils.closeQuietly(zipFile4);
                    return bookModel;
                }
                ArrayList arrayList5 = new ArrayList();
                ZipEntry entry3 = zipFile4.getEntry("xl/sharedStrings.xml");
                if (entry3 != null) {
                    try {
                        InputStream inputStream2 = zipFile4.getInputStream(entry3);
                        try {
                            NodeList elementsByTagName3 = parseXml(CharsetDetector.decodeXml(IoUtils.readBytes(inputStream2, 10485760))).getElementsByTagName("*");
                            for (int i7 = 0; i7 < elementsByTagName3.getLength(); i7++) {
                                Element element3 = (Element) elementsByTagName3.item(i7);
                                if ("si".equals(localTag(element3))) {
                                    arrayList5.add(element3.getTextContent());
                                }
                            }
                            if (inputStream2 != null) {
                                inputStream2.close();
                            }
                        } finally {
                            if (inputStream2 == null) {
                                throw th;
                            }
                            try {
                                inputStream2.close();
                                throw th;
                            } catch (Throwable th2) {
                                th.addSuppressed(th2);
                            }
                        }
                    } catch (Exception unused) {
                    }
                }
                int i8 = 0;
                while (i8 < arrayList4.size()) {
                    ZipEntry entry4 = zipFile4.getEntry((String) arrayList4.get(i8));
                    if (entry4 == null) {
                        i = i8;
                        zipFile = zipFile4;
                        arrayList = arrayList3;
                        arrayList2 = arrayList4;
                        str2 = str9;
                        str = str7;
                    } else {
                        String str10 = (String) arrayList3.get(i8);
                        StringBuilder sb = new StringBuilder();
                        sb.append("<h2>");
                        sb.append(IoUtils.escapeHtml(str10));
                        sb.append("</h2><div class=\"table-scroll\"><table>");
                        InputStream inputStream3 = zipFile4.getInputStream(entry4);
                        try {
                            NodeList elementsByTagName4 = parseXml(CharsetDetector.decodeXml(IoUtils.readBytes(inputStream3, 8388608))).getElementsByTagName(str7);
                            int i9 = 0;
                            int i10 = 0;
                            while (i9 < elementsByTagName4.getLength() && i10 < 1500) {
                                Element element4 = (Element) elementsByTagName4.item(i9);
                                ArrayList arrayList6 = arrayList3;
                                ArrayList arrayList7 = arrayList4;
                                if ("row".equals(localTag(element4))) {
                                    sb.append("<tr>");
                                    String str11 = i10 == 0 ? "th" : "td";
                                    NodeList childNodes = element4.getChildNodes();
                                    str3 = str7;
                                    nodeList = elementsByTagName4;
                                    int i11 = 0;
                                    int i12 = 0;
                                    while (i12 < childNodes.getLength()) {
                                        if (childNodes.item(i12) instanceof Element) {
                                            Element element5 = (Element) childNodes.item(i12);
                                            nodeList2 = childNodes;
                                            zipFile3 = zipFile4;
                                            try {
                                                if ("c".equals(localTag(element5))) {
                                                    int xlsxColIndex = xlsxColIndex(element5.getAttribute("r"), i11);
                                                    while (true) {
                                                        i3 = i8;
                                                        if (i11 >= xlsxColIndex) {
                                                            break;
                                                        }
                                                        int i13 = xlsxColIndex;
                                                        if (i11 >= 60) {
                                                            break;
                                                        }
                                                        sb.append("<");
                                                        sb.append(str11);
                                                        sb.append("></");
                                                        sb.append(str11);
                                                        sb.append(">");
                                                        i11++;
                                                        i8 = i3;
                                                        xlsxColIndex = i13;
                                                    }
                                                    String attribute2 = element5.getAttribute("t");
                                                    str5 = str9;
                                                    if ("inlineStr".equals(attribute2)) {
                                                        Element directChild = directChild(element5, "is");
                                                        if (directChild != null) {
                                                            str6 = directChild.getTextContent();
                                                            sb.append("<");
                                                            sb.append(str11);
                                                            sb.append(">");
                                                            if (str6 == null) {
                                                                str6 = str5;
                                                            }
                                                            sb.append(IoUtils.escapeHtml(str6));
                                                            sb.append("</");
                                                            sb.append(str11);
                                                            sb.append(">");
                                                            i11++;
                                                            i12++;
                                                            childNodes = nodeList2;
                                                            zipFile4 = zipFile3;
                                                            i8 = i3;
                                                            str9 = str5;
                                                        }
                                                    } else {
                                                        Element directChild2 = directChild(element5, "v");
                                                        if (directChild2 != null) {
                                                            String textContent = directChild2.getTextContent();
                                                            if ("s".equals(attribute2)) {
                                                                try {
                                                                    parseInt = Integer.parseInt(textContent.trim());
                                                                } catch (Exception unused2) {
                                                                }
                                                                if (parseInt >= 0 && parseInt < arrayList5.size()) {
                                                                    str6 = (String) arrayList5.get(parseInt);
                                                                    sb.append("<");
                                                                    sb.append(str11);
                                                                    sb.append(">");
                                                                    if (str6 == null) {
                                                                    }
                                                                    sb.append(IoUtils.escapeHtml(str6));
                                                                    sb.append("</");
                                                                    sb.append(str11);
                                                                    sb.append(">");
                                                                    i11++;
                                                                    i12++;
                                                                    childNodes = nodeList2;
                                                                    zipFile4 = zipFile3;
                                                                    i8 = i3;
                                                                    str9 = str5;
                                                                }
                                                                str6 = textContent;
                                                                sb.append("<");
                                                                sb.append(str11);
                                                                sb.append(">");
                                                                if (str6 == null) {
                                                                }
                                                                sb.append(IoUtils.escapeHtml(str6));
                                                                sb.append("</");
                                                                sb.append(str11);
                                                                sb.append(">");
                                                                i11++;
                                                                i12++;
                                                                childNodes = nodeList2;
                                                                zipFile4 = zipFile3;
                                                                i8 = i3;
                                                                str9 = str5;
                                                            } else {
                                                                if ("b".equals(attribute2)) {
                                                                    str6 = "1".equals(textContent.trim()) ? "ДА" : "НЕТ";
                                                                    sb.append("<");
                                                                    sb.append(str11);
                                                                    sb.append(">");
                                                                    if (str6 == null) {
                                                                    }
                                                                    sb.append(IoUtils.escapeHtml(str6));
                                                                    sb.append("</");
                                                                    sb.append(str11);
                                                                    sb.append(">");
                                                                    i11++;
                                                                    i12++;
                                                                    childNodes = nodeList2;
                                                                    zipFile4 = zipFile3;
                                                                    i8 = i3;
                                                                    str9 = str5;
                                                                }
                                                                str6 = textContent;
                                                                sb.append("<");
                                                                sb.append(str11);
                                                                sb.append(">");
                                                                if (str6 == null) {
                                                                }
                                                                sb.append(IoUtils.escapeHtml(str6));
                                                                sb.append("</");
                                                                sb.append(str11);
                                                                sb.append(">");
                                                                i11++;
                                                                i12++;
                                                                childNodes = nodeList2;
                                                                zipFile4 = zipFile3;
                                                                i8 = i3;
                                                                str9 = str5;
                                                            }
                                                        }
                                                    }
                                                    str6 = str5;
                                                    sb.append("<");
                                                    sb.append(str11);
                                                    sb.append(">");
                                                    if (str6 == null) {
                                                    }
                                                    sb.append(IoUtils.escapeHtml(str6));
                                                    sb.append("</");
                                                    sb.append(str11);
                                                    sb.append(">");
                                                    i11++;
                                                    i12++;
                                                    childNodes = nodeList2;
                                                    zipFile4 = zipFile3;
                                                    i8 = i3;
                                                    str9 = str5;
                                                }
                                            } catch (Throwable th3) {
                                                th = th3;
                                                Throwable th4 = th;
                                                if (inputStream3 == null) {
                                                    throw th4;
                                                }
                                                try {
                                                    inputStream3.close();
                                                    throw th4;
                                                } catch (Throwable th5) {
                                                    th4.addSuppressed(th5);
                                                    throw th4;
                                                }
                                            }
                                        } else {
                                            zipFile3 = zipFile4;
                                            nodeList2 = childNodes;
                                        }
                                        i3 = i8;
                                        str5 = str9;
                                        i12++;
                                        childNodes = nodeList2;
                                        zipFile4 = zipFile3;
                                        i8 = i3;
                                        str9 = str5;
                                    }
                                    i2 = i8;
                                    zipFile2 = zipFile4;
                                    str4 = str9;
                                    sb.append("</tr>");
                                    i10++;
                                } else {
                                    i2 = i8;
                                    zipFile2 = zipFile4;
                                    str4 = str9;
                                    str3 = str7;
                                    nodeList = elementsByTagName4;
                                }
                                i9++;
                                elementsByTagName4 = nodeList;
                                arrayList3 = arrayList6;
                                arrayList4 = arrayList7;
                                str7 = str3;
                                zipFile4 = zipFile2;
                                i8 = i2;
                                str9 = str4;
                            }
                            i = i8;
                            zipFile = zipFile4;
                            arrayList = arrayList3;
                            arrayList2 = arrayList4;
                            String str12 = str9;
                            str = str7;
                            if (inputStream3 != null) {
                                try {
                                    inputStream3.close();
                                } catch (IOException e) {
                                    throw e;
                                } catch (Exception e2) {
                                    e = e2;
                                    throw new IOException("Ошибка чтения XLSX: " + e.getMessage(), e);
                                }
                            }
                            sb.append("</table></div>");
                            int size = bookModel.chapters.size();
                            bookModel.chapters.add(new BookModel.Chapter(size, "sh-" + size, str10, sb.toString()));
                            str2 = str12;
                            bookModel.toc.add(new BookModel.TocItem(str10, size, 0, str2));
                        } catch (Throwable th6) {
                            th = th6;
                        }
                    }
                    i8 = i + 1;
                    str9 = str2;
                    arrayList3 = arrayList;
                    arrayList4 = arrayList2;
                    str7 = str;
                    zipFile4 = zipFile;
                }
                ZipFile zipFile5 = zipFile4;
                bookModel.recomputeStats();
                IoUtils.closeQuietly(zipFile5);
                return bookModel;
            } catch (Exception e3) {
                e = e3;
            }
        } catch (IOException e4) {
            throw e4;
        } catch (Throwable th7) {
            th = th7;
            IoUtils.closeQuietly(zipFile4);
            throw th;
        }
    }

    private static int xlsxColIndex(String str, int i) {
        int i2;
        int i3;
        if (str == null || str.isEmpty()) {
            return i;
        }
        int i4 = 0;
        int i5 = 0;
        boolean z = false;
        while (i4 < str.length()) {
            char charAt = str.charAt(i4);
            if (charAt >= 'A' && charAt <= 'Z') {
                i2 = i5 * 26;
                i3 = charAt - 'A';
            } else {
                if (charAt < 'a' || charAt > 'z') {
                    break;
                }
                i2 = i5 * 26;
                i3 = charAt - 'a';
            }
            i5 = i2 + i3 + 1;
            i4++;
            z = true;
        }
        return z ? Math.max(0, i5 - 1) : i;
    }

    public static BookModel parseCsv(File file, String str, boolean z) throws IOException {
        BookModel bookModel = new BookModel();
        bookModel.format = "csv";
        bookModel.renderKind = "reflow";
        if (z) {
            bookModel.chapters.add(new BookModel.Chapter(0, "csv-0", IoUtils.stripExtension(str), ""));
            return bookModel;
        }
        String decodeText = CharsetDetector.decodeText(IoUtils.readFileBytes(file, MAX_TEXT_BYTES));
        List<List<String>> parseCsvRows = parseCsvRows(decodeText, str.toLowerCase(Locale.ROOT).endsWith(".tsv") ? '\t' : guessCsvDelimiter(decodeText), 2000);
        StringBuilder sb = new StringBuilder("<div class=\"table-scroll\"><table>");
        int i = 0;
        while (i < parseCsvRows.size()) {
            sb.append("<tr>");
            String str2 = i == 0 ? "th" : "td";
            for (String str3 : parseCsvRows.get(i)) {
                sb.append("<");
                sb.append(str2);
                sb.append(">");
                sb.append(IoUtils.escapeHtml(str3));
                sb.append("</");
                sb.append(str2);
                sb.append(">");
            }
            sb.append("</tr>");
            i++;
        }
        sb.append("</table></div>");
        bookModel.chapters.add(new BookModel.Chapter(0, "csv-0", IoUtils.stripExtension(str), sb.toString()));
        bookModel.recomputeStats();
        return bookModel;
    }

    private static char guessCsvDelimiter(String str) {
        int indexOf = str.indexOf(10);
        if (indexOf <= 0) {
            indexOf = str.length();
        }
        String substring = str.substring(0, Math.min(indexOf, 1000));
        int countChar = countChar(substring, ',');
        int countChar2 = countChar(substring, ';');
        int countChar3 = countChar(substring, '\t');
        if (countChar3 < countChar2 || countChar3 < countChar || countChar3 <= 0) {
            return countChar2 > countChar ? ';' : ',';
        }
        return '\t';
    }

    private static int countChar(String str, char c) {
        int i = 0;
        for (int i2 = 0; i2 < str.length(); i2++) {
            if (str.charAt(i2) == c) {
                i++;
            }
        }
        return i;
    }

    private static List<List<String>> parseCsvRows(String str, char c, int i) {
        ArrayList arrayList = new ArrayList();
        ArrayList arrayList2 = new ArrayList();
        StringBuilder sb = new StringBuilder();
        int length = str.length();
        int i2 = 0;
        boolean z = false;
        while (i2 < length && arrayList.size() < i) {
            char charAt = str.charAt(i2);
            if (z) {
                if (charAt == '\"') {
                    int i3 = i2 + 1;
                    if (i3 >= length || str.charAt(i3) != '\"') {
                        z = false;
                    } else {
                        sb.append('\"');
                        i2 = i3;
                    }
                } else {
                    sb.append(charAt);
                }
            } else if (charAt == '\"' && sb.length() == 0) {
                z = true;
            } else if (charAt == c) {
                arrayList2.add(sb.toString());
                sb.setLength(0);
            } else if (charAt != '\r') {
                if (charAt == '\n') {
                    arrayList2.add(sb.toString());
                    sb.setLength(0);
                    if (arrayList2.size() != 1 || !((String) arrayList2.get(0)).isEmpty()) {
                        arrayList.add(arrayList2);
                    }
                    arrayList2 = new ArrayList();
                } else {
                    sb.append(charAt);
                }
            }
            i2++;
        }
        if (sb.length() > 0 || !arrayList2.isEmpty()) {
            arrayList2.add(sb.toString());
            arrayList.add(arrayList2);
        }
        return arrayList;
    }

    public static BookModel parseRtf(File file, String str, boolean z) throws IOException {
        BookModel bookModel = new BookModel();
        bookModel.format = "rtf";
        bookModel.renderKind = "reflow";
        if (z) {
            bookModel.chapters.add(new BookModel.Chapter(0, "rtf-0", IoUtils.stripExtension(str), ""));
            return bookModel;
        }
        return buildTextChapters(bookModel, rtfToPlainText(new String(IoUtils.readFileBytes(file, MAX_TEXT_BYTES), StandardCharsets.ISO_8859_1)), IoUtils.stripExtension(str), false, false);
    }

    public static String rtfToPlainText(String str) {
        int i;
        int i2;
        int i3;
        char c;
        int i4;
        Charset forName = Charset.forName("windows-1251");
        int i5 = 0;
        Matcher matcher = Pattern.compile("\\\\ansicpg(\\d+)").matcher(str.substring(0, Math.min(str.length(), 1024)));
        if (matcher.find()) {
            Charset resolveCharset = CharsetDetector.resolveCharset("windows-" + matcher.group(1));
            if (resolveCharset != null) {
                forName = resolveCharset;
            }
        }
        StringBuilder sb = new StringBuilder(str.length() / 2);
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        int length = str.length();
        int i6 = 128;
        int[] iArr = new int[128];
        iArr[0] = 1;
        int i7 = 0;
        int i8 = 0;
        int i9 = -1;
        while (i7 < length) {
            char charAt = str.charAt(i7);
            if (charAt == '{') {
                flushHex(byteArrayOutputStream, sb, forName);
                i8++;
                if (i8 < i6) {
                    iArr[i8] = iArr[i8 - 1];
                }
            } else if (charAt == '}') {
                flushHex(byteArrayOutputStream, sb, forName);
                if (i9 == i8) {
                    i9 = -1;
                }
                i8 = Math.max(i5, i8 - 1);
            } else {
                if (charAt == '\\') {
                    int i10 = i7 + 1;
                    if (i10 >= length) {
                        break;
                    }
                    char charAt2 = str.charAt(i10);
                    if (charAt2 == '\'' && (i4 = i7 + 3) < length) {
                        int hexByte = hexByte(str.charAt(i7 + 2), str.charAt(i4));
                        if (i9 < 0 && hexByte >= 0) {
                            byteArrayOutputStream.write(hexByte);
                        }
                        i7 += 4;
                        i5 = 0;
                        i6 = 128;
                    } else {
                        flushHex(byteArrayOutputStream, sb, forName);
                        if (charAt2 == '\\' || charAt2 == '{' || charAt2 == '}') {
                            i = 0;
                            if (i9 < 0) {
                                sb.append(charAt2);
                            }
                        } else {
                            if (charAt2 == '~') {
                                if (i9 < 0) {
                                    sb.append((char) 160);
                                }
                            } else if (charAt2 != '-') {
                                if (charAt2 == '_') {
                                    if (i9 < 0) {
                                        sb.append('-');
                                    }
                                } else if (charAt2 == '*') {
                                    if (i9 < 0) {
                                        i9 = i8;
                                    }
                                } else if (charAt2 == '\r' || charAt2 == '\n') {
                                    i = 0;
                                    if (i9 < 0) {
                                        sb.append('\n');
                                    }
                                } else if ((charAt2 < 'a' || charAt2 > 'z') && (charAt2 < 'A' || charAt2 > 'Z')) {
                                    i = 0;
                                } else {
                                    int i11 = i10;
                                    while (i11 < length && ((str.charAt(i11) >= 'a' && str.charAt(i11) <= 'z') || (str.charAt(i11) >= 'A' && str.charAt(i11) <= 'Z'))) {
                                        i11++;
                                    }
                                    String substring = str.substring(i10, i11);
                                    if (i11 >= length || str.charAt(i11) != '-') {
                                        i2 = 0;
                                        i3 = 1;
                                    } else {
                                        i11++;
                                        i2 = 0;
                                        i3 = -1;
                                    }
                                    boolean z = false;
                                    while (i11 < length && str.charAt(i11) >= '0' && str.charAt(i11) <= '9') {
                                        i2 = (i2 * 10) + (str.charAt(i11) - '0');
                                        i11++;
                                        z = true;
                                    }
                                    int i12 = i2 * i3;
                                    if (i11 < length && str.charAt(i11) == ' ') {
                                        i11++;
                                    }
                                    if (i9 < 0) {
                                        if ("fonttbl".equals(substring) || "colortbl".equals(substring) || "stylesheet".equals(substring) || "info".equals(substring) || "pict".equals(substring) || "object".equals(substring) || "header".equals(substring) || "footer".equals(substring) || "listtable".equals(substring) || "listoverridetable".equals(substring) || "revtbl".equals(substring) || "themedata".equals(substring) || "datastore".equals(substring) || "colorschememapping".equals(substring)) {
                                            i = 0;
                                            i7 = i11;
                                            i9 = i8;
                                        } else {
                                            if ("par".equals(substring) || "line".equals(substring)) {
                                                i = 0;
                                                c = '\n';
                                            } else if ("row".equals(substring)) {
                                                c = '\n';
                                                i = 0;
                                            } else {
                                                if ("tab".equals(substring) || "cell".equals(substring)) {
                                                    i = 0;
                                                    sb.append('\t');
                                                } else if ("emdash".equals(substring)) {
                                                    sb.append((char) 8212);
                                                } else if ("endash".equals(substring)) {
                                                    sb.append((char) 8211);
                                                } else if ("lquote".equals(substring)) {
                                                    sb.append((char) 8216);
                                                } else if ("rquote".equals(substring)) {
                                                    sb.append((char) 8217);
                                                } else if ("ldblquote".equals(substring)) {
                                                    sb.append((char) 171);
                                                } else if ("rdblquote".equals(substring)) {
                                                    sb.append((char) 187);
                                                } else if (!"uc".equals(substring) || !z) {
                                                    i = 0;
                                                    if ("u".equals(substring) && z) {
                                                        if (i12 < 0) {
                                                            i12 += 65536;
                                                        }
                                                        sb.append((char) i12);
                                                        int i13 = i8 < 128 ? iArr[i8] : 1;
                                                        for (int i14 = 0; i14 < i13 && i11 < length; i14++) {
                                                            if (str.charAt(i11) == '\\' && i11 + 3 < length) {
                                                                if (str.charAt(i11 + 1) == '\'') {
                                                                    i11 += 4;
                                                                }
                                                            }
                                                            if (str.charAt(i11) != '{') {
                                                                if (str.charAt(i11) != '}') {
                                                                    i11++;
                                                                }
                                                            }
                                                        }
                                                    }
                                                } else if (i8 < 128) {
                                                    i = 0;
                                                    iArr[i8] = Math.max(0, Math.min(8, i12));
                                                }
                                                i7 = i11;
                                            }
                                            sb.append(c);
                                            i7 = i11;
                                        }
                                    }
                                    i = 0;
                                    i7 = i11;
                                }
                            }
                            i7 += 2;
                            i = 0;
                        }
                        i7 += 2;
                    }
                } else {
                    i = 0;
                    if (charAt != '\r' && charAt != '\n') {
                        flushHex(byteArrayOutputStream, sb, forName);
                        if (i9 < 0) {
                            sb.append(charAt);
                        }
                    }
                    i7++;
                }
                i5 = i;
                i6 = 128;
            }
            i7++;
            i = i5;
            i5 = i;
            i6 = 128;
        }
        flushHex(byteArrayOutputStream, sb, forName);
        return sb.toString().replaceAll("\\n{3,}", "\n\n").trim();
    }

    private static void flushHex(ByteArrayOutputStream byteArrayOutputStream, StringBuilder sb, Charset charset) {
        if (byteArrayOutputStream.size() > 0) {
            sb.append(new String(byteArrayOutputStream.toByteArray(), charset));
            byteArrayOutputStream.reset();
        }
    }

    private static int hexByte(char c, char c2) {
        int digit = Character.digit(c, 16);
        int digit2 = Character.digit(c2, 16);
        if (digit < 0 || digit2 < 0) {
            return -1;
        }
        return (digit << 4) | digit2;
    }

    public static BookModel parseTextOrMarkdown(File file, String str, boolean z, boolean z2) throws IOException {
        BookModel bookModel = new BookModel();
        String lowerCase = str.toLowerCase(Locale.ROOT);
        bookModel.format = z ? "md" : "txt";
        bookModel.renderKind = "reflow";
        boolean z3 = lowerCase.endsWith(".json") || lowerCase.endsWith(".xml") || lowerCase.endsWith(".yaml") || lowerCase.endsWith(".yml") || lowerCase.endsWith(".ini") || lowerCase.endsWith(".log");
        if (z2) {
            String decodeText = CharsetDetector.decodeText(IoUtils.readFileBytes(file, 4096));
            String stripExtension = IoUtils.stripExtension(str);
            if (z) {
                String[] split = decodeText.split("\\r?\\n");
                int length = split.length;
                int i = 0;
                while (true) {
                    if (i >= length) {
                        break;
                    }
                    String str2 = split[i];
                    if (str2.startsWith("# ")) {
                        bookModel.title = str2.substring(2).trim();
                        break;
                    }
                    i++;
                }
            }
            if (bookModel.title.isEmpty()) {
                bookModel.title = stripExtension;
            }
            bookModel.chapters.add(new BookModel.Chapter(0, "t-0", bookModel.title, ""));
            return bookModel;
        }
        return buildTextChapters(bookModel, CharsetDetector.decodeText(IoUtils.readFileBytes(file, MAX_TEXT_BYTES)).replace("\r\n", "\n").replace("\r", "\n"), IoUtils.stripExtension(str), z, z3);
    }

    private static BookModel buildTextChapters(BookModel bookModel, String str, String str2, boolean z, boolean z2) {
        if (z2) {
            bookModel.chapters.add(new BookModel.Chapter(0, "code-0", str2, "<pre class=\"code-block\"><code>" + IoUtils.escapeHtml(str) + "</code></pre>"));
            bookModel.recomputeStats();
            return bookModel;
        }
        if (z) {
            String[] split = str.split("\n", -1);
            ArrayList arrayList = new ArrayList();
            ArrayList arrayList2 = new ArrayList();
            StringBuilder sb = new StringBuilder();
            boolean z3 = false;
            for (String str3 : split) {
                if (str3.trim().startsWith("```")) {
                    z3 = !z3;
                }
                if (!z3 && (str3.startsWith("# ") || (str3.startsWith("## ") && sb.length() > 4000))) {
                    if (sb.toString().trim().length() > 0) {
                        arrayList.add(str2);
                        arrayList2.add(sb);
                        sb = new StringBuilder();
                    }
                    str2 = str3.replaceFirst("^#+\\s+", "").trim();
                    if (bookModel.title.isEmpty() && str3.startsWith("# ")) {
                        bookModel.title = str2;
                    }
                }
                sb.append(str3);
                sb.append('\n');
            }
            if (sb.toString().trim().length() > 0 || arrayList2.isEmpty()) {
                arrayList.add(str2);
                arrayList2.add(sb);
            }
            for (int i = 0; i < arrayList2.size(); i++) {
                bookModel.chapters.add(new BookModel.Chapter(i, "md-" + i, (String) arrayList.get(i), renderMarkdown(((StringBuilder) arrayList2.get(i)).toString())));
                bookModel.toc.add(new BookModel.TocItem((String) arrayList.get(i), i, 0, ""));
            }
            bookModel.recomputeStats();
            return bookModel;
        }
        String[] split2 = str.split("\n", -1);
        ArrayList arrayList3 = new ArrayList();
        ArrayList arrayList4 = new ArrayList();
        StringBuilder sb2 = new StringBuilder();
        int i2 = 0;
        int i3 = 0;
        while (i2 < split2.length) {
            String trim = split2[i2].trim();
            if (!trim.isEmpty()) {
                int i4 = i2 + 1;
                boolean z4 = (i2 == 0 || split2[i2 + (-1)].trim().isEmpty()) && trim.length() <= 90 && (TXT_HEADING_RE.matcher(trim).matches() || ((i4 >= split2.length || split2[i4].trim().isEmpty()) && ROMAN_HEADING_RE.matcher(trim).matches()));
                if (z4 && i3 > 500) {
                    arrayList3.add(str2);
                    arrayList4.add(sb2);
                    StringBuilder sb3 = new StringBuilder();
                    sb3.append("<h2 class=\"chapter-title\">");
                    sb3.append(IoUtils.escapeHtml(trim));
                    sb3.append("</h2>");
                    sb2 = sb3;
                    i3 = 0;
                } else if (z4 && i3 == 0) {
                    sb2.append("<h2 class=\"chapter-title\">");
                    sb2.append(IoUtils.escapeHtml(trim));
                    sb2.append("</h2>");
                    i3 += trim.length();
                } else {
                    if (i3 >= TARGET_TXT_CHAPTER_CHARS) {
                        arrayList3.add(str2);
                        arrayList4.add(sb2);
                        sb2 = new StringBuilder();
                        str2 = "Часть " + (arrayList3.size() + 1);
                        i3 = 0;
                    }
                    sb2.append("<p>");
                    sb2.append(IoUtils.escapeHtml(trim));
                    sb2.append("</p>");
                    i3 += trim.length();
                }
                str2 = trim;
            }
            i2++;
        }
        if (sb2.length() > 0 || arrayList4.isEmpty()) {
            arrayList3.add(str2);
            if (sb2.length() <= 0) {
                sb2 = new StringBuilder("<p>Пустой файл.</p>");
            }
            arrayList4.add(sb2);
        }
        for (int i5 = 0; i5 < arrayList4.size(); i5++) {
            bookModel.chapters.add(new BookModel.Chapter(i5, "txt-" + i5, (String) arrayList3.get(i5), ((StringBuilder) arrayList4.get(i5)).toString()));
            bookModel.toc.add(new BookModel.TocItem((String) arrayList3.get(i5), i5, 0, ""));
        }
        bookModel.recomputeStats();
        return bookModel;
    }

    public static String renderMarkdown(String str) {
        int i;
        String[] split = str.replace("\r\n", "\n").split("\n", -1);
        StringBuilder sb = new StringBuilder(str.length() + 128);
        StringBuilder sb2 = new StringBuilder();
        int i2 = 0;
        boolean z = false;
        boolean z2 = false;
        boolean z3 = false;
        boolean z4 = false;
        while (i2 < split.length) {
            String str2 = split[i2];
            String trim = str2.trim();
            if (trim.startsWith("```")) {
                flushMdPara(sb2, sb);
                if (z2) {
                    sb.append("</ul>");
                    z2 = false;
                }
                if (z3) {
                    sb.append("</ol>");
                    z3 = false;
                }
                if (z4) {
                    sb.append("</blockquote>");
                    z4 = false;
                }
                if (!z) {
                    sb.append("<pre class=\"code-block\"><code>");
                    z = true;
                } else {
                    sb.append("</code></pre>");
                    z = false;
                }
            } else if (z) {
                sb.append(IoUtils.escapeHtml(str2));
                sb.append('\n');
            } else if (trim.isEmpty()) {
                flushMdPara(sb2, sb);
                if (z2) {
                    sb.append("</ul>");
                    z2 = false;
                }
                if (z3) {
                    sb.append("</ol>");
                    z3 = false;
                }
                if (z4) {
                    sb.append("</blockquote>");
                    z4 = false;
                }
            } else if (trim.matches("^(?:---|\\*\\*\\*|___)+$")) {
                flushMdPara(sb2, sb);
                sb.append("<hr>");
            } else {
                Matcher matcher = Pattern.compile("^(#{1,6})\\s+(.+)$").matcher(trim);
                if (matcher.matches()) {
                    flushMdPara(sb2, sb);
                    if (z2) {
                        sb.append("</ul>");
                        z2 = false;
                    }
                    if (z3) {
                        sb.append("</ol>");
                        z3 = false;
                    }
                    int min = Math.min(6, matcher.group(1).length());
                    sb.append("<h");
                    sb.append(min);
                    sb.append(">");
                    sb.append(renderMdInline(matcher.group(2)));
                    sb.append("</h");
                    sb.append(min);
                    sb.append(">");
                } else if (trim.startsWith(">")) {
                    flushMdPara(sb2, sb);
                    if (!z4) {
                        sb.append("<blockquote>");
                        z4 = true;
                    }
                    String replaceFirst = trim.replaceFirst("^>\\s?", "");
                    sb.append("<p>");
                    sb.append(renderMdInline(replaceFirst));
                    sb.append("</p>");
                } else {
                    if (z4) {
                        sb.append("</blockquote>");
                        z4 = false;
                    }
                    if (trim.contains("|") && (i = i2 + 1) < split.length && split[i].trim().matches("^\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?$")) {
                        flushMdPara(sb2, sb);
                        sb.append("<div class=\"table-scroll\"><table><tr>");
                        for (String str3 : splitMdTableRow(trim)) {
                            sb.append("<th>");
                            sb.append(renderMdInline(str3));
                            sb.append("</th>");
                        }
                        sb.append("</tr>");
                        int i3 = i2 + 2;
                        while (i3 < split.length && split[i3].trim().contains("|") && !split[i3].trim().isEmpty()) {
                            sb.append("<tr>");
                            for (String str4 : splitMdTableRow(split[i3].trim())) {
                                sb.append("<td>");
                                sb.append(renderMdInline(str4));
                                sb.append("</td>");
                            }
                            sb.append("</tr>");
                            i3++;
                        }
                        i2 = i3 - 1;
                        sb.append("</table></div>");
                    } else {
                        Matcher matcher2 = Pattern.compile("^[-*+]\\s+(.+)$").matcher(trim);
                        if (matcher2.matches()) {
                            flushMdPara(sb2, sb);
                            if (z3) {
                                sb.append("</ol>");
                                z3 = false;
                            }
                            if (!z2) {
                                sb.append("<ul>");
                                z2 = true;
                            }
                            sb.append("<li>");
                            sb.append(renderMdInline(matcher2.group(1)));
                            sb.append("</li>");
                        } else {
                            Matcher matcher3 = Pattern.compile("^\\d+\\.\\s+(.+)$").matcher(trim);
                            if (matcher3.matches()) {
                                flushMdPara(sb2, sb);
                                if (z2) {
                                    sb.append("</ul>");
                                    z2 = false;
                                }
                                if (!z3) {
                                    sb.append("<ol>");
                                    z3 = true;
                                }
                                sb.append("<li>");
                                sb.append(renderMdInline(matcher3.group(1)));
                                sb.append("</li>");
                            } else {
                                if (sb2.length() > 0) {
                                    sb2.append(' ');
                                }
                                sb2.append(trim);
                            }
                        }
                    }
                }
            }
            i2++;
        }
        flushMdPara(sb2, sb);
        if (z) {
            sb.append("</code></pre>");
        }
        if (z2) {
            sb.append("</ul>");
        }
        if (z3) {
            sb.append("</ol>");
        }
        if (z4) {
            sb.append("</blockquote>");
        }
        return sb.toString();
    }

    private static List<String> splitMdTableRow(String str) {
        if (str.startsWith("|")) {
            str = str.substring(1);
        }
        if (str.endsWith("|")) {
            str = str.substring(0, str.length() - 1);
        }
        String[] split = str.split("\\|");
        ArrayList arrayList = new ArrayList();
        for (String str2 : split) {
            arrayList.add(str2.trim());
        }
        return arrayList;
    }

    private static void flushMdPara(StringBuilder sb, StringBuilder sb2) {
        if (sb.length() > 0) {
            sb2.append("<p>");
            sb2.append(renderMdInline(sb.toString()));
            sb2.append("</p>");
            sb.setLength(0);
        }
    }

    private static String renderMdInline(String str) {
        return IoUtils.escapeHtml(str).replaceAll("`([^`]+)`", "<code>$1</code>").replaceAll("\\*\\*([^*]+)\\*\\*", "<strong>$1</strong>").replaceAll("__([^_]+)__", "<strong>$1</strong>").replaceAll("\\*([^*]+)\\*", "<em>$1</em>").replaceAll("~~([^~]+)~~", "<del>$1</del>").replaceAll("\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)", "<a href=\"$2\" rel=\"noopener\">$1</a>");
    }

    public static BookModel parseHtml(File file, String str, boolean z) throws IOException {
        BookModel bookModel = new BookModel();
        bookModel.format = "html";
        bookModel.renderKind = "reflow";
        String decodeHtml = CharsetDetector.decodeHtml(IoUtils.readFileBytes(file, z ? 65536 : MAX_TEXT_BYTES));
        Matcher matcher = Pattern.compile("<title[^>]*>(.*?)</title>", 34).matcher(decodeHtml);
        if (matcher.find()) {
            String stripHtmlTags = IoUtils.stripHtmlTags(matcher.group(1));
            if (!stripHtmlTags.isEmpty()) {
                bookModel.title = stripHtmlTags;
            }
        }
        if (bookModel.title.isEmpty()) {
            bookModel.title = IoUtils.stripExtension(str);
        }
        if (z) {
            bookModel.chapters.add(new BookModel.Chapter(0, "ht-0", bookModel.title, ""));
            return bookModel;
        }
        Matcher matcher2 = Pattern.compile("<body[^>]*>(.*)</body>", 34).matcher(decodeHtml);
        if (matcher2.find()) {
            decodeHtml = matcher2.group(1);
        }
        Matcher matcher3 = Pattern.compile("<(h[1-3])([^>]*)>(.*?)</\\1>", 34).matcher(decodeHtml.replaceAll("(?is)<(script|style|iframe|object|embed|form|link|meta|noscript)[^>]*>.*?</\\1>", "").replaceAll("(?is)<(script|link|meta|iframe|embed|base)[^>]*/?>", "").replaceAll("(?i)\\s+on[a-z]+\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[^\\s>]+)", "").replaceAll("(?i)(href|src)\\s*=\\s*([\"'])\\s*javascript:[^\"']*\\2", "$1=$2#$2").replaceAll("(?i)(?:background(?:-color)?|color|font-family|font-size)\\s*:[^;\"']+;?", ""));
        StringBuffer stringBuffer = new StringBuffer();
        int i = 0;
        while (matcher3.find()) {
            String lowerCase = matcher3.group(1).toLowerCase(Locale.ROOT);
            String stripHtmlTags2 = IoUtils.stripHtmlTags(matcher3.group(3));
            StringBuilder sb = new StringBuilder();
            sb.append("hh-");
            i++;
            sb.append(i);
            String sb2 = sb.toString();
            if (!stripHtmlTags2.isEmpty() && stripHtmlTags2.length() < 120) {
                bookModel.toc.add(new BookModel.TocItem(stripHtmlTags2, 0, lowerCase.charAt(1) - '1', sb2));
            }
            matcher3.appendReplacement(stringBuffer, Matcher.quoteReplacement("<" + lowerCase + " id=\"" + sb2 + "\">" + matcher3.group(3) + "</" + lowerCase + ">"));
        }
        matcher3.appendTail(stringBuffer);
        bookModel.chapters.add(new BookModel.Chapter(0, "ht-0", bookModel.title, stringBuffer.toString()));
        bookModel.recomputeStats();
        return bookModel;
    }

    public static BookModel parseCbz(File file, String str, boolean z) throws IOException {
        BookModel bookModel = new BookModel();
        bookModel.format = "cbz";
        bookModel.renderKind = "images";
        bookModel.title = IoUtils.stripExtension(str);
        ZipFile zipFile = new ZipFile(file);
        try {
            ArrayList arrayList = new ArrayList();
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry nextElement = entries.nextElement();
                if (!nextElement.isDirectory() && isImageFileName(nextElement.getName())) {
                    arrayList.add(nextElement.getName());
                }
            }
            Collections.sort(arrayList, NATURAL_ORDER);
            if (arrayList.isEmpty()) {
                throw new IOException("CBZ не содержит изображений");
            }
            for (int i = 0; i < arrayList.size(); i++) {
                String str2 = (String) arrayList.get(i);
                int lastIndexOf = str2.lastIndexOf(47);
                bookModel.imagePages.add(new BookModel.ImagePage(i, str2, lastIndexOf >= 0 ? str2.substring(lastIndexOf + 1) : str2, guessImageMime(str2)));
            }
            ZipEntry entry = zipFile.getEntry((String) arrayList.get(0));
            if (entry != null) {
                InputStream inputStream = zipFile.getInputStream(entry);
                try {
                    bookModel.coverBytes = IoUtils.readBytes(inputStream, 8388608);
                    if (inputStream != null) {
                        inputStream.close();
                    }
                } finally {
                }
            }
            return bookModel;
        } finally {
            IoUtils.closeQuietly(zipFile);
        }
    }

    public static BookModel parseSingleImage(File file, String str, boolean z) throws IOException {
        BookModel bookModel = new BookModel();
        bookModel.format = "image";
        bookModel.renderKind = "images";
        bookModel.title = IoUtils.stripExtension(str);
        bookModel.imagePages.add(new BookModel.ImagePage(0, "__self__", str, guessImageMime(str)));
        if (z && file.length() <= 10485760) {
            bookModel.coverBytes = IoUtils.readFileBytes(file, 10485760);
        }
        return bookModel;
    }

    public static String guessImageMime(String str) {
        String lowerCase = str == null ? "" : str.toLowerCase(Locale.ROOT);
        return lowerCase.endsWith(".png") ? "image/png" : lowerCase.endsWith(".webp") ? "image/webp" : lowerCase.endsWith(".gif") ? "image/gif" : lowerCase.endsWith(".bmp") ? "image/bmp" : lowerCase.endsWith(".svg") ? "image/svg+xml" : "image/jpeg";
    }

    private static Document parseXml(String str) throws Exception {
        DocumentBuilderFactory newInstance = DocumentBuilderFactory.newInstance();
        newInstance.setNamespaceAware(true);
        try {
            newInstance.setFeature("http://xml.org/sax/features/external-general-entities", false);
            newInstance.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        } catch (Exception unused) {
        }
        return newInstance.newDocumentBuilder().parse(new InputSource(new StringReader(str)));
    }

    private static String localTag(Element element) {
        String localName = element.getLocalName();
        if (localName != null && !localName.isEmpty()) {
            return localName;
        }
        String tagName = element.getTagName();
        int indexOf = tagName.indexOf(58);
        return indexOf >= 0 ? tagName.substring(indexOf + 1) : tagName;
    }

    private static Element directChild(Element element, String str) {
        NodeList childNodes = element.getChildNodes();
        for (int i = 0; i < childNodes.getLength(); i++) {
            if ((childNodes.item(i) instanceof Element) && str.equals(localTag((Element) childNodes.item(i)))) {
                return (Element) childNodes.item(i);
            }
        }
        return null;
    }

    private static Element findFirstElement(Node node, String str) {
        NodeList elementsByTagName;
        if (node instanceof Document) {
            elementsByTagName = ((Document) node).getElementsByTagName("*");
        } else {
            elementsByTagName = ((Element) node).getElementsByTagName("*");
        }
        for (int i = 0; i < elementsByTagName.getLength(); i++) {
            Element element = (Element) elementsByTagName.item(i);
            if (str.equals(localTag(element))) {
                return element;
            }
        }
        return null;
    }

    private static String firstTagText(Document document, String str) {
        String textContent;
        Element findFirstElement = findFirstElement(document, str);
        return (findFirstElement == null || (textContent = findFirstElement.getTextContent()) == null) ? "" : textContent.replaceAll("\\s+", " ").trim();
    }

    private static boolean hasOnProp(Element element, String str) {
        Element directChild = directChild(element, str);
        if (directChild == null) {
            return false;
        }
        String attrByLocal = attrByLocal(directChild, "val");
        return ("0".equals(attrByLocal) || "false".equalsIgnoreCase(attrByLocal)) ? false : true;
    }

    private static String attrByLocal(Element element, String str) {
        for (int i = 0; i < element.getAttributes().getLength(); i++) {
            Node item = element.getAttributes().item(i);
            String nodeName = item.getNodeName();
            int indexOf = nodeName.indexOf(58);
            if (indexOf >= 0) {
                nodeName = nodeName.substring(indexOf + 1);
            }
            if (str.equals(nodeName)) {
                return item.getNodeValue();
            }
        }
        return "";
    }

    private static String assetUrl(String str, String str2) {
        try {
            return "https://appassets.lista.app/asset/" + str + "/" + URLEncoder.encode(str2, "UTF-8").replace("+", "%20");
        } catch (Exception unused) {
            return "https://appassets.lista.app/asset/" + str + "/" + str2;
        }
    }
}
