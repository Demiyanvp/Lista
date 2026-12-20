package app.lista.reader;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class IoUtils {
    private static final int BUFFER_SIZE = 16384;

    private IoUtils() {
    }

    public static String uuid() {
        return UUID.randomUUID().toString();
    }

    public static void closeQuietly(Closeable closeable) {
        if (closeable != null) {
            try {
                closeable.close();
            } catch (Exception unused) {
            }
        }
    }

    public static long copy(InputStream inputStream, OutputStream outputStream) throws IOException {
        byte[] bArr = new byte[BUFFER_SIZE];
        long j = 0;
        while (true) {
            int read = inputStream.read(bArr);
            if (read == -1) {
                return j;
            }
            outputStream.write(bArr, 0, read);
            j += read;
        }
    }

    public static byte[] readBytes(InputStream inputStream, int i) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        byte[] bArr = new byte[BUFFER_SIZE];
        int i2 = 0;
        do {
            int read = inputStream.read(bArr);
            if (read == -1) {
                break;
            }
            int min = Math.min(read, i - i2);
            if (min > 0) {
                byteArrayOutputStream.write(bArr, 0, min);
                i2 += min;
            }
        } while (i2 < i);
        return byteArrayOutputStream.toByteArray();
    }

    public static byte[] readFileBytes(File file, int i) throws IOException {
        FileInputStream fileInputStream = new FileInputStream(file);
        try {
            return readBytes(fileInputStream, i);
        } finally {
            closeQuietly(fileInputStream);
        }
    }

    public static void writeFileBytes(File file, byte[] bArr) throws IOException {
        File parentFile = file.getParentFile();
        if (parentFile != null && !parentFile.exists()) {
            parentFile.mkdirs();
        }
        FileOutputStream fileOutputStream = new FileOutputStream(file);
        try {
            fileOutputStream.write(bArr);
        } finally {
            closeQuietly(fileOutputStream);
        }
    }

    public static String sha256(InputStream inputStream) throws IOException {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            byte[] bArr = new byte[BUFFER_SIZE];
            while (true) {
                int read = inputStream.read(bArr);
                if (read != -1) {
                    messageDigest.update(bArr, 0, read);
                } else {
                    return toHex(messageDigest.digest());
                }
            }
        } catch (Exception e) {
            if (e instanceof IOException) {
                throw ((IOException) e);
            }
            throw new IOException("SHA-256 unavailable", e);
        }
    }

    public static String fastFileFingerprint(File file) throws IOException {
        long length = file.length();
        if (length <= 1048576) {
            try {
                return sha256(new FileInputStream(file));
            } finally {
            }
        }
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            messageDigest.update(Long.toString(length).getBytes("UTF-8"));
            FileInputStream fileInputStream = new FileInputStream(file);
            try {
                byte[] firstSample = readBytes(fileInputStream, 262144);
                messageDigest.update(firstSample);
                long length2 = (length - 262144) - firstSample.length;
                if (length2 > 0) {
                    long j = 0;
                    while (j < length2) {
                        long skip = fileInputStream.skip(length2 - j);
                        if (skip <= 0) {
                            break;
                        }
                        j += skip;
                    }
                }
                messageDigest.update(readBytes(fileInputStream, 262144));
                closeQuietly(fileInputStream);
                return "fh:" + toHex(messageDigest.digest());
            } finally {
            }
        } catch (Exception unused) {
            return "sz:" + length + ":" + file.getName();
        }
    }

    public static String toHex(byte[] bArr) {
        char[] charArray = "0123456789abcdef".toCharArray();
        char[] cArr = new char[bArr.length * 2];
        for (int i = 0; i < bArr.length; i++) {
            int i2 = bArr[i] & 255;
            int i3 = i * 2;
            cArr[i3] = charArray[i2 >>> 4];
            cArr[i3 + 1] = charArray[i2 & 15];
        }
        return new String(cArr);
    }

    public static String detectFormat(String str, String str2) {
        String lowerCase = str == null ? "" : str.trim().toLowerCase(Locale.ROOT);
        if (lowerCase.endsWith(".fb2.zip")) {
            return "fb2.zip";
        }
        if (lowerCase.endsWith(".fb2")) {
            return "fb2";
        }
        if (lowerCase.endsWith(".epub")) {
            return "epub";
        }
        if (lowerCase.endsWith(".pdf")) {
            return "pdf";
        }
        if (lowerCase.endsWith(".docx")) {
            return "docx";
        }
        if (lowerCase.endsWith(".xlsx") || lowerCase.endsWith(".xlsm")) {
            return "xlsx";
        }
        if (lowerCase.endsWith(".rtf")) {
            return "rtf";
        }
        if (lowerCase.endsWith(".cbz")) {
            return "cbz";
        }
        if (lowerCase.endsWith(".md") || lowerCase.endsWith(".markdown")) {
            return "md";
        }
        if (lowerCase.endsWith(".html") || lowerCase.endsWith(".htm") || lowerCase.endsWith(".xhtml")) {
            return "html";
        }
        if (lowerCase.endsWith(".csv") || lowerCase.endsWith(".tsv")) {
            return "csv";
        }
        if (lowerCase.endsWith(".txt") || lowerCase.endsWith(".log") || lowerCase.endsWith(".json") || lowerCase.endsWith(".xml") || lowerCase.endsWith(".ini") || lowerCase.endsWith(".yaml") || lowerCase.endsWith(".yml") || lowerCase.endsWith(".srt") || lowerCase.endsWith(".vtt")) {
            return "txt";
        }
        if (lowerCase.endsWith(".jpg") || lowerCase.endsWith(".jpeg") || lowerCase.endsWith(".png") || lowerCase.endsWith(".webp") || lowerCase.endsWith(".gif") || lowerCase.endsWith(".bmp")) {
            return "image";
        }
        String lowerCase2 = str2 == null ? "" : str2.toLowerCase(Locale.ROOT);
        return lowerCase2.contains("epub") ? "epub" : (lowerCase2.contains("fictionbook") || lowerCase2.contains("fb2")) ? lowerCase2.contains("zip") ? "fb2.zip" : "fb2" : lowerCase2.equals("application/pdf") ? "pdf" : lowerCase2.contains("wordprocessingml") ? "docx" : lowerCase2.contains("spreadsheetml") ? "xlsx" : lowerCase2.contains("rtf") ? "rtf" : (lowerCase2.contains("comicbook") || lowerCase2.contains("cbz")) ? "cbz" : lowerCase2.contains("markdown") ? "md" : lowerCase2.contains("html") ? "html" : (lowerCase2.contains("csv") || lowerCase2.contains("tab-separated")) ? "csv" : lowerCase2.startsWith("image/") ? "image" : lowerCase2.startsWith("text/") ? "txt" : (lowerCase.endsWith(".zip") || lowerCase2.equals("application/zip")) ? "zip" : "";
    }

    public static String stripExtension(String str) {
        if (str == null || str.isEmpty()) {
            return "Без названия";
        }
        if (str.toLowerCase(Locale.ROOT).endsWith(".fb2.zip")) {
            return str.substring(0, str.length() - 8).trim();
        }
        int lastIndexOf = str.lastIndexOf(46);
        if (lastIndexOf > 0) {
            return str.substring(0, lastIndexOf).replace('_', ' ').trim();
        }
        return str.replace('_', ' ').trim();
    }

    public static String escapeHtml(String str) {
        if (str == null || str.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(str.length() + 16);
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt == '\"') {
                sb.append("&quot;");
            } else if (charAt == '<') {
                sb.append("&lt;");
            } else if (charAt == '>') {
                sb.append("&gt;");
            } else if (charAt == '&') {
                sb.append("&amp;");
            } else if (charAt == '\'') {
                sb.append("&#39;");
            } else {
                sb.append(charAt);
            }
        }
        return sb.toString();
    }

    public static String stripHtmlTags(String str) {
        if (str == null || str.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(str.length());
        boolean z = false;
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt == '<') {
                sb.append(' ');
                z = true;
            } else if (charAt == '>') {
                z = false;
            } else if (!z) {
                sb.append(charAt);
            }
        }
        return decodeBasicEntities(sb.toString()).replaceAll("\\s+", " ").trim();
    }

    public static String decodeBasicEntities(String str) {
        if (str == null || str.indexOf(38) < 0) {
            return str == null ? "" : str;
        }
        return str.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&mdash;", "—").replace("&ndash;", "–").replace("&laquo;", "«").replace("&raquo;", "»").replace("&hellip;", "…");
    }

    public static String pickCoverColor(String str) {
        return new String[]{"pine", "sage", "moss", "cedar", "slate", "ochre", "clay", "plum"}[(str == null ? 0 : Math.abs(str.hashCode())) % 8];
    }

    public static String safeJsonString(String str) {
        if (str == null) {
            str = "";
        }
        return JSONObject.quote(str);
    }

    public static String okJson(Object obj) {
        try {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("ok", true);
            jSONObject.put("data", obj);
            return jSONObject.toString();
        } catch (Exception unused) {
            return "{\"ok\":true}";
        }
    }

    public static String errJson(String str) {
        try {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("ok", false);
            if (str == null) {
                str = "Неизвестная ошибка";
            }
            jSONObject.put("error", str);
            return jSONObject.toString();
        } catch (Exception unused) {
            return "{\"ok\":false,\"error\":\"Ошибка\"}";
        }
    }

    public static JSONArray parseStringArray(String str) {
        JSONArray jSONArray = new JSONArray();
        if (str != null && !str.trim().isEmpty()) {
            for (String str2 : str.split(",")) {
                String trim = str2.trim();
                if (!trim.isEmpty()) {
                    jSONArray.put(trim);
                }
            }
        }
        return jSONArray;
    }

    public static void deleteRecursive(File file) {
        File[] listFiles;
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory() && (listFiles = file.listFiles()) != null) {
            for (File file2 : listFiles) {
                deleteRecursive(file2);
            }
        }
        file.delete();
    }
}
