package app.lista.reader;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
public final class CharsetDetector {
    private static final String FREQ_RU_COMMON = "оеаинтсрвлкмдпуяыьгзбчйхжшюцщэфъё";
    private static final Pattern XML_ENCODING = Pattern.compile("<\\?xml[^>]*encoding\\s*=\\s*[\"']([^\"']+)[\"']", 2);
    private static final Pattern HTML_CHARSET = Pattern.compile("charset\\s*=\\s*[\"']?([a-zA-Z0-9_\\-]+)", 2);

    private CharsetDetector() {
    }

    public static String decodeXml(byte[] bArr) {
        Charset resolveCharset;
        if (bArr == null || bArr.length == 0) {
            return "";
        }
        if (bArr.length >= 3 && (bArr[0] & 255) == 239 && (bArr[1] & 255) == 187 && (bArr[2] & 255) == 191) {
            return new String(bArr, 3, bArr.length - 3, StandardCharsets.UTF_8);
        }
        if (bArr.length >= 2) {
            int i = bArr[0] & 255;
            int i2 = bArr[1] & 255;
            if (i == 255 && i2 == 254) {
                return new String(bArr, 2, bArr.length - 2, StandardCharsets.UTF_16LE);
            }
            if (i == 254 && i2 == 255) {
                return new String(bArr, 2, bArr.length - 2, StandardCharsets.UTF_16BE);
            }
        }
        Matcher matcher = XML_ENCODING.matcher(new String(bArr, 0, Math.min(bArr.length, 512), StandardCharsets.ISO_8859_1));
        if (matcher.find() && (resolveCharset = resolveCharset(matcher.group(1))) != null) {
            if (StandardCharsets.UTF_8.equals(resolveCharset) && !isValidUtf8(bArr, Math.min(bArr.length, 131072))) {
                return decodeText(bArr);
            }
            return new String(bArr, resolveCharset);
        }
        return decodeText(bArr);
    }

    public static String decodeHtml(byte[] bArr) {
        Charset resolveCharset;
        if (bArr == null || bArr.length == 0) {
            return "";
        }
        if (bArr.length >= 3 && (bArr[0] & 255) == 239 && (bArr[1] & 255) == 187 && (bArr[2] & 255) == 191) {
            return new String(bArr, 3, bArr.length - 3, StandardCharsets.UTF_8);
        }
        if (isValidUtf8(bArr, Math.min(bArr.length, 131072))) {
            return new String(bArr, StandardCharsets.UTF_8);
        }
        Matcher matcher = HTML_CHARSET.matcher(new String(bArr, 0, Math.min(bArr.length, 2048), StandardCharsets.ISO_8859_1));
        if (matcher.find() && (resolveCharset = resolveCharset(matcher.group(1))) != null && !StandardCharsets.UTF_8.equals(resolveCharset)) {
            return new String(bArr, resolveCharset);
        }
        return decodeText(bArr);
    }

