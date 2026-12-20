package app.lista.reader;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
public final class RussianNumberNormalizer {
    private static final Map<String, String> ABBR_MAP;
    private static final Set<String> FEM_NOUNS;
    private static final String[] HUNDREDS;
    private static final Map<String, String> LATIN_LEXICON;
    private static final Set<String> MONARCH_DAT;
    private static final Set<String> MONARCH_FEM;
    private static final Set<String> MONARCH_GEN;
    private static final String[] MONTHS_GEN;
    private static final Set<String> NEUT_NOUNS;
    private static final String[] ONES_F;
    private static final String[] ONES_M;
    private static final String[] ONES_N;
    private static final String[] ORD_HUND_STEM;
    private static final String[] ORD_ONES_F_ACC;
    private static final String[] ORD_ONES_F_GEN;
    private static final String[] ORD_ONES_F_NOM;
    private static final String[] ORD_ONES_M_DAT;
    private static final String[] ORD_ONES_M_GEN;
    private static final String[] ORD_ONES_M_NOM;
    private static final String[] ORD_ONES_M_PREP;
    private static final String[] ORD_ONES_N_NOM;
    private static final String[] ORD_TEENS_STEM;
    private static final String[] ORD_TENS_STEM;
    private static final String[] TEENS;
    private static final String[] TENS;
    private static final Locale RU = new Locale("ru", "RU");
    private static final Pattern INVISIBLE_RE = Pattern.compile("[\u00ad\u200b\u200c\u200d\u2060\ufeff]");
    private static final Pattern COMBINING_STRESS_RE = Pattern.compile("([АЕЁИОУЫЭЮЯаеёиоуыэюя])[́̀]");
    private static final Pattern GROUPED_NUM_RE = Pattern.compile("(?<![0-9])([0-9]{1,3})((?:[ \\u00A0\\u2009\\u202F][0-9]{3})+)(?![0-9])");
    private static final Pattern DATE_RE = Pattern.compile("(?<![0-9.])(0?[1-9]|[12][0-9]|3[01])\\.(0?[1-9]|1[0-2])\\.([12][0-9]{3})(?![0-9])");
    private static final Pattern TIME_RE = Pattern.compile("(?<![0-9:])([01]?[0-9]|2[0-3]):([0-5][0-9])(?![0-9:])");
    private static final Pattern YEAR_IN_RE = Pattern.compile("(?<![\\p{IsCyrillic}])([Вв])[ \\u00A0]+([12][0-9]{3})[ \\u00A0]+(году|г\\.)(?![\\p{IsCyrillic}])");
    private static final Pattern YEAR_GEN_RE = Pattern.compile("(?<![0-9])([12][0-9]{3})[ \\u00A0]+(года|г\\.)(?![\\p{IsCyrillic}])");
    private static final Pattern YEAR_NOM_RE = Pattern.compile("(?<![0-9])([12][0-9]{3})[ \\u00A0]+(год)(?![\\p{IsCyrillic}])");
    private static final Pattern YEAR_RANGE_RE = Pattern.compile("(?<![0-9])([12][0-9]{3})\\s*[\\-–—]\\s*([12][0-9]{3})[ \\u00A0]*(?:гг\\.|годов|годы)(?![\\p{IsCyrillic}])");
    private static final Pattern CURR_USD_PREFIX = Pattern.compile("\\$\\s*([0-9]+(?:[.,][0-9]+)?)");
    private static final Pattern CURR_EUR_PREFIX = Pattern.compile("€\\s*([0-9]+(?:[.,][0-9]+)?)");
    private static final Pattern CURR_RUB_SUFFIX = Pattern.compile("([0-9]+)[ \\u00A0]*(?:₽|руб\\.)(?![\\p{IsCyrillic}])", 66);
    private static final Pattern CURR_KOP_SUFFIX = Pattern.compile("([0-9]+)[ \\u00A0]*коп\\.(?![\\p{IsCyrillic}])", 66);
    private static final Pattern PERCENT_RE = Pattern.compile("([0-9]+(?:[.,][0-9]+)?)[ \\u00A0]*%");
    private static final Pattern TEMP_RE = Pattern.compile("([+\\-−])?([0-9]+)[ \\u00A0]*°\\s*([CFСФ])?(?![\\p{IsCyrillic}A-Za-z])");
    private static final Pattern ROMAN_CENTURY_RE = Pattern.compile("(?<![A-Za-z\\p{IsCyrillic}])(X{0,3}(?:IX|IV|V?I{0,3}))[ \\u00A0]+(век|века|веке|веку|веком|веков|векам|веках|в\\.|вв\\.)(?![\\p{IsCyrillic}])");
    private static final Pattern ROMAN_PART_RE = Pattern.compile("(?<![\\p{IsCyrillic}])(глава|главы|главе|главу|часть|части|том|тома|томе|книга|книги|книге|раздел|акт|действие)[ \\u00A0]+(X{0,3}(?:IX|IV|V?I{0,3}))(?![A-Za-z\\p{IsCyrillic}])", 66);
    private static final Pattern ROMAN_MONARCH_RE = Pattern.compile("(?<![\\p{IsCyrillic}])(П[ёе]тр|Петра|Петру|Петром|Петре|Александр|Александра|Александру|Николай|Николая|Николаю|Екатерина|Екатерины|Екатерине|Иван|Ивана|Иоанн|Павел|Павла|Елизавета|Елизаветы|Людовик|Людовика|Генрих|Генриха|Карл|Карла|Фридрих|Фридриха|Наполеон|Наполеона|Георг|Георга|Филипп|Филиппа|Вильгельм|Вильгельма|Ричард|Ричарда|Эдуард|Эдуарда)[ \\u00A0]+(X{0,3}(?:IX|IV|V?I{0,3}))(?![A-Za-z\\p{IsCyrillic}])");
    private static final Pattern ABBR_TE = Pattern.compile("(?<![\\p{IsCyrillic}])т\\.\\s*е\\.(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_TD = Pattern.compile("(?<![\\p{IsCyrillic}])т\\.\\s*д\\.(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_TP = Pattern.compile("(?<![\\p{IsCyrillic}])т\\.\\s*п\\.(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_TK = Pattern.compile("(?<![\\p{IsCyrillic}])т\\.\\s*к\\.(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_TN = Pattern.compile("(?<![\\p{IsCyrillic}])т\\.\\s*н\\.(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_DR = Pattern.compile("(?<![\\p{IsCyrillic}])и\\s+др\\.(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_PR = Pattern.compile("(?<![\\p{IsCyrillic}])и\\s+пр\\.(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_GOROD = Pattern.compile("(?<![\\p{IsCyrillic}])г\\.[ \\u00A0]+(?=[А-ЯЁ])");
    private static final Pattern ABBR_METRO = Pattern.compile("(?<![\\p{IsCyrillic}])м\\.[ \\u00A0]+(?=[А-ЯЁ])");
    private static final Pattern ABBR_STR_NUM = Pattern.compile("(?<![\\p{IsCyrillic}])стр\\.[ \\u00A0]*(?=[0-9])", 66);
    private static final Pattern ABBR_SM_UNIT = Pattern.compile("(?<=[0-9])[ \\u00A0]*см\\.?(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_SM_SEE = Pattern.compile("(?<![\\p{IsCyrillic}])см\\.[ \\u00A0]+", 66);
    private static final Pattern ABBR_UNIT_TYS = Pattern.compile("(?<=[0-9])[ \\u00A0]*тыс\\.(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_UNIT_MLN = Pattern.compile("(?<=[0-9])[ \\u00A0]*млн\\.?(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_UNIT_MLRD = Pattern.compile("(?<=[0-9])[ \\u00A0]*млрд\\.?(?![\\p{IsCyrillic}])", 66);
    private static final Pattern ABBR_COMMON = Pattern.compile("(?<![\\p{IsCyrillic}])(ул\\.|пр\\.|пер\\.|пл\\.|наб\\.|бул\\.|корп\\.|кв\\.|оф\\.|эт\\.|дер\\.|пос\\.|оз\\.|обл\\.|ст\\.|им\\.|рис\\.|табл\\.|шт\\.|кг\\.|гр\\.|мл\\.|км\\.|мм\\.|мин\\.|сек\\.|ч\\.)(?![\\p{IsCyrillic}])", 66);
    private static final Pattern NUM_RANGE_RE = Pattern.compile("([0-9]+)\\s*[\\-–—]\\s*([0-9]+)");
    private static final Pattern WORD_ENDASH_RE = Pattern.compile("([\\p{IsCyrillic}])–([\\p{IsCyrillic}])");
    private static final Pattern MATH_PLUS_RE = Pattern.compile("(?<=[0-9])\\s*\\+\\s*(?=[0-9])");
    private static final Pattern MATH_TIMES_RE = Pattern.compile("(?<=[0-9])\\s*[×xX]\\s*(?=[0-9])");
    private static final Pattern MINUS_NUM_RE = Pattern.compile("(?<![0-9.,\\p{IsCyrillic}A-Za-z])[\\-−](?=[0-9])");
    private static final Pattern DECIMAL_RE = Pattern.compile("([0-9]+)[.,]([0-9]+)");
    private static final Pattern INT_WITH_NEXT_RE = Pattern.compile("([0-9]+)(?:([ \\u00A0]+)([\\p{IsCyrillic}]+))?");
    private static final Pattern LATIN_WORD_RE = Pattern.compile("[A-Za-z]+(?:[-'][A-Za-z]+)*");
    private static final Pattern STRAY_PLUS_RE = Pattern.compile("\\+(?![АЕЁИОУЫЭЮЯаеёиоуыэюя])");
    private static final Pattern MULTI_SPACE_RE = Pattern.compile("\\s+");

    static {
        HashMap hashMap = new HashMap();
        ABBR_MAP = hashMap;
        hashMap.put("ул.", "улица");
        hashMap.put("пр.", "проспект");
        hashMap.put("пер.", "переулок");
        hashMap.put("пл.", "площадь");
        hashMap.put("наб.", "набережная");
        hashMap.put("бул.", "бульвар");
        hashMap.put("корп.", "корпус");
        hashMap.put("кв.", "квартира");
        hashMap.put("оф.", "офис");
        hashMap.put("эт.", "этаж");
        hashMap.put("дер.", "деревня");
        hashMap.put("пос.", "посёлок");
        hashMap.put("оз.", "озеро");
        hashMap.put("обл.", "область");
        hashMap.put("ст.", "станция");
        hashMap.put("им.", "имени");
        hashMap.put("рис.", "рисунок");
        hashMap.put("табл.", "таблица");
        hashMap.put("шт.", "штук");
        hashMap.put("кг.", "килограммов");
        hashMap.put("гр.", "граммов");
        hashMap.put("мл.", "миллилитров");
        hashMap.put("км.", "километров");
        hashMap.put("мм.", "миллиметров");
        hashMap.put("мин.", "минут");
        hashMap.put("сек.", "секунд");
        hashMap.put("ч.", "часов");
        FEM_NOUNS = setOf("тысяча", "тысячи", "тысяч", "копейка", "копейки", "копеек", "минута", "минуты", "минут", "секунда", "секунды", "секунд", "неделя", "недели", "недель", "ночь", "ночи", "ночей", "страница", "страницы", "страниц", "глава", "главы", "глав", "часть", "части", "частей", "книга", "книги", "книг", "строка", "строки", "штука", "штуки", "штук", "вещь", "вещи", "комната", "комнаты", "улица", "улицы", "квартира", "квартиры", "машина", "машины", "женщина", "женщины", "девушка", "девушки", "девочка", "девочки", "сестра", "сестры", "жена", "жены", "дочь", "дочери", "собака", "кошка", "рука", "руки", "нога", "ноги", "голова", "головы", "сторона", "стороны", "звезда", "звезды", "слеза", "слезы", "щека", "щеки", "гора", "горы", "стена", "стены", "дверь", "двери", "лампа", "чашка", "чашки", "ложка", "ложки", "бутылка", "бутылки", "кружка", "кружки", "точка", "точки", "дорога", "дороги", "рыба", "птица", "река", "реки", "страна", "страны", "тонна", "тонны", "верста", "версты", "миля", "мили", "пара", "пары", "семья", "семьи", "доля", "доли");
        NEUT_NOUNS = setOf("окно", "окна", "слово", "слова", "дело", "дела", "место", "места", "письмо", "письма", "лицо", "лица", "ведро", "ведра", "яблоко", "яблока", "яйцо", "яйца", "кольцо", "кольца", "дерево", "дерева", "зеркало", "зеркала", "облако", "облака", "море", "моря", "поле", "поля", "сердце", "сердца", "время", "имя", "число", "числа", "село", "села", "утро", "лето", "колесо", "колеса");
        MONTHS_GEN = new String[]{"", "января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября", "ноября", "декабря"};
        ONES_M = new String[]{"", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять"};
        ONES_F = new String[]{"", "одна", "две", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять"};
        ONES_N = new String[]{"", "одно", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять"};
        TEENS = new String[]{"десять", "одиннадцать", "двенадцать", "тринадцать", "четырнадцать", "пятнадцать", "шестнадцать", "семнадцать", "восемнадцать", "девятнадцать"};
        TENS = new String[]{"", "десять", "двадцать", "тридцать", "сорок", "пятьдесят", "шестьдесят", "семьдесят", "восемьдесят", "девяносто"};
        HUNDREDS = new String[]{"", "сто", "двести", "триста", "четыреста", "пятьсот", "шестьсот", "семьсот", "восемьсот", "девятьсот"};
        ORD_ONES_M_NOM = new String[]{"", "первый", "второй", "третий", "четвёртый", "пятый", "шестой", "седьмой", "восьмой", "девятый"};
        ORD_ONES_M_GEN = new String[]{"", "первого", "второго", "третьего", "четвёртого", "пятого", "шестого", "седьмого", "восьмого", "девятого"};
        ORD_ONES_M_PREP = new String[]{"", "первом", "втором", "третьем", "четвёртом", "пятом", "шестом", "седьмом", "восьмом", "девятом"};
        ORD_ONES_M_DAT = new String[]{"", "первому", "второму", "третьему", "четвёртому", "пятому", "шестому", "седьмому", "восьмому", "девятому"};
        ORD_ONES_N_NOM = new String[]{"", "первое", "второе", "третье", "четвёртое", "пятое", "шестое", "седьмое", "восьмое", "девятое"};
        ORD_ONES_F_NOM = new String[]{"", "первая", "вторая", "третья", "четвёртая", "пятая", "шестая", "седьмая", "восьмая", "девятая"};
        ORD_ONES_F_GEN = new String[]{"", "первой", "второй", "третьей", "четвёртой", "пятой", "шестой", "седьмой", "восьмой", "девятой"};
        ORD_ONES_F_ACC = new String[]{"", "первую", "вторую", "третью", "четвёртую", "пятую", "шестую", "седьмую", "восьмую", "девятую"};
        ORD_TEENS_STEM = new String[]{"десят", "одиннадцат", "двенадцат", "тринадцат", "четырнадцат", "пятнадцат", "шестнадцат", "семнадцат", "восемнадцат", "девятнадцат"};
        ORD_TENS_STEM = new String[]{"", "десят", "двадцат", "тридцат", "сороков", "пятидесят", "шестидесят", "семидесят", "восьмидесят", "девяност"};
        ORD_HUND_STEM = new String[]{"", "сот", "двухсот", "трёхсот", "четырёхсот", "пятисот", "шестисот", "семисот", "восьмисот", "девятисот"};
        MONARCH_FEM = setOf("Екатерина", "Екатерины", "Екатерине", "Елизавета", "Елизаветы");
        MONARCH_GEN = setOf("Петра", "Александра", "Николая", "Екатерины", "Ивана", "Павла", "Елизаветы", "Людовика", "Генриха", "Карла", "Фридриха", "Наполеона", "Георга", "Филиппа", "Вильгельма", "Ричарда", "Эдуарда");
        MONARCH_DAT = setOf("Петру", "Александру", "Николаю", "Екатерине");
        HashMap hashMap2 = new HashMap();
        LATIN_LEXICON = hashMap2;
        hashMap2.put("iphone", "айф+он");
        hashMap2.put("ipad", "айп+ад");
        hashMap2.put("macbook", "макб+ук");
        hashMap2.put("apple", "+эпл");
        hashMap2.put("android", "андр+оид");
        hashMap2.put("huawei", "хуав+эй");
        hashMap2.put("samsung", "самс+унг");
        hashMap2.put("xiaomi", "ся+оми");
        hashMap2.put("google", "г+угл");
        hashMap2.put("youtube", "ют+юб");
        hashMap2.put("telegram", "телегр+ам");
        hashMap2.put("whatsapp", "ватс+ап");
        hashMap2.put("wi-fi", "вайф+ай");
        hashMap2.put("wifi", "вайф+ай");
        hashMap2.put("bluetooth", "блют+ус");
        hashMap2.put("usb", "ю эс б+и");
        hashMap2.put("pdf", "пэ дэ +эф");
        hashMap2.put("epub", "еп+аб");
        hashMap2.put("djvu", "дежав+ю");
        hashMap2.put("txt", "тэ икс т+э");
        hashMap2.put("docx", "док +икс");
        hashMap2.put("html", "аш тэ эм +эль");
        hashMap2.put("http", "аш тэ тэ п+э");
        hashMap2.put("https", "аш тэ тэ пэ +эс");
        hashMap2.put("ok", "ок+ей");
        hashMap2.put("okay", "ок+ей");
        hashMap2.put("it", "айт+и");
        hashMap2.put("ai", "эй +ай");
        hashMap2.put("tts", "тэ тэ +эс");
        hashMap2.put("gps", "джи пи +эс");
        hashMap2.put("sms", "эс эм +эс");
        hashMap2.put("sim", "сим");
        hashMap2.put("vip", "вип");
        hashMap2.put("ceo", "си и +о");
        hashMap2.put("usa", "сэ шэ +а");
        hashMap2.put("new", "нью");
        hashMap2.put("york", "й+орк");
        hashMap2.put("london", "л+ондон");
        hashMap2.put("paris", "пар+иж");
        hashMap2.put("silero", "сил+еро");
        hashMap2.put("onnx", "+оникс");
        hashMap2.put("windows", "в+индоус");
        hashMap2.put("linux", "л+инукс");
        hashMap2.put("python", "п+айтон");
        hashMap2.put("java", "дж+ава");
        hashMap2.put("internet", "интерн+ет");
        hashMap2.put("online", "онл+айн");
        hashMap2.put("offline", "офл+айн");
        hashMap2.put("email", "им+ейл");
        hashMap2.put("facebook", "фейсб+ук");
        hashMap2.put("instagram", "инстагр+ам");
        hashMap2.put("microsoft", "майкрос+офт");
        hashMap2.put("hello", "хелл+оу");
        hashMap2.put("sorry", "с+ори");
        hashMap2.put("please", "плиз");
        hashMap2.put("yes", "йес");
        hashMap2.put("no", "ноу");
        hashMap2.put("the", "");
    }

    private RussianNumberNormalizer() {
    }

    public static String normalize(String str) {
        if (str == null || str.isEmpty()) {
            return "";
        }
        String replace = INVISIBLE_RE.matcher(str).replaceAll("").replace((char) 160, ' ').replace((char) 8201, ' ').replace((char) 8239, ' ');
        if (replace.indexOf(769) >= 0 || replace.indexOf(768) >= 0) {
            replace = COMBINING_STRESS_RE.matcher(replace).replaceAll("+$1");
        }
        String replaceAll = WORD_ENDASH_RE.matcher(replace.replace("№", " номер ").replace("§", " параграф ").replace("&", " и ").replace("...", "…").replace("..", "…").replace((char) 8212, (char) 8211).replace((char) 8213, (char) 8211).replace((char) 8722, '-').replace("«", " ").replace("»", " ").replace("“", " ").replace("”", " ").replace("„", " ").replace("\"", " ").replace("(", ", ").replace(")", ", ").replace("[", " ").replace("]", " ").replace("*", "")).replaceAll("$1 – $2");
        if (hasDigit(replaceAll)) {
            replaceAll = collapseGroupedNumbers(replaceAll);
        }
        if (hasRoman(replaceAll)) {
            replaceAll = expandRomanNumerals(replaceAll);
        }
        if (hasDigit(replaceAll)) {
            replaceAll = expandCurrenciesAndUnits(expandYears(expandTimes(expandDates(replaceAll))));
        }
        if (replaceAll.indexOf(46) >= 0 || replaceAll.contains("млн") || replaceAll.contains("млрд")) {
            replaceAll = expandAbbreviations(replaceAll);
        }
        if (hasDigit(replaceAll)) {
            replaceAll = expandIntegers(expandDecimals(MINUS_NUM_RE.matcher(NUM_RANGE_RE.matcher(MATH_TIMES_RE.matcher(MATH_PLUS_RE.matcher(replaceAll).replaceAll(" плюс ")).replaceAll(" на ")).replaceAll("$1 – $2")).replaceAll("минус ")));
        }
        if (hasLatin(replaceAll)) {
            replaceAll = transliterateLatinWords(replaceAll);
        }
        if (replaceAll.indexOf(43) >= 0) {
            replaceAll = STRAY_PLUS_RE.matcher(replaceAll).replaceAll(" ");
        }
        String trim = MULTI_SPACE_RE.matcher(replaceAll.replaceAll("\\s+([.,!?;:…])", "$1").replaceAll("[,;]+\\s*([.!?…])", "$1").replaceAll(",\\s*,+", ",")).replaceAll(" ").trim();
        while (!trim.isEmpty() && (trim.charAt(0) == ',' || trim.charAt(0) == ';' || trim.charAt(0) == ':')) {
            trim = trim.substring(1).trim();
        }
        return trim;
    }

    private static String collapseGroupedNumbers(String str) {
        Matcher matcher = GROUPED_NUM_RE.matcher(str);
        if (!matcher.find()) {
            return str;
        }
        StringBuffer stringBuffer = new StringBuffer(str.length());
        do {
            StringBuilder sb = new StringBuilder(matcher.group(1));
            String group = matcher.group(2);
            for (int i = 0; i < group.length(); i++) {
                char charAt = group.charAt(i);
                if (charAt >= '0' && charAt <= '9') {
                    sb.append(charAt);
                }
            }
            matcher.appendReplacement(stringBuffer, sb.toString());
        } while (matcher.find());
        matcher.appendTail(stringBuffer);
        return stringBuffer.toString();
    }

    private static String expandDates(String str) {
        Matcher matcher = DATE_RE.matcher(str);
        if (!matcher.find()) {
            return str;
        }
        StringBuffer stringBuffer = new StringBuffer(str.length() + 32);
        do {
            matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(ordinalNeutNom(Integer.parseInt(matcher.group(1))) + " " + MONTHS_GEN[Integer.parseInt(matcher.group(2))] + " " + ordinalMasc(Integer.parseInt(matcher.group(3)), "gen") + " г+ода"));
        } while (matcher.find());
        matcher.appendTail(stringBuffer);
        return stringBuffer.toString();
    }

    private static String expandTimes(String str) {
        String numberToWords;
        Matcher matcher = TIME_RE.matcher(str);
        if (!matcher.find()) {
            return str;
        }
        StringBuffer stringBuffer = new StringBuffer(str.length() + 16);
        do {
            int parseInt = Integer.parseInt(matcher.group(1));
            int parseInt2 = Integer.parseInt(matcher.group(2));
            long j = parseInt;
            String numberToWords2 = numberToWords(j, 0);
            if (parseInt2 == 0) {
                numberToWords = plural(j, "час", "час+а", "час+ов");
            } else if (parseInt2 < 10) {
                numberToWords = "ноль " + numberToWords(parseInt2, 1);
            } else {
                numberToWords = numberToWords(parseInt2, 1);
            }
            matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(numberToWords2 + " " + numberToWords));
        } while (matcher.find());
        matcher.appendTail(stringBuffer);
        return stringBuffer.toString();
    }

    private static String expandYears(String str) {
        Matcher matcher = YEAR_RANGE_RE.matcher(str);
        if (matcher.find()) {
            StringBuffer stringBuffer = new StringBuffer(str.length() + 32);
            do {
                matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(ordinalMasc(Integer.parseInt(matcher.group(1)), "gen") + " – " + ordinalMasc(Integer.parseInt(matcher.group(2)), "gen") + " год+ов"));
            } while (matcher.find());
            matcher.appendTail(stringBuffer);
            str = stringBuffer.toString();
        }
        Matcher matcher2 = YEAR_IN_RE.matcher(str);
        if (matcher2.find()) {
            StringBuffer stringBuffer2 = new StringBuffer(str.length() + 32);
            do {
                matcher2.appendReplacement(stringBuffer2, Matcher.quoteReplacement(matcher2.group(1) + " " + ordinalMasc(Integer.parseInt(matcher2.group(2)), "prep") + " год+у"));
            } while (matcher2.find());
            matcher2.appendTail(stringBuffer2);
            str = stringBuffer2.toString();
        }
        Matcher matcher3 = YEAR_GEN_RE.matcher(str);
        if (matcher3.find()) {
            StringBuffer stringBuffer3 = new StringBuffer(str.length() + 32);
            do {
                matcher3.appendReplacement(stringBuffer3, Matcher.quoteReplacement(ordinalMasc(Integer.parseInt(matcher3.group(1)), "gen") + " г+ода"));
            } while (matcher3.find());
            matcher3.appendTail(stringBuffer3);
            str = stringBuffer3.toString();
        }
        Matcher matcher4 = YEAR_NOM_RE.matcher(str);
        if (!matcher4.find()) {
            return str;
        }
        StringBuffer stringBuffer4 = new StringBuffer(str.length() + 32);
        do {
            matcher4.appendReplacement(stringBuffer4, Matcher.quoteReplacement(ordinalMasc(Integer.parseInt(matcher4.group(1)), "nom") + " год"));
        } while (matcher4.find());
        matcher4.appendTail(stringBuffer4);
        return stringBuffer4.toString();
    }

    private static String expandCurrenciesAndUnits(String str) {
        String str2;
        if (str.indexOf(176) >= 0) {
            Matcher matcher = TEMP_RE.matcher(str);
            if (matcher.find()) {
                StringBuffer stringBuffer = new StringBuffer(str.length() + 16);
                do {
                    String group = matcher.group(1);
                    long safeParseLong = safeParseLong(matcher.group(2));
                    String group2 = matcher.group(3);
                    StringBuilder sb = new StringBuilder();
                    if ("+".equals(group)) {
                        sb.append("плюс ");
                    } else if ("-".equals(group) || "−".equals(group)) {
                        sb.append("минус ");
                    }
                    sb.append(numberToWords(safeParseLong, 0));
                    sb.append(' ');
                    sb.append(plural(safeParseLong, "гр+адус", "гр+адуса", "гр+адусов"));
                    if (group2 != null) {
                        if ("C".equalsIgnoreCase(group2) || "С".equalsIgnoreCase(group2)) {
                            sb.append(" по Ц+ельсию");
                        } else {
                            sb.append(" по Фаренг+ейту");
                        }
                    }
                    matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(sb.toString()));
                } while (matcher.find());
                matcher.appendTail(stringBuffer);
                str = stringBuffer.toString();
            }
        }
        if (str.indexOf(37) >= 0) {
            Matcher matcher2 = PERCENT_RE.matcher(str);
            if (matcher2.find()) {
                StringBuffer stringBuffer2 = new StringBuffer(str.length() + 16);
                do {
                    String group3 = matcher2.group(1);
                    if (group3.indexOf(46) >= 0 || group3.indexOf(44) >= 0) {
                        str2 = decimalToWords(group3) + " проц+ента";
                    } else {
                        long safeParseLong2 = safeParseLong(group3);
                        str2 = numberToWords(safeParseLong2, 0) + " " + plural(safeParseLong2, "проц+ент", "проц+ента", "проц+ентов");
                    }
                    matcher2.appendReplacement(stringBuffer2, Matcher.quoteReplacement(str2));
                } while (matcher2.find());
                matcher2.appendTail(stringBuffer2);
                str = stringBuffer2.toString();
            }
        }
        if (str.indexOf(36) >= 0) {
            Matcher matcher3 = CURR_USD_PREFIX.matcher(str);
            if (matcher3.find()) {
                StringBuffer stringBuffer3 = new StringBuffer(str.length() + 16);
                do {
                    String group4 = matcher3.group(1);
                    long safeParseLong3 = safeParseLong(group4.split("[.,]")[0]);
                    StringBuilder sb2 = new StringBuilder();
                    sb2.append((group4.contains(".") || group4.contains(",")) ? decimalToWords(group4) : numberToWords(safeParseLong3, 0));
                    sb2.append(" ");
                    sb2.append(plural(safeParseLong3, "д+оллар", "д+оллара", "д+олларов"));
                    matcher3.appendReplacement(stringBuffer3, Matcher.quoteReplacement(sb2.toString()));
                } while (matcher3.find());
                matcher3.appendTail(stringBuffer3);
                str = stringBuffer3.toString();
            }
        }
        if (str.indexOf(8364) >= 0) {
            Matcher matcher4 = CURR_EUR_PREFIX.matcher(str);
            if (matcher4.find()) {
                StringBuffer stringBuffer4 = new StringBuffer(str.length() + 16);
                do {
                    String group5 = matcher4.group(1);
                    long safeParseLong4 = safeParseLong(group5.split("[.,]")[0]);
                    StringBuilder sb3 = new StringBuilder();
                    sb3.append((group5.contains(".") || group5.contains(",")) ? decimalToWords(group5) : numberToWords(safeParseLong4, 0));
                    sb3.append(" +евро");
                    matcher4.appendReplacement(stringBuffer4, Matcher.quoteReplacement(sb3.toString()));
                } while (matcher4.find());
                matcher4.appendTail(stringBuffer4);
                str = stringBuffer4.toString();
            }
        }
        if (str.indexOf(8381) >= 0 || str.toLowerCase(RU).contains("руб.")) {
            Matcher matcher5 = CURR_RUB_SUFFIX.matcher(str);
            if (matcher5.find()) {
                StringBuffer stringBuffer5 = new StringBuffer(str.length() + 16);
                do {
                    long safeParseLong5 = safeParseLong(matcher5.group(1));
                    matcher5.appendReplacement(stringBuffer5, Matcher.quoteReplacement(numberToWords(safeParseLong5, 0) + " " + plural(safeParseLong5, "рубль", "рубл+я", "рубл+ей")));
                } while (matcher5.find());
                matcher5.appendTail(stringBuffer5);
                str = stringBuffer5.toString();
            }
        }
        if (!str.toLowerCase(RU).contains("коп.")) {
            return str;
        }
        Matcher matcher6 = CURR_KOP_SUFFIX.matcher(str);
        if (!matcher6.find()) {
            return str;
        }
        StringBuffer stringBuffer6 = new StringBuffer(str.length() + 16);
        do {
            long safeParseLong6 = safeParseLong(matcher6.group(1));
            matcher6.appendReplacement(stringBuffer6, Matcher.quoteReplacement(numberToWords(safeParseLong6, 1) + " " + plural(safeParseLong6, "коп+ейка", "коп+ейки", "коп+еек")));
        } while (matcher6.find());
        matcher6.appendTail(stringBuffer6);
        return stringBuffer6.toString();
    }

    private static String expandAbbreviations(String str) {
        if (str.indexOf(46) >= 0) {
            str = ABBR_UNIT_TYS.matcher(ABBR_SM_SEE.matcher(ABBR_SM_UNIT.matcher(ABBR_STR_NUM.matcher(ABBR_METRO.matcher(ABBR_GOROD.matcher(ABBR_PR.matcher(ABBR_DR.matcher(ABBR_TN.matcher(ABBR_TK.matcher(ABBR_TP.matcher(ABBR_TD.matcher(ABBR_TE.matcher(str).replaceAll("то есть")).replaceAll("так д+алее")).replaceAll("том+у под+обное")).replaceAll("так как")).replaceAll("так назыв+аемый")).replaceAll("и друг+ие")).replaceAll("и пр+очее")).replaceAll("г+ород ")).replaceAll("метр+о ")).replaceAll("стран+ица ")).replaceAll(" сантим+етров")).replaceAll("смотр+и ")).replaceAll(" т+ысяч");
            Matcher matcher = ABBR_COMMON.matcher(str);
            if (matcher.find()) {
                StringBuffer stringBuffer = new StringBuffer(str.length() + 16);
                do {
                    String str2 = ABBR_MAP.get(matcher.group(1).toLowerCase(RU));
                    if (str2 == null) {
                        str2 = matcher.group(0);
                    }
                    matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(str2));
                } while (matcher.find());
                matcher.appendTail(stringBuffer);
                str = stringBuffer.toString();
            }
        }
        if (str.contains("млрд") || str.contains("МЛРД")) {
            str = ABBR_UNIT_MLRD.matcher(str).replaceAll(" милли+ардов");
        }
        return (str.contains("млн") || str.contains("МЛН")) ? ABBR_UNIT_MLN.matcher(str).replaceAll(" милли+онов") : str;
    }

    private static String expandRomanNumerals(String str) {
        String ordinalMasc;
        String ordinalFem;
        String ordinalMasc2;
        Matcher matcher = ROMAN_CENTURY_RE.matcher(str);
        if (matcher.find()) {
            StringBuffer stringBuffer = new StringBuffer(str.length() + 16);
            do {
                int parseRoman = parseRoman(matcher.group(1));
                String group = matcher.group(2);
                if (parseRoman >= 1 && parseRoman <= 30) {
                    if ("век".equals(group)) {
                        ordinalMasc2 = ordinalMasc(parseRoman, "nom");
                    } else if ("века".equals(group) || "в.".equals(group)) {
                        ordinalMasc2 = ordinalMasc(parseRoman, "gen");
                        group = "в+ека";
                    } else if ("веке".equals(group)) {
                        ordinalMasc2 = ordinalMasc(parseRoman, "prep");
                    } else if ("веку".equals(group)) {
                        ordinalMasc2 = ordinalMasc(parseRoman, "dat");
                    } else if ("вв.".equals(group)) {
                        ordinalMasc2 = ordinalMasc(parseRoman, "gen");
                        group = "век+ов";
                    } else {
                        ordinalMasc2 = ordinalMasc(parseRoman, "nom");
                    }
                    matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(ordinalMasc2 + " " + group));
                } else {
                    matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(matcher.group(0)));
                }
            } while (matcher.find());
            matcher.appendTail(stringBuffer);
            str = stringBuffer.toString();
        }
        Matcher matcher2 = ROMAN_PART_RE.matcher(str);
        if (matcher2.find()) {
            StringBuffer stringBuffer2 = new StringBuffer(str.length() + 16);
            do {
                String group2 = matcher2.group(1);
                String lowerCase = group2.toLowerCase(RU);
                int parseRoman2 = parseRoman(matcher2.group(2));
                if (parseRoman2 >= 1 && parseRoman2 <= 30) {
                    if ("глава".equals(lowerCase) || "часть".equals(lowerCase) || "книга".equals(lowerCase)) {
                        ordinalFem = ordinalFem(parseRoman2, "nom");
                    } else if ("главы".equals(lowerCase) || "главе".equals(lowerCase) || "части".equals(lowerCase) || "книги".equals(lowerCase) || "книге".equals(lowerCase)) {
                        ordinalFem = ordinalFem(parseRoman2, "gen");
                    } else if ("главу".equals(lowerCase)) {
                        ordinalFem = ordinalFem(parseRoman2, "acc");
                    } else if ("тома".equals(lowerCase)) {
                        ordinalFem = ordinalMasc(parseRoman2, "gen");
                    } else {
                        ordinalFem = "томе".equals(lowerCase) ? ordinalMasc(parseRoman2, "prep") : ordinalMasc(parseRoman2, "nom");
                    }
                    matcher2.appendReplacement(stringBuffer2, Matcher.quoteReplacement(group2 + " " + ordinalFem));
                } else {
                    matcher2.appendReplacement(stringBuffer2, Matcher.quoteReplacement(matcher2.group(0)));
                }
            } while (matcher2.find());
            matcher2.appendTail(stringBuffer2);
            str = stringBuffer2.toString();
        }
        Matcher matcher3 = ROMAN_MONARCH_RE.matcher(str);
        if (!matcher3.find()) {
            return str;
        }
        StringBuffer stringBuffer3 = new StringBuffer(str.length() + 16);
        do {
            String group3 = matcher3.group(1);
            int parseRoman3 = parseRoman(matcher3.group(2));
            if (parseRoman3 >= 1 && parseRoman3 <= 30) {
                if (MONARCH_FEM.contains(group3)) {
                    ordinalMasc = group3.endsWith("а") ? ordinalFem(parseRoman3, "nom") : ordinalFem(parseRoman3, "gen");
                } else if (MONARCH_GEN.contains(group3)) {
                    ordinalMasc = ordinalMasc(parseRoman3, "gen");
                } else {
                    ordinalMasc = MONARCH_DAT.contains(group3) ? ordinalMasc(parseRoman3, "dat") : ordinalMasc(parseRoman3, "nom");
                }
                matcher3.appendReplacement(stringBuffer3, Matcher.quoteReplacement(group3 + " " + ordinalMasc));
            } else {
                matcher3.appendReplacement(stringBuffer3, Matcher.quoteReplacement(matcher3.group(0)));
            }
        } while (matcher3.find());
        matcher3.appendTail(stringBuffer3);
        return stringBuffer3.toString();
    }

    private static String expandDecimals(String str) {
        Matcher matcher = DECIMAL_RE.matcher(str);
        if (!matcher.find()) {
            return str;
        }
        StringBuffer stringBuffer = new StringBuffer(str.length() + 24);
        do {
            matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(decimalToWords(matcher.group(0))));
        } while (matcher.find());
        matcher.appendTail(stringBuffer);
        return stringBuffer.toString();
    }

    private static String decimalToWords(String str) {
        String plural;
        String[] split = str.split("[.,]");
        if (split.length != 2) {
            return str;
        }
        long safeParseLong = safeParseLong(split[0]);
        String str2 = split[1];
        String str3 = numberToWords(safeParseLong, 1) + " " + plural(safeParseLong, "ц+елая", "ц+елых", "ц+елых");
        if (str2.length() <= 3) {
            long safeParseLong2 = safeParseLong(str2);
            if (str2.length() == 1) {
                plural = plural(safeParseLong2, "дес+ятая", "дес+ятых", "дес+ятых");
            } else {
                plural = str2.length() == 2 ? plural(safeParseLong2, "с+отая", "с+отых", "с+отых") : plural(safeParseLong2, "т+ысячная", "т+ысячных", "т+ысячных");
            }
            return str3 + " " + numberToWords(safeParseLong2, 1) + " " + plural;
        }
        StringBuilder sb = new StringBuilder(str3);
        for (int i = 0; i < str2.length(); i++) {
            sb.append(' ');
            sb.append(numberToWords(str2.charAt(i) - '0', 0));
        }
        return sb.toString();
    }

    /* JADX WARN: Removed duplicated region for block: B:15:0x004c  */
    /* JADX WARN: Removed duplicated region for block: B:34:0x0075  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private static String expandIntegers(String str) {
        String numberToWords;
        Matcher matcher = INT_WITH_NEXT_RE.matcher(str);
        if (!matcher.find()) {
            return str;
        }
        StringBuffer stringBuffer = new StringBuffer(str.length() + 24);
        do {
            int i = 1;
            String group = matcher.group(1);
            String group2 = matcher.group(2);
            String group3 = matcher.group(3);
            if (group3 != null) {
                String lowerCase = group3.toLowerCase(RU);
                if (!FEM_NOUNS.contains(lowerCase)) {
                    if (NEUT_NOUNS.contains(lowerCase)) {
                        i = 2;
                    }
                }
                if (group.length() <= 12) {
                    StringBuilder sb = new StringBuilder();
                    for (int i2 = 0; i2 < group.length(); i2++) {
                        if (i2 > 0) {
                            sb.append(' ');
                        }
                        sb.append(numberToWords(group.charAt(i2) - '0', 0));
                    }
                    numberToWords = sb.toString();
                } else {
                    numberToWords = numberToWords(safeParseLong(group), i);
                }
                if (group2 != null && group3 != null) {
                    numberToWords = numberToWords + group2 + group3;
                }
                matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(numberToWords));
            }
            i = 0;
            if (group.length() <= 12) {
            }
            if (group2 != null) {
                numberToWords = numberToWords + group2 + group3;
            }
            matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(numberToWords));
        } while (matcher.find());
        matcher.appendTail(stringBuffer);
        return stringBuffer.toString();
    }

    public static String numberToWords(long j, int i) {
        if (j < 0) {
            return "минус " + numberToWords(-j, i);
        }
        if (j == 0) {
            return "ноль";
        }
        StringBuilder sb = new StringBuilder();
        long j2 = j / 1000000000;
        long j3 = j % 1000000000;
        long j4 = j3 / 1000000;
        long j5 = j3 % 1000000;
        long j6 = j5 / 1000;
        long j7 = j5 % 1000;
        if (j2 > 0) {
            appendTriad(sb, (int) j2, 0);
            sb.append(' ');
            sb.append(plural(j2, "милли+ард", "милли+арда", "милли+ардов"));
        }
        if (j4 > 0) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            appendTriad(sb, (int) j4, 0);
            sb.append(' ');
            sb.append(plural(j4, "милли+он", "милли+она", "милли+онов"));
        }
        if (j6 > 0) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            appendTriad(sb, (int) j6, 1);
            sb.append(' ');
            sb.append(plural(j6, "т+ысяча", "т+ысячи", "т+ысяч"));
        }
        if (j7 > 0) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            appendTriad(sb, (int) j7, i);
        }
        return sb.toString();
    }

    private static void appendTriad(StringBuilder sb, int i, int i2) {
        boolean z;
        String[] strArr;
        int i3 = i / 100;
        int i4 = (i / 10) % 10;
        int i5 = i % 10;
        boolean z2 = false;
        if (i3 > 0) {
            sb.append(HUNDREDS[i3]);
            z = false;
        } else {
            z = true;
        }
        if (i4 == 1) {
            if (!z) {
                sb.append(' ');
            }
            sb.append(TEENS[i5]);
            return;
        }
        if (i4 > 1) {
            if (!z) {
                sb.append(' ');
            }
            sb.append(TENS[i4]);
        } else {
            z2 = z;
        }
        if (i5 > 0) {
            if (!z2) {
                sb.append(' ');
            }
            if (i2 == 1) {
                strArr = ONES_F;
            } else {
                strArr = i2 == 2 ? ONES_N : ONES_M;
            }
            sb.append(strArr[i5]);
        }
    }

    private static String ordinalMasc(int i, String str) {
        if (i <= 0 || i >= 3000) {
            return numberToWords(i, 0);
        }
        int i2 = i / 1000;
        int i3 = i % 1000;
        if (i3 == 0) {
            return (i2 == 1 ? "т+ысячн" : "двухт+ысячн") + ordMascEnd(str, false);
        }
        StringBuilder sb = new StringBuilder();
        if (i2 == 1) {
            sb.append("т+ысяча ");
        } else if (i2 == 2) {
            sb.append("две т+ысячи ");
        }
        int i4 = i3 / 100;
        int i5 = i3 % 100;
        if (i5 == 0) {
            sb.append(ORD_HUND_STEM[i4]);
            sb.append(ordMascEnd(str, false));
            return sb.toString().trim();
        }
        if (i4 > 0) {
            sb.append(HUNDREDS[i4]);
            sb.append(' ');
        }
        if (i5 >= 10 && i5 <= 19) {
            sb.append(ORD_TEENS_STEM[i5 - 10]);
            sb.append(ordMascEnd(str, false));
        } else {
            int i6 = i5 / 10;
            int i7 = i5 % 10;
            if (i7 == 0) {
                sb.append(ORD_TENS_STEM[i6]);
                sb.append(ordMascEnd(str, i6 == 4));
            } else {
                if (i6 > 0) {
                    sb.append(TENS[i6]);
                    sb.append(' ');
                }
                if ("gen".equals(str)) {
                    sb.append(ORD_ONES_M_GEN[i7]);
                } else if ("prep".equals(str)) {
                    sb.append(ORD_ONES_M_PREP[i7]);
                } else if ("dat".equals(str)) {
                    sb.append(ORD_ONES_M_DAT[i7]);
                } else {
                    sb.append(ORD_ONES_M_NOM[i7]);
                }
            }
        }
        return sb.toString().trim();
    }

    private static String ordMascEnd(String str, boolean z) {
        return "gen".equals(str) ? "ого" : "prep".equals(str) ? "ом" : "dat".equals(str) ? "ому" : z ? "ой" : "ый";
    }

    private static String ordinalFem(int i, String str) {
        String str2;
        if (i < 1 || i > 99) {
            return numberToWords(i, 1);
        }
        String str3 = "ую";
        if (i >= 10 && i <= 19) {
            if ("gen".equals(str)) {
                str3 = "ой";
            } else if (!"acc".equals(str)) {
                str3 = "ая";
            }
            return ORD_TEENS_STEM[i - 10] + str3;
        }
        int i2 = i / 10;
        int i3 = i % 10;
        if (i3 == 0) {
            if ("gen".equals(str)) {
                str3 = "ой";
            } else if (!"acc".equals(str)) {
                str3 = "ая";
            }
            return ORD_TENS_STEM[i2] + str3;
        }
        if (i2 > 0) {
            str2 = TENS[i2] + " ";
        } else {
            str2 = "";
        }
        if ("gen".equals(str)) {
            return str2 + ORD_ONES_F_GEN[i3];
        }
        if ("acc".equals(str)) {
            return str2 + ORD_ONES_F_ACC[i3];
        }
        return str2 + ORD_ONES_F_NOM[i3];
    }

    private static String ordinalNeutNom(int i) {
        String str;
        if (i < 1 || i > 31) {
            return numberToWords(i, 2);
        }
        if (i >= 10 && i <= 19) {
            return ORD_TEENS_STEM[i - 10] + "ое";
        }
        int i2 = i / 10;
        int i3 = i % 10;
        if (i3 == 0) {
            return ORD_TENS_STEM[i2] + "ое";
        }
        StringBuilder sb = new StringBuilder();
        if (i2 > 0) {
            str = TENS[i2] + " ";
        } else {
            str = "";
        }
        sb.append(str);
        sb.append(ORD_ONES_N_NOM[i3]);
        return sb.toString();
    }

    private static String plural(long j, String str, String str2, String str3) {
        long abs = Math.abs(j) % 100;
        long abs2 = Math.abs(j) % 10;
        return (abs < 11 || abs > 19) ? abs2 == 1 ? str : (abs2 < 2 || abs2 > 4) ? str3 : str2 : str3;
    }

    private static int parseRoman(String str) {
        int i;
        if (str == null || str.isEmpty()) {
            return 0;
        }
        int length = str.length() - 1;
        int i2 = 0;
        int i3 = 0;
        while (length >= 0) {
            char charAt = str.charAt(length);
            if (charAt == 'I') {
                i = 1;
            } else if (charAt == 'V') {
                i = 5;
            } else {
                if (charAt != 'X') {
                    return 0;
                }
                i = 10;
            }
            i2 = i < i3 ? i2 - i : i2 + i;
            length--;
            i3 = i;
        }
        return i2;
    }

    private static String transliterateLatinWords(String str) {
        Matcher matcher = LATIN_WORD_RE.matcher(str);
        if (!matcher.find()) {
            return str;
        }
        StringBuffer stringBuffer = new StringBuffer(str.length() + 16);
        do {
            String lowerCase = matcher.group(0).toLowerCase(Locale.ROOT);
            String str2 = LATIN_LEXICON.get(lowerCase);
            if (str2 == null) {
                if (lowerCase.indexOf(45) >= 0) {
                    String[] split = lowerCase.split("-");
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < split.length; i++) {
                        if (i > 0) {
                            sb.append(' ');
                        }
                        String str3 = LATIN_LEXICON.get(split[i]);
                        if (str3 == null) {
                            str3 = transliteratePhonetic(split[i]);
                        }
                        sb.append(str3);
                    }
                    str2 = sb.toString();
                } else {
                    str2 = transliteratePhonetic(lowerCase);
                }
            }
            matcher.appendReplacement(stringBuffer, Matcher.quoteReplacement(str2));
        } while (matcher.find());
        matcher.appendTail(stringBuffer);
        return stringBuffer.toString();
    }

    private static String transliteratePhonetic(String str) {
        StringBuilder sb = new StringBuilder(str.length() * 2);
        int length = str.length();
        int i = 0;
        while (i < length) {
            int i2 = i + 3;
            if (i2 <= length) {
                String substring = str.substring(i, i2);
                if ("sch".equals(substring)) {
                    sb.append("ш");
                } else if ("tch".equals(substring)) {
                    sb.append("ч");
                } else if ("ion".equals(substring) && i2 == length) {
                    sb.append("он");
                }
                i = i2;
            }
            i2 = i + 2;
            if (i2 <= length) {
                String substring2 = str.substring(i, i2);
                if ("sh".equals(substring2)) {
                    sb.append("ш");
                } else if ("ch".equals(substring2)) {
                    sb.append("ч");
                } else if ("zh".equals(substring2)) {
                    sb.append("ж");
                } else if ("kh".equals(substring2)) {
                    sb.append("х");
                } else if ("th".equals(substring2)) {
                    sb.append("т");
                } else if ("ph".equals(substring2)) {
                    sb.append("ф");
                } else if ("ck".equals(substring2)) {
                    sb.append("к");
                } else if ("qu".equals(substring2)) {
                    sb.append("кв");
                } else if ("oo".equals(substring2)) {
                    sb.append("у");
                } else if ("ee".equals(substring2) || "ea".equals(substring2)) {
                    sb.append("и");
                } else if ("ou".equals(substring2) || "ow".equals(substring2)) {
                    sb.append("ау");
                } else if ("ai".equals(substring2) || "ay".equals(substring2) || "ei".equals(substring2) || "ey".equals(substring2)) {
                    sb.append("ей");
                } else if ("oi".equals(substring2) || "oy".equals(substring2)) {
                    sb.append("ой");
                } else if ("ya".equals(substring2)) {
                    sb.append("я");
                } else if ("yu".equals(substring2)) {
                    sb.append("ю");
                } else if ("yo".equals(substring2)) {
                    sb.append("ё");
                } else if ("ts".equals(substring2)) {
                    sb.append("ц");
                } else if ("ng".equals(substring2)) {
                    sb.append("нг");
                }
                i = i2;
            }
            char charAt = str.charAt(i);
            int i3 = i + 1;
            char charAt2 = i3 < length ? str.charAt(i3) : (char) 0;
            char c = 1089;
            String str2 = "дж";
            switch (charAt) {
                case 'a':
                    sb.append((char) 1072);
                    break;
                case 'b':
                    sb.append((char) 1073);
                    break;
                case 'c':
                    if (charAt2 != 'e' && charAt2 != 'i' && charAt2 != 'y') {
                        c = 1082;
                    }
                    sb.append(c);
                    break;
                case 'd':
                    sb.append((char) 1076);
                    break;
                case 'e':
                    if (i != length - 1 || length <= 3) {
                        sb.append(i == 0 ? (char) 1101 : (char) 1077);
                        break;
                    }
                    break;
                case 'f':
                    sb.append((char) 1092);
                    break;
                case 'g':
                    if (charAt2 != 'e' && charAt2 != 'i' && charAt2 != 'y') {
                        str2 = "г";
                    }
                    sb.append(str2);
                    break;
                case 'h':
                    sb.append((char) 1093);
                    break;
                case 'i':
                    sb.append((char) 1080);
                    break;
                case 'j':
                    sb.append("дж");
                    break;
                case 'k':
                    sb.append((char) 1082);
                    break;
                case 'l':
                    sb.append((char) 1083);
                    break;
                case 'm':
                    sb.append((char) 1084);
                    break;
                case 'n':
                    sb.append((char) 1085);
                    break;
                case 'o':
                    sb.append((char) 1086);
                    break;
                case 'p':
                    sb.append((char) 1087);
                    break;
                case 'q':
                    sb.append((char) 1082);
                    break;
                case 'r':
                    sb.append((char) 1088);
                    break;
                case 's':
                    sb.append((char) 1089);
                    break;
                case 't':
                    sb.append((char) 1090);
                    break;
                case 'u':
                    sb.append((char) 1091);
                    break;
                case 'v':
                    sb.append((char) 1074);
                    break;
                case 'w':
                    sb.append((char) 1074);
                    break;
                case 'x':
                    sb.append("кс");
                    break;
                case 'y':
                    sb.append(i == 0 ? (char) 1081 : (char) 1080);
                    break;
                case 'z':
                    sb.append((char) 1079);
                    break;
            }
            i = i3;
        }
        return sb.toString();
    }

    private static long safeParseLong(String str) {
        try {
            return Long.parseLong(str);
        } catch (NumberFormatException unused) {
            return 0L;
        }
    }

    private static boolean hasDigit(String str) {
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt >= '0' && charAt <= '9') {
                return true;
            }
        }
        return false;
    }

    private static boolean hasLatin(String str) {
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt >= 'A' && charAt <= 'Z') {
                return true;
            }
            if (charAt >= 'a' && charAt <= 'z') {
                return true;
            }
        }
        return false;
    }

    private static boolean hasRoman(String str) {
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt == 'I' || charAt == 'V' || charAt == 'X') {
                return true;
            }
        }
        return false;
    }

    private static Set<String> setOf(String... strArr) {
        HashSet hashSet = new HashSet(strArr.length * 2);
        Collections.addAll(hashSet, strArr);
        return Collections.unmodifiableSet(hashSet);
    }
}