    /* JADX WARN: Code restructure failed: missing block: B:42:0x007d, code lost:
    
        if ((r2 & 1) == 0) goto L34;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public static String decodeText(byte[] bArr) {
        int i;
        if (bArr == null || bArr.length == 0) {
            return "";
        }
        if (bArr.length >= 3 && (bArr[0] & 255) == 239 && (bArr[1] & 255) == 187 && (bArr[2] & 255) == 191) {
            return new String(bArr, 3, bArr.length - 3, StandardCharsets.UTF_8);
        }
        if (bArr.length >= 2) {
            int i2 = bArr[0] & 255;
            int i3 = bArr[1] & 255;
            if (i2 == 255 && i3 == 254) {
                return new String(bArr, 2, bArr.length - 2, StandardCharsets.UTF_16LE);
            }
            if (i2 == 254 && i3 == 255) {
                return new String(bArr, 2, bArr.length - 2, StandardCharsets.UTF_16BE);
            }
        }
        int min = Math.min(bArr.length, 4096);
        int i4 = 0;
        int i5 = 0;
        int i6 = 0;
        int i7 = 0;
        int i8 = 0;
        int i9 = 0;
        while (i4 < min) {
            int i10 = bArr[i4] & 255;
            if (i10 == 0) {
                if ((i4 & 1) == 0) {
                    i7++;
                    i8++;
                } else {
                    i5++;
                    i6++;
                }
            } else if (i10 != 4) {
                if (i10 >= 128) {
                    i9++;
                }
            }
            i4++;
        }
        if (min >= 16 && (bArr.length & 1) == 0) {
            int i11 = min / 5;
            if ((i5 > i11 && i7 < min / 20) || (i6 > (i = (min * 2) / 5) && i8 < min / 10 && i5 > 0)) {
                return new String(bArr, StandardCharsets.UTF_16LE);
            }
            if ((i7 > i11 && i5 < min / 20) || (i8 > i && i6 < min / 10 && i7 > 0)) {
                return new String(bArr, StandardCharsets.UTF_16BE);
            }
        }
        if (i9 == 0) {
            return new String(bArr, StandardCharsets.UTF_8);
        }
        if (isValidUtf8(bArr, Math.min(bArr.length, 262144))) {
            return new String(bArr, StandardCharsets.UTF_8);
        }
        int min2 = Math.min(bArr.length, 32768);
        String[] strArr = {"windows-1251", "KOI8-R", "IBM866"};
        Charset forName = Charset.forName("windows-1251");
        double d = -1.0E9d;
        for (int i12 = 0; i12 < 3; i12++) {
            String str = strArr[i12];
            Charset resolveCharset = resolveCharset(str);
            if (resolveCharset != null) {
                double scoreRussianText = scoreRussianText(new String(bArr, 0, min2, resolveCharset));
                if ("windows-1251".equals(str)) {
                    scoreRussianText += 5.0d;
                }
                if (scoreRussianText > d) {
                    forName = resolveCharset;
                    d = scoreRussianText;
                }
            }
        }
        return new String(bArr, forName);
    }

    /* JADX WARN: Code restructure failed: missing block: B:14:0x0025, code lost:
    
        if ((r4[r5 - 1] & 128) == 0) goto L16;
     */
    /* JADX WARN: Code restructure failed: missing block: B:15:0x0027, code lost:
    
        r5 = r5 - 1;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public static boolean isValidUtf8(byte[] bArr, int i) {
        int min = Math.min(bArr.length, i);
        if (min < bArr.length) {
            for (int i2 = 0; min > 0 && i2 < 4 && (bArr[min - 1] & 192) == 128; i2++) {
                min--;
            }
        }
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bArr, 0, min)) != null;
        } catch (CharacterCodingException unused) {
            return false;
        }
    }

    private static double scoreRussianText(String str) {
        double d = 0.0d;
        double d2;
        int i = 0;
        char c = ' ';
        int i2 = 0;
        double d3 = 0.0d;
        int i3 = 0;
        int i4 = 0;
        while (i < str.length()) {
            char charAt = str.charAt(i);
            if ((charAt < 1072 || charAt > 1103) && charAt != 1105) {
                if ((charAt >= 1040 && charAt <= 1071) || charAt == 1025) {
                    i4++;
                    if (c < 1072 || c > 1103) {
                        d2 = 0.4d;
                        d3 += d2;
                        i++;
                        c = charAt;
                    } else {
                        d = 4.5d;
                    }
                } else if (charAt < 9472 || charAt > 9631) {
                    if (charAt == 65533 || (charAt < ' ' && charAt != '\n' && charAt != '\r' && charAt != '\t')) {
                        i2++;
                        d = 8.0d;
                    }
                    i++;
                    c = charAt;
                } else {
                    i2 += 3;
                    d = 6.0d;
                }
                d3 -= d;
                i++;
                c = charAt;
            } else {
                i3++;
                if (FREQ_RU_COMMON.indexOf(charAt) >= 0) {
                    d3 += (33 - FREQ_RU_COMMON.indexOf(charAt)) * 0.28d;
                }
                if (c >= 1040 && c <= 1071) {
                    d3 += 0.6d;
                }
                if (c >= 1072 && c <= 1103) {
                    d2 = 0.8d;
                    d3 += d2;
                }
                i++;
                c = charAt;
            }
        }
        if (i3 + i4 > 20 && i4 > i3 * 1.4d) {
            d3 -= (i4 - i3) * 1.5d;
        }
        return d3 - (i2 * 2.0d);
    }

    public static Charset resolveCharset(String str) {
        if (str == null) {
            return null;
        }
        String lowerCase = str.trim().toLowerCase(Locale.ROOT);
        if (lowerCase.equals("cp1251") || lowerCase.equals("win-1251") || lowerCase.equals("win1251")) {
            lowerCase = "windows-1251";
        }
        if (lowerCase.equals("cp866") || lowerCase.equals("dos-866")) {
            lowerCase = "IBM866";
        }
        if (lowerCase.equals("utf8")) {
            lowerCase = "UTF-8";
        }
        try {
            return Charset.forName(lowerCase);
        } catch (Exception unused) {
            return null;
        }
    }
}
