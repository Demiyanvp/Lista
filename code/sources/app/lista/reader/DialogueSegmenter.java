package app.lista.reader;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
public final class DialogueSegmenter {
    public static final String ROLE_FEMALE = "female";
    public static final String ROLE_MALE = "male";
    public static final String ROLE_NARRATOR = "narrator";
    private static final Locale RU = new Locale("ru", "RU");
    private static final Pattern FOOTNOTE_RE = Pattern.compile("\\[\\d+\\]");
    private static final Pattern INVISIBLE_RE = Pattern.compile("[\u00ad\u200b\u200c\u200d\ufeff]");
    private static final Pattern MULTI_DASH_RE = Pattern.compile("[\\-\\u2013\\u2014]{3,}");
    private static final Pattern WHITESPACE_RE = Pattern.compile("\\s+");
    private static final Pattern CYRILLIC_RE = Pattern.compile("[\\u0400-\\u04FF]");
    private static final Pattern HAS_SPEAKABLE_RE = Pattern.compile("[\\p{L}\\p{N}]");
    private static final Pattern INLINE_DASH_SPLIT = Pattern.compile("\\s+[\\u2014\\u2013\\-]\\s+");
    private static final Pattern LEADING_DASH = Pattern.compile("^[\\u2014\\u2013\\u2012\\-]\\s*");
    private static final Pattern QUOTE_SPAN = Pattern.compile("(\\u00AB[^\\u00BB]{2,}\\u00BB|\\u201E[^\\u201C]{2,}\\u201C|\"[^\"]{2,}\")");
    private static final Pattern WORD_TOKEN = Pattern.compile("[\\u0400-\\u04FFa-zA-Z]+(?:-[\\u0400-\\u04FFa-zA-Z]+)*");
    private static final Pattern SENTENCE_SPLIT_RE = Pattern.compile("(?<=[.!?])\\s+");
    private static final Pattern SILENCE_PHRASE_RE = Pattern.compile("(?:\\bни\\s+слова\\b|\\bни\\s+звука\\b|\\bни\\s+единого\\s+слова\\b|\\bне\\s+(?:ответил|ответила|отвечал|отвечала|отвечает|сказал|сказала|говорил|говорила|возразил|возразила|вымолвил|вымолвила|произнёс|произнес|произнесла|проронил|проронила|издал|издала|нашёлся|нашелся|нашлась)\\b|\\b(?:промолчал|промолчала|молчал|молчала|молчит|отмолчался|отмолчалась|умолк|умолкла|замолк|замолкла|замолчал|замолчала|прикусил|прикусила)\\b|\\bмолча\\s+(?:кивнул|кивнула|пожал|пожала|смотрел|смотрела|глядел|глядела|отвернулся|отвернулась|опустил|опустила|улыбнулся|улыбнулась|вздохнул|вздохнула|потупился|потупилась|слушал|слушала|сидел|сидела|стоял|стояла)\\b)", 66);
    private static final Set<String> PREPOSITIONS = new HashSet(Arrays.asList("в", "во", "на", "к", "ко", "у", "от", "ото", "о", "об", "обо", "про", "с", "со", "за", "из", "изо", "для", "без", "безо", "при", "по", "под", "подо", "над", "надо", "перед", "передо", "пред", "через", "между", "мимо", "возле", "около", "против", "среди", "вокруг", "вдоль", "вместо", "ради"));
    private static final Set<String> INTERVENING_WORDS = new HashSet(Arrays.asList("не", "ни", "бы", "б", "же", "ж", "ведь", "уже", "уж", "ещё", "еще", "только", "лишь", "даже", "всегда", "никогда", "давно", "долго", "раз", "однажды", "дважды", "вчера", "сегодня", "тоже", "также", "всё", "все", "так", "очень", "совсем", "почти", "едва", "чуть", "просто", "прямо", "точно", "действительно", "наверно", "наверное", "кажется", "конечно", "снова", "опять", "сразу", "вдруг", "тут", "там", "здесь", "теперь", "потом", "раньше", "сначала", "ли", "и", "вам", "вас", "тебе", "тебя", "ему", "его", "ей", "её", "ее", "им", "их", "нам", "нас", "себе", "себя", "мне", "меня"));
    private static final Set<String> CLAUSE_BREAK_WORDS = new HashSet(Arrays.asList("и", "а", "но", "да", "однако", "когда", "пока", "чтобы", "чтоб", "хотя", "потому", "поскольку", "если", "словно", "будто", "точно", "затем", "потом", "где", "куда"));
    private static final Set<String> FEMALE_PRONOUNS_NOUNS = new HashSet(Arrays.asList("она", "сама", "та", "эта", "девочка", "девушка", "девчонка", "девица", "дева", "женщина", "дама", "дамочка", "барышня", "барыня", "сударыня", "гувернантка", "воспитательница", "красавица", "мама", "мамочка", "мамуля", "мать", "матушка", "мамаша", "мачеха", "бабушка", "бабка", "бабуля", "старуха", "старушка", "старушонка", "сестра", "сестрёнка", "сестренка", "сестрица", "сестричка", "жена", "жёнушка", "женушка", "супруга", "невеста", "вдова", "дочь", "дочка", "доченька", "дочурка", "падчерица", "внучка", "внученька", "подруга", "подружка", "хозяйка", "гостья", "соседка", "незнакомка", "спутница", "тётя", "тетя", "тётушка", "тетушка", "тётка", "тетка", "племянница", "тёща", "теща", "свекровь", "невестка", "сноха", "золовка", "кума", "сваха", "госпожа", "княжна", "княгиня", "графиня", "баронесса", "герцогиня", "маркиза", "принцесса", "королева", "царица", "царевна", "императрица", "мадам", "мадемуазель", "миссис", "мисс", "леди", "фрау", "сеньора", "сеньорита", "пани", "учительница", "врачиха", "медсестра", "секретарша", "официантка", "продавщица", "студентка", "школьница", "гимназистка", "курсистка", "актриса", "певица", "писательница", "художница", "журналистка", "директриса", "начальница", "императрица", "помощница", "няня", "нянька", "нянюшка", "служанка", "горничная", "прислуга", "кухарка", "экономка", "монахиня", "жрица", "ведьма", "колдунья", "чародейка", "фея", "волшебница", "воительница", "лучница", "охотница", "героиня", "брюнетка", "блондинка", "рыжая", "шатенка", "милейшая", "дорогая", "милая", "родная", "любимая", "голубушка", "душечка", "красотка", "деточка", "умница"));
    private static final Set<String> MALE_PRONOUNS_NOUNS = new HashSet(Arrays.asList("он", "сам", "тот", "этот", "мальчик", "мальчишка", "мальчуган", "малыш", "парень", "паренёк", "паренек", "парнишка", "юноша", "юнец", "мужчина", "человек", "мужик", "мужичок", "детина", "здоровяк", "бородач", "усач", "отец", "папа", "папочка", "папуля", "батюшка", "батя", "папаша", "отчим", "дед", "дедушка", "дедуля", "старик", "старичок", "старец", "мудрец", "брат", "братишка", "братец", "браток", "муж", "муженёк", "муженек", "супруг", "жених", "вдовец", "сын", "сынок", "сыночек", "сынишка", "пасынок", "внук", "внучок", "друг", "дружище", "приятель", "товарищ", "хозяин", "барин", "помещик", "гость", "сосед", "незнакомец", "спутник", "дядя", "дядюшка", "дядька", "племянник", "тесть", "свёкор", "свекор", "зять", "шурин", "кум", "сват", "господин", "сударь", "князь", "граф", "барон", "герцог", "маркиз", "виконт", "принц", "король", "царь", "царевич", "император", "лорд", "сэр", "мистер", "месье", "мсье", "герр", "сеньор", "дон", "пан", "учитель", "доктор", "врач", "профессор", "доцент", "учёный", "ученый", "директор", "начальник", "шеф", "босс", "офицер", "генерал", "адмирал", "маршал", "капитан", "майор", "полковник", "подполковник", "солдат", "сержант", "лейтенант", "прапорщик", "ефрейтор", "командир", "инспектор", "детектив", "полицейский", "следователь", "судья", "адвокат", "нотариус", "секретарь", "прокурор", "купец", "чиновник", "приказчик", "слуга", "лакей", "дворецкий", "швейцар", "сторож", "охранник", "извозчик", "ямщик", "дворник", "шофёр", "шофер", "водитель", "бармен", "официант", "продавец", "священник", "поп", "монах", "жрец", "пастор", "епископ", "кардинал", "рыцарь", "воин", "охотник", "кузнец", "мельник", "пастух", "рыбак", "моряк", "пират", "разбойник", "вор", "убийца", "маг", "чародей", "колдун", "ведьмак", "волшебник", "великан", "карлик", "герой", "толстый", "тонкий", "гимназист", "студент", "школьник", "мастер", "автор", "актёр", "актер", "певец", "милейший", "дорогой", "милый", "родной", "любимый", "голубчик", "старина", "приятель", "братан", "дружище"));
    private static final Set<String> FEMALE_NAMES = new HashSet(Arrays.asList("анна", "аня", "аннушка", "анюта", "елена", "лена", "леночка", "алёна", "алена", "ирина", "ира", "ирочка", "мария", "марья", "маша", "машенька", "маруся", "марина", "мари", "наталья", "наталия", "наташа", "наташенька", "натали", "ольга", "оля", "оленька", "татьяна", "таня", "танечка", "екатерина", "катя", "катенька", "катюша", "софья", "софия", "соня", "сонечка", "софи", "дарья", "даша", "дашенька", "вера", "верочка", "надежда", "надя", "наденька", "надюша", "любовь", "люба", "любочка", "светлана", "света", "юлия", "юля", "юленька", "алиса", "алина", "полина", "поля", "лиза", "лизочка", "елизавета", "луиза", "варвара", "варя", "варенька", "александра", "анастасия", "настя", "настенька", "настасья", "ксения", "ксюша", "виктория", "вика", "галина", "галя", "лара", "лариса", "нина", "зина", "зинаида", "клара", "эмма", "марфа", "агафья", "дуня", "дуняша", "грушенька", "авдотья", "пелагея", "прасковья", "аксинья", "акулина", "глафира", "федосья", "кристина", "валерия", "лера", "диана", "карина", "милана", "ева", "яна", "кира", "майя", "таисия", "тася", "ульяна", "вероника", "ника", "лидия", "лида", "людмила", "люда", "тамара", "алла", "инна", "жанна", "оксана", "олеся", "снежана", "антонина", "тоня", "валентина", "евгения", "арина", "агата", "аглая", "стефания", "элина", "регина", "эльза", "маргарита", "рита", "марго", "зоя", "раиса", "рая", "римма", "нонна", "белла", "элла", "элизабет", "бетти", "джейн", "мэри", "сара", "хелен", "хелена", "кейт", "кэтрин", "кэти", "люси", "хлоя", "шарлотта", "эмили", "оливия", "амелия", "джессика", "дженнифер", "рэйчел", "анжелика", "роза", "лилия", "виолетта", "грета", "марта", "ингрид", "астрид", "кармен", "гермиона", "джинни", "лира", "йеннифэр", "йеннифер", "цири", "трисс", "ария", "санса", "дейенерис", "микаса", "сакура", "хината", "асуна", "юки", "рей"));
    private static final Set<String> MALE_NAMES = new HashSet(Arrays.asList("александр", "сашка", "шурик", "иван", "ваня", "ванечка", "ванька", "дмитрий", "дима", "митя", "сергей", "серёжа", "сережа", "серёга", "андрей", "андрюша", "алексей", "алёша", "алеша", "лёша", "леша", "михаил", "миша", "мишенька", "николай", "коля", "коленька", "владимир", "володя", "вова", "пётр", "петр", "петя", "петенька", "павел", "паша", "пашка", "максим", "макс", "евгений", "виктор", "витя", "юрий", "юра", "олег", "игорь", "роман", "рома", "денис", "артём", "артем", "тёма", "кирилл", "антон", "василий", "вася", "григорий", "гриша", "фёдор", "федор", "федя", "порфирий", "нафанаил", "степан", "стёпа", "борис", "боря", "леонид", "лёня", "леня", "константин", "костя", "виталий", "виталик", "руслан", "егор", "матвей", "тимофей", "тима", "илья", "илюша", "даниил", "данила", "даня", "никита", "владислав", "влад", "станислав", "стас", "вячеслав", "ярослав", "святослав", "глеб", "тимур", "артур", "альберт", "эдгар", "эдуард", "геннадий", "гена", "анатолий", "толя", "валерий", "валентин", "вадим", "георгий", "гоша", "жора", "семён", "семен", "сеня", "захар", "макар", "назар", "арсений", "савелий", "давид", "марк", "лев", "лёва", "филипп", "мирон", "платон", "родион", "аркадий", "игнат", "осип", "афанасий", "герасим", "тихон", "прохор", "корней", "кузьма", "фома", "лука", "яков", "яша", "наум", "трофим", "ермолай", "гаврила", "алекс", "джон", "джонни", "джек", "гарри", "рон", "том", "томас", "питер", "пол", "майкл", "майк", "дэвид", "роберт", "боб", "ричард", "уильям", "вильям", "билл", "генри", "чарльз", "чарли", "джордж", "джеймс", "джим", "лео", "люк", "эрик", "адам", "карл", "ганс", "франц", "людвиг", "отто", "альфред", "эдвард", "фред", "фрэнки", "фрэнк", "геральт", "шерлок", "ватсон", "холдэн", "фродо", "арагорн", "гэндальф", "драко", "наруто", "саске"));
    private static final Set<String> FEMALE_VERBS = new HashSet(Arrays.asList("сказала", "спросила", "ответила", "прошептала", "шепнула", "крикнула", "закричала", "вскрикнула", "воскликнула", "вздохнула", "улыбнулась", "усмехнулась", "засмеялась", "рассмеялась", "пробормотала", "добавила", "перебила", "повторила", "заметила", "подумала", "проговорила", "молвила", "промолвила", "произнесла", "фыркнула", "пояснила", "объяснила", "продолжила", "возразила", "согласилась", "призналась", "удивилась", "всхлипнула", "заплакала", "заявила", "отозвалась", "напомнила", "подхватила", "протянула", "буркнула", "кивнула", "пожала", "посмотрела", "взглянула", "обернулась", "повернулась", "приказала", "попросила", "позвала", "посоветовала", "предложила", "решила", "вспомнила", "поняла", "настаивала", "уточнила", "отрезала", "бросила", "пожаловалась", "обрадовалась", "испугалась", "рассердилась", "обиделась", "распелась", "пропела", "хмыкнула", "рявкнула", "окликнула", "поздоровалась", "попрощалась", "поблагодарила", "извинилась", "затараторила", "залепетала", "пролепетала", "переспросила", "прибавила", "заключила", "откликнулась", "нахмурилась", "покачала", "махнула", "вскричала", "прошипела", "забормотала", "хихикнула", "кашлянула", "выпалила", "пропищала", "пискнула", "проворчала", "простонала", "застонала", "завыла", "выдохнула", "ахнула", "охнула", "всплеснула", "покраснела", "вспыхнула", "побледнела", "умоляла", "закончила", "начала", "заговорила", "замолчала", "умолкла", "замерла", "умерла", "пришла", "ушла", "пошла", "вошла", "вышла", "подошла", "отошла", "прошла", "нашла", "села", "легла", "встала", "упала", "могла", "смогла", "помогла", "прочла", "принесла", "вынесла"));
    private static final Set<String> MALE_VERBS = new HashSet(Arrays.asList("сказал", "спросил", "ответил", "прошептал", "шепнул", "крикнул", "закричал", "вскрикнул", "воскликнул", "вздохнул", "улыбнулся", "усмехнулся", "засмеялся", "рассмеялся", "пробормотал", "добавил", "перебил", "повторил", "заметил", "подумал", "проговорил", "молвил", "промолвил", "произнёс", "произнес", "фыркнул", "пояснил", "объяснил", "продолжил", "возразил", "согласился", "признался", "удивился", "всхлипнул", "заплакал", "заявил", "отозвался", "напомнил", "подхватил", "протянул", "буркнул", "кивнул", "пожал", "посмотрел", "взглянул", "обернулся", "повернулся", "приказал", "попросил", "позвал", "посоветовал", "предложил", "решил", "вспомнил", "понял", "настаивал", "уточнил", "отрезал", "бросил", "пожаловался", "обрадовался", "испугался", "рассердился", "обиделся", "пропел", "хмыкнул", "рявкнул", "окликнул", "поздоровался", "попрощался", "поблагодарил", "извинился", "забормотал", "хихикнул", "крякнул", "кашлянул", "гаркнул", "прибавил", "заключил", "переспросил", "откликнулся", "нахмурился", "покачал", "махнул", "вскричал", "прошипел", "выпалил", "проворчал", "простонал", "застонал", "выдохнул", "ахнул", "охнул", "покраснел", "вспыхнул", "побледнел", "умолял", "закончил", "начал", "заговорил", "замолчал", "прохрипел", "прорычал", "прогудел", "пробасил", "отчеканил", "процедил", "умолк", "замолк", "стих", "утих", "поник", "исчез", "привык", "полез", "вылез", "влез", "умер", "замер", "отёр", "отер", "вытер", "принёс", "принес", "унёс", "унес", "вынес", "поднёс", "помог", "мог", "смог", "берёг", "берег", "лёг", "лег", "прочёл", "прочел", "спас", "тряс", "пришёл", "пришел", "ушёл", "ушел", "пошёл", "пошел", "вошёл", "вошел", "вышел", "подошёл", "подошел", "отошёл", "отошел", "прошёл", "прошел", "зашёл", "зашел", "нашёл", "нашел", "увёл", "увел", "привёл", "привел", "повёл", "повел", "сел", "встал", "упал"));
    private static final Set<String> FEMALE_PREDICATES = new HashSet(Arrays.asList("сама", "одна", "такая", "готова", "рада", "уверена", "согласна", "должна", "обязана", "виновата", "виновна", "права", "неправа", "счастлива", "несчастна", "довольна", "недовольна", "голодна", "сыта", "больна", "здорова", "занята", "свободна", "влюблена", "замужем", "беременна", "жива", "мертва", "бледна", "красна", "мила", "красива", "дурна", "умна", "глупа", "добра", "зла", "слаба", "сильна", "горда", "скромна", "тиха", "грустна", "весела", "пьяна", "трезва", "удивлена", "поражена", "возмущена", "оскорблена", "обижена", "расстроена", "испугана", "напугана", "растеряна", "взволнована", "благодарна", "признательна", "знакома", "похожа", "способна", "вынуждена", "намерена", "склонна", "верна", "нужна", "важна", "молода", "стара", "церемонная", "кислятиной", "размазней", "размазнёй", "зубастой", "дура", "дурочка", "глупая", "добрая", "упрямая"));
    private static final Set<String> MALE_PREDICATES = new HashSet(Arrays.asList("сам", "один", "такой", "готов", "рад", "уверен", "согласен", "должен", "обязан", "виноват", "виновен", "прав", "неправ", "счастлив", "несчастен", "доволен", "недоволен", "голоден", "сыт", "болен", "здоров", "занят", "свободен", "влюблён", "влюблен", "женат", "холост", "жив", "мёртв", "мертв", "бледен", "красен", "мил", "красив", "дурён", "умён", "умен", "глуп", "добр", "зол", "слаб", "силён", "силен", "горд", "скромен", "тих", "грустен", "весел", "пьян", "трезв", "удивлён", "удивлен", "поражён", "поражен", "возмущён", "возмущен", "оскорблён", "оскорблен", "обижен", "расстроен", "испуган", "напуган", "растерян", "взволнован", "благодарен", "признателен", "знаком", "похож", "способен", "вынужден", "намерен", "склонен", "верен", "нужен", "важен", "молод", "стар", "дурак", "дурачок", "глупый", "добрый", "упрямый"));
    private static final Set<String> FEMALE_VOICE_ADJ = new HashSet(Arrays.asList("женский", "девичий", "девчачий", "старушечий", "материнский", "сестрин", "тоненький", "звонкий"));
    private static final Set<String> MALE_VOICE_ADJ = new HashSet(Arrays.asList("мужской", "мальчишеский", "мальчиший", "старческий", "отцовский", "басовитый", "хриплый", "густой"));
    private static final Set<String> RECEIVE_VERBS = new HashSet(Arrays.asList("получаю", "получил", "получила", "получает", "получили", "прочёл", "прочел", "прочла", "прочитал", "прочитала", "читаю", "читал", "читала", "читает", "услышал", "услышала", "слышу", "слышал", "слышала", "расслышал", "расслышала", "послышалось", "послышался", "доносилось", "доносился", "пришло", "пришла", "прислал", "прислала", "написано", "значилось", "гласила", "гласило", "увидел", "увидела"));
    private static final Set<String> FIRST_PERSON_PRESENT_SPEECH = new HashSet(Arrays.asList("говорю", "скажу", "спрашиваю", "спрошу", "отвечаю", "отвечу", "умоляю", "прошу", "шепчу", "прошепчу", "кричу", "добавляю", "продолжаю", "повторяю", "возражаю", "произношу", "вымолвить", "успеваю", "думаю", "бормочу", "замечаю", "поясняю", "объясняю", "признаюсь", "соглашаюсь", "удивляюсь", "вздыхаю", "улыбаюсь", "усмехаюсь", "смеюсь", "предлагаю", "настаиваю", "уточняю", "переспрашиваю", "приказываю", "зову", "советую", "напоминаю", "жалуюсь"));
    private static final Set<String> WHISPER_WORDS = new HashSet(Arrays.asList("прошептал", "прошептала", "шепнул", "шепнула", "шёпотом", "шепотом", "тихо", "тихонько", "вполголоса", "едва", "пробормотал", "пробормотала", "шепчу", "шепчет"));
    private static final Set<String> SHOUT_WORDS = new HashSet(Arrays.asList("крикнул", "крикнула", "закричал", "закричала", "вскрикнул", "вскрикнула", "воскликнул", "воскликнула", "рявкнул", "рявкнула", "гаркнул", "громко", "восторженно", "вскричал", "вскричала", "заорал", "заорала", "кричит"));
    private static final Set<String> SUFFIX_STOPWORDS = new HashSet(Arrays.asList("была", "был", "было", "стала", "стал", "дела", "тела", "села", "стола", "угла", "тепла", "стекла", "начала", "сначала", "мало", "цела", "бела", "мила", "сила", "жила", "мыла", "пила", "школа", "пчела", "стрела", "скала", "мгла", "игла", "зола", "пола", "смола", "хвала", "похвала", "слова", "голова", "журнал", "журнала", "вокзал", "вокзала", "канал", "канала", "сигнал", "сигнала", "металл", "металла", "кристалл", "кристалла", "финал", "финала", "скандал", "скандала", "генерал", "генерала", "адмирал", "адмирала", "маршал", "маршала", "материал", "материала", "подвал", "подвала", "привал", "привала", "обвал", "обвала", "перевал", "перевала", "интервал", "интервала", "бокал", "бокала", "кинжал", "кинжала", "одеял", "одеяла", "зеркал", "зеркала", "покрывала", "причал", "причала", "квартал", "квартала", "портал", "портала", "провал", "провала", "сериал", "сериала", "капитал", "капитала", "интеграл", "интеграла", "идеал", "идеала", "филиал", "филиала", "потенциал", "персонал", "арсенал", "карнавал", "оригинал", "терминал", "номинал", "криминал", "самосвал", "самосвала", "сеновал", "сеновала", "правил", "правила", "чернила", "перила", "светил", "светила", "мерила", "зубила", "точила", "крокодил", "крокодила", "могила", "кобыла", "текила", "вилла", "акула", "скула", "формула", "капсула", "гранула", "предел", "предела", "придел", "придела", "отдел", "отдела", "раздел", "раздела", "удел", "удела", "ангел", "ангела", "факел", "факела", "пепел", "пепла", "чучела", "выстрел", "расстрел", "обстрел", "пробел", "масла", "числа", "кресла", "весла", "русла", "ремесла", "горла", "сверла", "седла", "тыл", "тыла", "пыл", "пыла", "рыла", "крыла", "посыла", "стол", "пол", "угол", "укол", "укола", "ствол", "ствола", "чехол", "чехла", "глагол", "глагола", "футбол", "футбола", "протокол", "протокола", "престол", "престола", "раскол", "раскола", "посол", "посла", "купол", "купола", "дьявол", "дьявола", "символ", "символа", "стул", "стула", "аул", "аула", "караул", "караула", "разгул", "разгула", "есаул", "титул", "консул", "стимул", "мускул", "смысл", "узел", "узла", "орёл", "орел", "орла", "козёл", "козел", "козла", "осёл", "осел", "осла", "котёл", "котел", "котла", "щегла", "щегол", "монгол", "вполголоса", "голоса", "полоса", "колеса", "чудеса", "небеса", "волоса", "лицо", "глаза", "слеза", "гроза", "роза", "береза", "коза", "лоза", "доза", "поза", "бал", "вал", "зал", "нал", "мал", "мил", "сил", "жил", "мел", "бел", "цел", "дел", "тел", "гул"));
    private static final Set<String> NON_NAME_WORDS = new HashSet(Arrays.asList("я", "ты", "он", "она", "оно", "мы", "вы", "они", "кто", "что", "все", "всё", "это", "то", "тот", "та", "те", "этот", "эта", "эти", "сам", "сама", "сами", "весь", "вся", "мой", "моя", "твой", "твоя", "наш", "наша", "ваш", "ваша", "его", "её", "ее", "их", "свой", "своя", "но", "и", "а", "да", "нет", "не", "ни", "же", "вот", "вон", "там", "тут", "здесь", "теперь", "потом", "затем", "тогда", "когда", "пока", "если", "хотя", "вдруг", "снова", "опять", "уже", "ещё", "еще", "только", "даже", "почти", "совсем", "очень", "так", "как", "где", "куда", "откуда", "почему", "зачем", "впрочем", "однако", "наконец", "сначала", "может", "вероятно", "конечно", "правда", "казалось", "кажется", "наверное", "видимо", "просто", "неужели", "разве", "пусть", "ветер", "дождь", "снег", "солнце", "луна", "небо", "земля", "вода", "огонь", "ночь", "день", "утро", "вечер", "год", "время", "дверь", "окно", "комната", "дом", "улица", "дорога", "лес", "гора", "река", "море", "голос", "лицо", "глаз", "глаза", "рука", "руки", "сердце", "душа", "голова", "подбородок", "чашка", "санки", "загадка", "страх", "злость", "тишина", "темнота", "свет", "тень", "письмо", "записка", "книга", "слово", "слова", "мысль", "вопрос", "ответ", "поезд", "машина", "телефон", "часы", "звонок", "шаг", "шаги", "шум", "крик", "смех", "плач", "левый", "правый", "оба", "обе", "один", "одна", "два", "две", "три", "четыре", "пять", "скоро", "боже", "господи", "чёрт", "черт", "спасибо", "здравствуйте", "привет", "прощай", "извините", "пожалуйста", "хорошо", "ладно", "ничего", "лампа", "свеча", "лестница", "стена", "пол", "потолок"));
    private static final Set<String> SPEECH_VERB_STEMS = new HashSet(Arrays.asList("сказа", "скаж", "спрос", "спрашива", "ответ", "отвеча", "шепт", "шепн", "шепч", "крик", "крич", "восклик", "вскрик", "умоля", "промолв", "вымолв", "лепеч", "лепета", "вздох", "улыб", "усмех", "смея", "бормот", "бормоч", "добав", "переби", "повтор", "замет", "замеча", "подум", "дум", "говор", "молв", "произнес", "произнёс", "произнош", "фырк", "поясн", "объясн", "продолж", "возраз", "возража", "соглас", "соглаша", "призна", "удив", "всхлип", "заплак", "заяв", "отозва", "отзыва", "напомн", "напомина", "подхват", "протян", "бурк", "кивн", "пожа", "посмотр", "взглян", "оберн", "поверн", "приказ", "попрос", "прош", "позва", "посовет", "предлож", "предлага", "реш", "вспомн", "настаив", "уточн", "отрез", "брос", "пожалов", "жалу", "обрадов", "испуг", "рассерд", "обид", "пропе", "хмык", "рявк", "оклик", "поздоров", "попрощ", "поблагодар", "извин", "хихик", "кряк", "кашлян", "гарк", "прибав", "заключ", "отклик", "нахмур", "покач", "махн", "прошип", "таратори", "выпал", "пискн", "пропищ", "ворча", "стона", "выдохн", "ахн", "охн", "прохрип", "прорыч", "прогуд", "пробас", "отчекан", "процед", "заор"));
    private static final Pattern CONTINUATION_START_RE = Pattern.compile("^(?:вы|ты|вам|тебе|вас|тебя|ваш[аеиуо]?|тво[йяеию]|итак|ведь\\s+(?:вы|ты|у\\s+вас|я)|послушай(?:те)?|слушай(?:те)?|понимае(?:шь|те)|знае(?:шь|те)|види(?:шь|те)|смотри(?:те)?|поверь(?:те)?|извини(?:те)?|прости(?:те)?|скажите|скажи|потому\\s+что\\s+(?:вы|ты)|значит,\\s+(?:вы|ты))\\b", 66);
    private static final Pattern SECOND_PERSON_WORD_RE = Pattern.compile("\\b(?:вы|вас|вам|вами|ваш|ваша|ваше|ваши|вашего|вашей|вашему|вашим|ваших|ты|тебя|тебе|тобой|тобою|твой|твоя|твоё|твое|твои|твоего|твоей)\\b", 66);
    private static final Pattern MY_WIFE_RE = Pattern.compile("\\b(?:моя|моей|мою|моею)\\s+(?:жена|жены|жене|жену|женой|супруга|супруги|супруге|супругу|супругой|невеста|невесты|невесте|невесту)\\b", 66);
    private static final Pattern MY_HUSBAND_RE = Pattern.compile("\\b(?:мой|моего|моему|моим|моём)\\s+(?:муж|мужа|мужу|мужем|супруг|супруга|супругу|супругом|жених|жениха|жениху|женихом)\\b", 66);
    private static final Pattern MY_GIRLFRIEND_RE = Pattern.compile("\\b(?:моя|моей|мою)\\s+(?:девушка|девушки|девушке|девушку|девушкой)\\b", 66);
    private static final Pattern MY_BOYFRIEND_RE = Pattern.compile("\\b(?:мой|моего|моему|моим)\\s+(?:парень|парня|парню|парнем)\\b", 66);
    private static final Pattern YOUR_WIFE_RE = Pattern.compile("\\b(?:ваша|вашей|вашу|твоя|твоей|твою)\\s+(?:жена|жены|жене|жену|супруга|супруги|супруге|супругу|невеста|невесты)\\b", 66);
    private static final Pattern YOUR_HUSBAND_RE = Pattern.compile("\\b(?:ваш|вашего|вашему|вашим|твой|твоего|твоему|твоим)\\s+(?:муж|мужа|мужу|мужем|супруг|супруга|супругу|супругом|жених|жениха)\\b", 66);
    private static final Pattern FEM_INSTR_PRED_RE = Pattern.compile("\\b(?:быть\\s+такой|не\\s+быть\\s+[а-яё]+ой|такой\\s+(?:кислятиной|размазн[её]й|глупой|доброй|милой|церемонной|упрямой|наивной|гордой))\\b", 66);
    private static final Pattern FROM_HER_RE = Pattern.compile("\\b(?:у\\s+неё|у\\s+нее|на\\s+её|на\\s+ее|от\\s+неё|от\\s+нее|в\\s+её|в\\s+ее)\\b", 66);
    private static final Pattern FROM_HIM_RE = Pattern.compile("\\b(?:у\\s+него|на\\s+его|от\\s+него|в\\s+его)\\b", 66);
    private static final Pattern LEADING_AFTER_DASH_RE = Pattern.compile("^[,;.!?\\s]*[\\u2014\\u2013\\-]\\s*");
    private final Map<String, String> learnedCharGenders = new HashMap();
    private List<List<Segment>> chapterCache = null;
    private boolean chapterCacheRoleMode = false;
    private String lastSpeakerGender = null;
    private String firstPersonGender = null;
    private int seenFemaleAge = 99;
    private int seenMaleAge = 99;
    private int nonDialogueStreak = 0;
    private String pendingIntroGender = null;
    private boolean keepPreviousSpeaker = false;
    private boolean prevWasDashDialogue = false;
    private boolean lastDashWasStrong = false;

    public static final class Segment {
        public final float pitchMul;
        public final float rateMul;
        public final String role;
        public final String text;

        public Segment(String str, String str2, float f, float f2) {
            this.text = str;
            this.role = str2;
            this.pitchMul = f;
            this.rateMul = f2;
        }
    }

    private static final class ParaPlan {
        String dashRole;
        boolean isDash;
        boolean mixedAtPoint;
        List<Segment> rawSegs;
        boolean strong;

        private ParaPlan() {
        }
    }

    public void resetContext() {
        this.lastSpeakerGender = null;
        this.firstPersonGender = null;
        this.seenFemaleAge = 99;
        this.seenMaleAge = 99;
        this.nonDialogueStreak = 0;
        this.pendingIntroGender = null;
        this.keepPreviousSpeaker = false;
        this.prevWasDashDialogue = false;
        this.lastDashWasStrong = false;
        this.learnedCharGenders.clear();
        this.chapterCache = null;
    }

    private void resetRunningStateKeepChapterKnowledge() {
        this.lastSpeakerGender = null;
        this.seenFemaleAge = 99;
        this.seenMaleAge = 99;
        this.nonDialogueStreak = 0;
        this.pendingIntroGender = null;
        this.keepPreviousSpeaker = false;
        this.prevWasDashDialogue = false;
        this.lastDashWasStrong = false;
    }

    public static String normalizeText(String str) {
        if (str == null) {
            return "";
        }
        return WHITESPACE_RE.matcher(MULTI_DASH_RE.matcher(FOOTNOTE_RE.matcher(INVISIBLE_RE.matcher(str).replaceAll("")).replaceAll("")).replaceAll(" — ").replace("…", "...").replace('*', ' ')).replaceAll(" ").trim();
    }

    public static boolean containsCyrillic(String str) {
        return str != null && CYRILLIC_RE.matcher(str).find();
    }

    public static boolean isSpeakable(String str) {
        return str != null && HAS_SPEAKABLE_RE.matcher(str).find();
    }

    public void prepareChapter(List<String> list, boolean z, String str) {
        resetContext();
        this.chapterCacheRoleMode = z;
        if (list == null || list.isEmpty() || !z) {
            return;
        }
        int size = list.size();
        String[] strArr = new String[size];
        for (int i = 0; i < size; i++) {
            strArr[i] = normalizeText(list.get(i));
        }
        learnFromChapter(strArr);
        ParaPlan[] paraPlanArr = new ParaPlan[size];
        resetRunningStateKeepChapterKnowledge();
        int i2 = 0;
        while (true) {
            boolean z2 = true;
            if (i2 >= size) {
                break;
            }
            String str2 = strArr[i2];
            ParaPlan paraPlan = new ParaPlan();
            paraPlanArr[i2] = paraPlan;
            if (!isSpeakable(str2)) {
                paraPlan.rawSegs = new ArrayList();
            } else {
                boolean z3 = this.seenFemaleAge <= 8 && this.seenMaleAge <= 8;
                paraPlan.isDash = LEADING_DASH.matcher(str2).find();
                this.lastDashWasStrong = false;
                paraPlan.rawSegs = segmentRawNormalized(str2, str);
                paraPlan.strong = this.lastDashWasStrong;
                if (!z3 && (this.seenFemaleAge > 8 || this.seenMaleAge > 8)) {
                    z2 = false;
                }
                paraPlan.mixedAtPoint = z2;
                if (paraPlan.isDash) {
                    for (Segment segment : paraPlan.rawSegs) {
                        if (ROLE_FEMALE.equals(segment.role) || ROLE_MALE.equals(segment.role)) {
                            paraPlan.dashRole = segment.role;
                            break;
                        }
                    }
                }
            }
            i2++;
        }
        int i3 = 0;
        while (i3 < size) {
            if (!paraPlanArr[i3].isDash || paraPlanArr[i3].strong || paraPlanArr[i3].dashRole == null) {
                i3++;
            } else {
                int i4 = i3;
                while (i4 < size && paraPlanArr[i4].isDash && !paraPlanArr[i4].strong && paraPlanArr[i4].dashRole != null) {
                    i4++;
                }
                int i5 = i4 - 1;
                int i6 = (i5 - i3) + 1;
                if ((i3 == 0 || !paraPlanArr[i3 + (-1)].isDash) && i6 <= 6 && i4 < size && paraPlanArr[i4].isDash && paraPlanArr[i4].strong && paraPlanArr[i4].dashRole != null && paraPlanArr[i4].mixedAtPoint) {
                    String str3 = paraPlanArr[i4].dashRole;
                    while (i5 >= i3) {
                        str3 = opposite(str3);
                        replaceSpeechRole(paraPlanArr[i5].rawSegs, str3);
                        paraPlanArr[i5].dashRole = str3;
                        i5--;
                    }
                }
                i3 = i4;
            }
        }
        ArrayList arrayList = new ArrayList(size);
        for (int i7 = 0; i7 < size; i7++) {
            arrayList.add(paraPlanArr[i7].rawSegs);
        }
        this.chapterCache = arrayList;
    }

    public List<Segment> segmentAt(int i, String str, boolean z, String str2, int i2) {
        List<List<Segment>> list;
        if (z && (list = this.chapterCache) != null && this.chapterCacheRoleMode && i >= 0 && i < list.size()) {
            ArrayList arrayList = new ArrayList();
            appendChunked(arrayList, this.chapterCache.get(i), i2);
            return arrayList;
        }
        return segment(str, z, str2, i2);
    }

    public List<Segment> segment(String str, boolean z, String str2, int i) {
        ArrayList arrayList = new ArrayList();
        String normalizeText = normalizeText(str);
        if (!isSpeakable(normalizeText)) {
            return arrayList;
        }
        if (!z) {
            Iterator<String> it = splitSentences(normalizeText, i).iterator();
            while (it.hasNext()) {
                arrayList.add(new Segment(it.next(), ROLE_NARRATOR, 1.0f, 1.0f));
            }
            return arrayList;
        }
        appendChunked(arrayList, segmentRawNormalized(normalizeText, str2), i);
        return arrayList;
    }

    /* JADX WARN: Code restructure failed: missing block: B:52:0x00d8, code lost:
    
        if (r3 < 1) goto L73;
     */
    /* JADX WARN: Code restructure failed: missing block: B:54:0x00da, code lost:
    
        if (r1 == 0) goto L69;
     */
    /* JADX WARN: Code restructure failed: missing block: B:56:0x00de, code lost:
    
        if (r3 < (r1 * 2)) goto L74;
     */
    /* JADX WARN: Code restructure failed: missing block: B:58:0x00e0, code lost:
    
        r14.learnedCharGenders.put(r0.getKey(), app.lista.reader.DialogueSegmenter.ROLE_MALE);
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private void learnFromChapter(String[] strArr) {
        HashMap hashMap = new HashMap();
        int i = 0;
        int i2 = 0;
        for (String str : strArr) {
            if (isSpeakable(str)) {
                Pattern pattern = LEADING_DASH;
                if (pattern.matcher(str).find()) {
                    String[] split = INLINE_DASH_SPLIT.split(pattern.matcher(str).replaceFirst("").trim());
                    if (split.length > 1) {
                        boolean[] classifyDashClauses = classifyDashClauses(split);
                        for (int i3 = 0; i3 < split.length; i3++) {
                            if (classifyDashClauses[i3]) {
                                String trim = split[i3].trim();
                                String detectFirstPersonGenderInText = detectFirstPersonGenderInText(trim);
                                if (ROLE_FEMALE.equals(detectFirstPersonGenderInText)) {
                                    i2 += 2;
                                } else if (ROLE_MALE.equals(detectFirstPersonGenderInText)) {
                                    i += 2;
                                }
                                collectNameGenderVotes(trim, hashMap);
                            }
                        }
                    }
                } else {
                    String replaceAll = QUOTE_SPAN.matcher(str).replaceAll(" , ");
                    String detectFirstPersonGenderInText2 = detectFirstPersonGenderInText(replaceAll);
                    if (ROLE_FEMALE.equals(detectFirstPersonGenderInText2)) {
                        i2++;
                    } else if (ROLE_MALE.equals(detectFirstPersonGenderInText2)) {
                        i++;
                    }
                    collectNameGenderVotes(replaceAll, hashMap);
                }
            }
        }
        if (i > i2) {
            this.firstPersonGender = ROLE_MALE;
        } else if (i2 > i) {
            this.firstPersonGender = ROLE_FEMALE;
        }
        Iterator<Map.Entry<String, int[]>> it = hashMap.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, int[]> next = it.next();
            int i4 = next.getValue()[0];
            int i5 = next.getValue()[1];
            if (i4 > i5 && i4 >= 1 && (i5 == 0 || i4 >= i5 * 2)) {
                this.learnedCharGenders.put(next.getKey(), ROLE_FEMALE);
            }
        }
    }

    private void collectNameGenderVotes(String str, Map<String, int[]> map) {
        String pastVerbGender;
        if (str == null || str.isEmpty()) {
            return;
        }
        for (String str2 : SENTENCE_SPLIT_RE.split(str)) {
            ArrayList arrayList = new ArrayList();
            ArrayList arrayList2 = new ArrayList();
            Matcher matcher = WORD_TOKEN.matcher(str2);
            while (matcher.find() && arrayList.size() < 40) {
                String group = matcher.group();
                arrayList.add(group);
                arrayList2.add(group.toLowerCase(RU));
            }
            int i = 0;
            while (i < arrayList.size()) {
                String str3 = (String) arrayList.get(i);
                String str4 = (String) arrayList2.get(i);
                if (isCandidateProperName(str3, str4, i == 0) && ((i <= 0 || !PREPOSITIONS.contains(arrayList2.get(i - 1))) && !FEMALE_NAMES.contains(str4) && !MALE_NAMES.contains(str4) && !FEMALE_PRONOUNS_NOUNS.contains(str4) && !MALE_PRONOUNS_NOUNS.contains(str4))) {
                    int i2 = 3;
                    int[] iArr = {-1, 1, 2};
                    int i3 = 0;
                    while (true) {
                        if (i3 >= i2) {
                            break;
                        }
                        int i4 = iArr[i3];
                        int i5 = i + i4;
                        if (i5 < 0 || i5 >= arrayList2.size() || ((i4 == 2 && !INTERVENING_WORDS.contains(arrayList2.get(i + 1))) || (pastVerbGender = pastVerbGender((String) arrayList2.get(i5), true)) == null)) {
                            i3++;
                            i2 = 3;
                        } else {
                            int[] iArr2 = map.get(str4);
                            if (iArr2 == null) {
                                iArr2 = new int[2];
                                map.put(str4, iArr2);
                            }
                            if (ROLE_FEMALE.equals(pastVerbGender)) {
                                iArr2[0] = iArr2[0] + 1;
                            } else {
                                iArr2[1] = iArr2[1] + 1;
                            }
                        }
                    }
                }
                i++;
            }
        }
    }

    private static boolean isCandidateProperName(String str, String str2, boolean z) {
        if (str.length() < 3 || str.length() > 22 || !Character.isUpperCase(str.charAt(0))) {
            return false;
        }
        if ((str.length() <= 1 || !Character.isUpperCase(str.charAt(1))) && !NON_NAME_WORDS.contains(str2) && !PREPOSITIONS.contains(str2) && !SUFFIX_STOPWORDS.contains(str2) && !INTERVENING_WORDS.contains(str2) && !CLAUSE_BREAK_WORDS.contains(str2)) {
            return (z && (str2.endsWith("о") || str2.endsWith("е") || str2.endsWith("ть") || str2.endsWith("ться") || str2.endsWith("вшись") || str2.endsWith("ись") || str2.endsWith("ась") || str2.endsWith("ые") || str2.endsWith("ие") || str2.endsWith("ого") || str2.endsWith("его") || str2.endsWith("ому") || str2.endsWith("ему") || str2.endsWith("ыми") || str2.endsWith("ими"))) ? false : true;
        }
        return false;
    }

    private List<Segment> segmentRawNormalized(String str, String str2) {
        List<Segment> parseQuotedDialogue;
        this.seenFemaleAge = Math.min(99, this.seenFemaleAge + 1);
        this.seenMaleAge = Math.min(99, this.seenMaleAge + 1);
        Pattern pattern = LEADING_DASH;
        if (pattern.matcher(str).find()) {
            this.nonDialogueStreak = 0;
            List<Segment> parseDashDialogue = parseDashDialogue(pattern.matcher(str).replaceFirst("").trim(), str2);
            this.prevWasDashDialogue = true;
            return parseDashDialogue;
        }
        if (QUOTE_SPAN.matcher(str).find() && (parseQuotedDialogue = parseQuotedDialogue(str, str2)) != null && !parseQuotedDialogue.isEmpty()) {
            this.nonDialogueStreak = 0;
            this.prevWasDashDialogue = false;
            return parseQuotedDialogue;
        }
        if (this.prevWasDashDialogue && this.lastSpeakerGender != null && looksLikeSpeechContinuation(str)) {
            this.nonDialogueStreak = 0;
            this.pendingIntroGender = null;
            this.keepPreviousSpeaker = false;
            recordSpeaker(this.lastSpeakerGender);
            float[] prosodyForSpeech = prosodyForSpeech(str, "");
            ArrayList arrayList = new ArrayList();
            arrayList.add(new Segment(str, this.lastSpeakerGender, prosodyForSpeech[0], prosodyForSpeech[1]));
            return arrayList;
        }
        this.prevWasDashDialogue = false;
        String detectFirstPersonGenderInText = detectFirstPersonGenderInText(str);
        if (detectFirstPersonGenderInText != null && this.firstPersonGender == null) {
            this.firstPersonGender = detectFirstPersonGenderInText;
        }
        boolean mentionsGender = mentionsGender(str, ROLE_FEMALE);
        boolean mentionsGender2 = mentionsGender(str, ROLE_MALE);
        if (this.firstPersonGender != null && containsStandaloneWord(str, "я")) {
            if (ROLE_MALE.equals(this.firstPersonGender)) {
                mentionsGender2 = true;
            } else {
                mentionsGender = true;
            }
        }
        if (mentionsGender) {
            this.seenFemaleAge = 0;
        }
        if (mentionsGender2) {
            this.seenMaleAge = 0;
        }
        String extractTrailingIntroGender = extractTrailingIntroGender(str);
        this.pendingIntroGender = extractTrailingIntroGender;
        this.keepPreviousSpeaker = false;
        if (extractTrailingIntroGender == null && this.lastSpeakerGender != null && str.length() <= 260) {
            if (SILENCE_PHRASE_RE.matcher(str).find()) {
                this.keepPreviousSpeaker = true;
            } else {
                String detectGender = detectGender(str, false);
                if (this.lastSpeakerGender.equals(detectGender) && ((!ROLE_MALE.equals(detectGender) || !mentionsGender) && (!ROLE_FEMALE.equals(detectGender) || !mentionsGender2))) {
                    this.keepPreviousSpeaker = true;
                }
            }
        }
        int i = this.nonDialogueStreak + 1;
        this.nonDialogueStreak = i;
        if (i >= 5 && this.pendingIntroGender == null) {
            this.lastSpeakerGender = null;
            this.keepPreviousSpeaker = false;
        }
        ArrayList arrayList2 = new ArrayList();
        arrayList2.add(new Segment(str, ROLE_NARRATOR, 1.0f, 1.0f));
        return arrayList2;
    }

    private boolean[] classifyDashClauses(String[] strArr) {
        boolean[] zArr = new boolean[strArr.length];
        for (int i = 0; i < strArr.length; i++) {
            String trim = strArr[i].trim();
            if (!trim.isEmpty()) {
                if (i == 0) {
                    zArr[i] = false;
                } else {
                    int i2 = i - 1;
                    String trim2 = strArr[i2].trim();
                    boolean endsWithSpeechPunct = endsWithSpeechPunct(trim2);
                    if (!zArr[i2] && endsWithSpeechPunct && looksLikeAttribution(trim)) {
                        zArr[i] = true;
                    } else if (zArr[i2]) {
                        if (!(!(trim2.endsWith(".") || trim2.endsWith("!") || trim2.endsWith("?")) || Character.isUpperCase(firstLetter(trim))) || (endsWithSpeechPunct && looksLikeAttribution(trim) && Character.isLowerCase(firstLetter(trim)))) {
                            zArr[i] = true;
                        } else {
                            zArr[i] = false;
                        }
                    } else {
                        zArr[i] = false;
                    }
                }
            }
        }
        return zArr;
    }

    /* JADX WARN: Removed duplicated region for block: B:102:0x0187  */
    /* JADX WARN: Removed duplicated region for block: B:106:0x019e  */
    /* JADX WARN: Removed duplicated region for block: B:121:0x01dd  */
    /* JADX WARN: Removed duplicated region for block: B:129:0x011b  */
    /* JADX WARN: Removed duplicated region for block: B:50:0x00c7  */
    /* JADX WARN: Removed duplicated region for block: B:82:0x0112  */
    /* JADX WARN: Removed duplicated region for block: B:90:0x0144  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private List<Segment> parseDashDialogue(String str, String str2) {
        boolean z;
        String detectSelfGenderInSpeech;
        String detectAddresseeGenderInSpeech;
        String str3 = null;
        int i;
        boolean z2;
        String trim;
        String str4 = null;
        boolean z3 = false;
        String str5 = this.pendingIntroGender;
        boolean z4 = this.keepPreviousSpeaker;
        String str6 = null;
        this.pendingIntroGender = null;
        this.keepPreviousSpeaker = false;
        String[] split = INLINE_DASH_SPLIT.split(str);
        boolean z5 = true;
        boolean[] classifyDashClauses = split.length > 1 ? classifyDashClauses(split) : new boolean[]{false};
        StringBuilder sb = new StringBuilder();
        StringBuilder sb2 = new StringBuilder();
        String str7 = "";
        for (int i2 = 0; i2 < split.length; i2++) {
            String trim2 = split[i2].trim();
            if (!trim2.isEmpty()) {
                if (classifyDashClauses[i2]) {
                    if (str7.isEmpty()) {
                        str7 = trim2;
                    }
                    sb2.append(' ');
                    sb2.append(trim2);
                } else {
                    sb.append(' ');
                    sb.append(trim2);
                }
            }
        }
        String trim3 = sb.toString().trim();
        String trim4 = sb2.toString().trim();
        String detectFirstPersonGenderInText = detectFirstPersonGenderInText(trim4);
        if (detectFirstPersonGenderInText != null) {
            this.firstPersonGender = detectFirstPersonGenderInText;
        }
        if (!trim4.isEmpty()) {
            if (str7.isEmpty()) {
                str7 = trim4;
            }
            String extractPrimaryAttributionClause = extractPrimaryAttributionClause(str7);
            String detectGender = detectGender(extractPrimaryAttributionClause, true);
            if (detectGender == null) {
                detectGender = detectGender(trim4, true);
            }
            if (detectGender == null && hasFirstPersonReference(extractPrimaryAttributionClause)) {
                str6 = this.firstPersonGender;
                if (str6 == null) {
                    String detectAddresseeGenderInSpeech2 = detectAddresseeGenderInSpeech(trim3);
                    if (detectAddresseeGenderInSpeech2 != null) {
                        str6 = opposite(detectAddresseeGenderInSpeech2);
                        this.firstPersonGender = str6;
                    } else {
                        int i3 = this.seenFemaleAge;
                        if (i3 <= 5 && this.seenMaleAge > 5) {
                            this.firstPersonGender = ROLE_MALE;
                            str6 = ROLE_MALE;
                        } else if (this.seenMaleAge <= 5 && i3 > 5) {
                            this.firstPersonGender = ROLE_FEMALE;
                            str6 = ROLE_FEMALE;
                        }
                    }
                }
                if (str6 != null) {
                    z = true;
                    detectSelfGenderInSpeech = detectSelfGenderInSpeech(trim3);
                    if (str6 == null && detectSelfGenderInSpeech != null) {
                        str6 = detectSelfGenderInSpeech;
                        z = true;
                    }
                    if (str6 == null || str5 == null) {
                        str5 = str6;
                    } else {
                        z = true;
                    }
                    detectAddresseeGenderInSpeech = detectAddresseeGenderInSpeech(trim3);
                    if (str5 == null && detectAddresseeGenderInSpeech != null) {
                        z3 = this.seenFemaleAge > 8 && this.seenMaleAge <= 8;
                        String str8 = this.firstPersonGender;
                        boolean z6 = str8 == null && !str8.equals(detectAddresseeGenderInSpeech);
                        if (!z3 || z6) {
                            str5 = opposite(detectAddresseeGenderInSpeech);
                            z = true;
                        }
                    }
                    if (str5 == null && z4 && (str4 = this.lastSpeakerGender) != null) {
                        str5 = str4;
                        z = true;
                    }
                    if (str5 != null) {
                        str3 = resolveUnattributedRole(str2);
                        z = false;
                    } else {
                        str3 = str5;
                    }
                    this.lastDashWasStrong = z;
                    recordSpeaker(str3);
                    if (!ROLE_FEMALE.equals(detectAddresseeGenderInSpeech) && ROLE_MALE.equals(str3)) {
                        this.seenFemaleAge = 0;
                    } else if (ROLE_MALE.equals(detectAddresseeGenderInSpeech) && ROLE_FEMALE.equals(str3)) {
                        this.seenMaleAge = 0;
                    }
                    if (!trim4.isEmpty()) {
                        if (containsAnyWord(trim4, "ей", "её", "ее", "ней", "неё", "нее")) {
                            this.seenFemaleAge = 0;
                        }
                        if (containsAnyWord(trim4, "ему", "ним", "него")) {
                            this.seenMaleAge = 0;
                        }
                    }
                    if (split.length > 1 && classifyDashClauses[split.length - 1]) {
                        trim = split[split.length - 1].trim();
                        if (trim.endsWith(":")) {
                            this.pendingIntroGender = extractTrailingIntroGender(trim);
                        }
                    }
                    ArrayList arrayList = new ArrayList();
                    StringBuilder sb3 = new StringBuilder();
                    boolean z7 = false;
                    i = 0;
                    z2 = false;
                    while (i < split.length) {
                        String trim5 = split[i].trim();
                        if (!trim5.isEmpty()) {
                            if (!z2) {
                                sb3.append(trim5);
                                z7 = classifyDashClauses[i];
                                z2 = z5;
                            } else if (classifyDashClauses[i] == z7) {
                                sb3.append(" — ");
                                sb3.append(trim5);
                            } else {
                                flushDashPart(arrayList, sb3.toString(), z7, str3, trim4);
                                sb3.setLength(0);
                                sb3.append(trim5);
                                z7 = classifyDashClauses[i];
                            }
                        }
                        i++;
                        z5 = true;
                    }
                    if (z2) {
                        flushDashPart(arrayList, sb3.toString(), z7, str3, trim4);
                    }
                    return arrayList;
                }
            }
            str6 = detectGender;
            if (str6 != null) {
            }
        }
        z = false;
        detectSelfGenderInSpeech = detectSelfGenderInSpeech(trim3);
        if (str6 == null) {
            str6 = detectSelfGenderInSpeech;
            z = true;
        }
        if (str6 == null) {
        }
        str5 = str6;
        detectAddresseeGenderInSpeech = detectAddresseeGenderInSpeech(trim3);
        if (str5 == null) {
            if (this.seenFemaleAge > 8) {
            }
            String str82 = this.firstPersonGender;
            if (str82 == null) {
            }
            if (!z3) {
            }
            str5 = opposite(detectAddresseeGenderInSpeech);
            z = true;
        }
        if (str5 == null) {
            str5 = str4;
            z = true;
        }
        if (str5 != null) {
        }
        this.lastDashWasStrong = z;
        recordSpeaker(str3);
        if (!ROLE_FEMALE.equals(detectAddresseeGenderInSpeech)) {
        }
        if (ROLE_MALE.equals(detectAddresseeGenderInSpeech)) {
            this.seenMaleAge = 0;
        }
        if (!trim4.isEmpty()) {
        }
        if (split.length > 1) {
            trim = split[split.length - 1].trim();
            if (trim.endsWith(":")) {
            }
        }
        ArrayList arrayList2 = new ArrayList();
        StringBuilder sb32 = new StringBuilder();
        boolean z72 = false;
        i = 0;
        z2 = false;
        while (i < split.length) {
        }
        if (z2) {
        }
        return arrayList2;
    }

    private void flushDashPart(List<Segment> list, String str, boolean z, String str2, String str3) {
        String trim = str.trim();
        if (isSpeakable(trim)) {
            if (z) {
                list.add(new Segment(trim, ROLE_NARRATOR, 1.0f, 1.0f));
            } else {
                float[] prosodyForSpeech = prosodyForSpeech(trim, str3);
                list.add(new Segment(trim, str2, prosodyForSpeech[0], prosodyForSpeech[1]));
            }
        }
    }

    private List<Segment> parseQuotedDialogue(String str, String str2) {
        int i;
        boolean z;
        int i2;
        Matcher matcher = QUOTE_SPAN.matcher(str);
        ArrayList<int[]> arrayList = new ArrayList();
        while (true) {
            i = 1;
            if (!matcher.find()) {
                break;
            }
            String trim = matcher.group().substring(1, matcher.group().length() - 1).trim();
            boolean hasColonShortlyBefore = hasColonShortlyBefore(str, matcher.start());
            if (hasColonShortlyBefore || trim.length() >= 10 || trim.contains(" ") || trim.endsWith("!") || trim.endsWith("?")) {
                if (trim.length() > 8 || trim.contains(" ") || hasColonShortlyBefore || !isOnomatopoeia(trim)) {
                    arrayList.add(new int[]{matcher.start(), matcher.end()});
                }
            }
        }
        String str3 = null;
        if (arrayList.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        int i3 = 0;
        for (int[] iArr : arrayList) {
            sb.append(' ');
            sb.append((CharSequence) str, i3, iArr[0]);
            i3 = iArr[1];
        }
        sb.append(' ');
        sb.append(str.substring(i3));
        String trim2 = sb.toString().trim();
        if (trim2.replaceAll("[\\p{Punct}\\s]+", "").isEmpty()) {
            String detectSelfGenderInSpeech = detectSelfGenderInSpeech(str.substring(((int[]) arrayList.get(0))[0] + 1, ((int[]) arrayList.get(0))[1] - 1).trim());
            if (this.pendingIntroGender == null && detectSelfGenderInSpeech == null) {
                return null;
            }
        } else {
            if (!hasSpeechVerb(trim2) && !trim2.contains(":") && !containsReceiveVerb(trim2)) {
                return null;
            }
            if (!hasSpeechVerb(trim2) && !containsReceiveVerb(trim2)) {
                Iterator it = arrayList.iterator();
                while (true) {
                    if (!it.hasNext()) {
                        z = false;
                        break;
                    }
                    if (hasColonShortlyBefore(str, ((int[]) it.next())[0])) {
                        z = true;
                        break;
                    }
                }
                if (!z) {
                    return null;
                }
            }
        }
        String detectFirstPersonGenderInText = detectFirstPersonGenderInText(trim2);
        if (detectFirstPersonGenderInText != null && this.firstPersonGender == null) {
            this.firstPersonGender = detectFirstPersonGenderInText;
        }
        if (mentionsGender(trim2, ROLE_FEMALE)) {
            this.seenFemaleAge = 0;
        }
        if (mentionsGender(trim2, ROLE_MALE)) {
            this.seenMaleAge = 0;
        }
        String str4 = this.pendingIntroGender;
        this.pendingIntroGender = null;
        this.keepPreviousSpeaker = false;
        ArrayList arrayList2 = new ArrayList();
        int i4 = 0;
        int i5 = 0;
        while (i4 < arrayList.size()) {
            int[] iArr2 = (int[]) arrayList.get(i4);
            String trim3 = str.substring(i5, iArr2[0]).trim();
            if (isSpeakable(trim3)) {
                arrayList2.add(new Segment(trim3, ROLE_NARRATOR, 1.0f, 1.0f));
            }
            int i6 = i4 + 1;
            String trim4 = str.substring(iArr2[i], i6 < arrayList.size() ? ((int[]) arrayList.get(i6))[0] : str.length()).trim();
            String trim5 = str.substring(iArr2[0] + i, iArr2[i] - i).trim();
            String resolveQuoteSpanRole = resolveQuoteSpanRole(trim3, trim4, trim5, i4 == 0 ? str4 : str3, str2);
            recordSpeaker(resolveQuoteSpanRole);
            if (isSpeakable(trim5)) {
                float[] prosodyForSpeech = prosodyForSpeech(trim5, trim3 + " " + trim4);
                i2 = 1;
                arrayList2.add(new Segment(trim5, resolveQuoteSpanRole, prosodyForSpeech[0], prosodyForSpeech[1]));
            } else {
                i2 = 1;
            }
            i5 = iArr2[i2];
            i = i2;
            i4 = i6;
            str3 = null;
        }
        if (i5 < str.length()) {
            String trim6 = str.substring(i5).trim();
            if (isSpeakable(trim6)) {
                arrayList2.add(new Segment(trim6, ROLE_NARRATOR, 1.0f, 1.0f));
                this.pendingIntroGender = extractTrailingIntroGender(trim6);
            }
        }
        return arrayList2;
    }

    private String resolveQuoteSpanRole(String str, String str2, String str3, String str4, String str5) {
        String resolveBeforeQuoteClause;
        String str6;
        String resolveBeforeQuoteClause2;
        if (str.isEmpty() && str4 != null && str2.replaceAll("[\\p{Punct}\\s]+", "").isEmpty()) {
            return str4;
        }
        String lastSentenceOf = lastSentenceOf(str);
        boolean endsWith = str.trim().endsWith(":");
        if (endsWith && !lastSentenceOf.isEmpty() && (resolveBeforeQuoteClause2 = resolveBeforeQuoteClause(lastSentenceOf, str3)) != null) {
            return resolveBeforeQuoteClause2;
        }
        String trim = str2.trim();
        Matcher matcher = LEADING_AFTER_DASH_RE.matcher(trim);
        String trim2 = matcher.find() ? trim.substring(matcher.end()).trim() : "";
        if (!trim2.isEmpty() && !trim.endsWith(":") && !startsWithCoordinatingConj(trim2) && looksLikeAttribution(trim2)) {
            String extractPrimaryAttributionClause = extractPrimaryAttributionClause(trim2);
            String detectGender = detectGender(extractPrimaryAttributionClause, true);
            if (detectGender != null) {
                return detectGender;
            }
            if (hasFirstPersonReference(extractPrimaryAttributionClause) && (str6 = this.firstPersonGender) != null) {
                return str6;
            }
        }
        if (!endsWith && !lastSentenceOf.isEmpty() && (resolveBeforeQuoteClause = resolveBeforeQuoteClause(lastSentenceOf, str3)) != null) {
            return resolveBeforeQuoteClause;
        }
        String detectSelfGenderInSpeech = detectSelfGenderInSpeech(str3);
        if (detectSelfGenderInSpeech != null) {
            return detectSelfGenderInSpeech;
        }
        if (str4 != null) {
            return str4;
        }
        String detectAddresseeGenderInSpeech = detectAddresseeGenderInSpeech(str3);
        if (detectAddresseeGenderInSpeech != null && this.seenFemaleAge <= 8 && this.seenMaleAge <= 8) {
            return opposite(detectAddresseeGenderInSpeech);
        }
        return resolveUnattributedRole(str5);
    }

    private String resolveBeforeQuoteClause(String str, String str2) {
        String resolveReceivedMessageGender;
        if (containsReceiveVerb(str) && (resolveReceivedMessageGender = resolveReceivedMessageGender(str, str2)) != null) {
            return resolveReceivedMessageGender;
        }
        String detectVoiceAdjectiveGender = detectVoiceAdjectiveGender(str);
        if (detectVoiceAdjectiveGender != null) {
            return detectVoiceAdjectiveGender;
        }
        String detectGenitiveSourceGender = detectGenitiveSourceGender(str);
        return detectGenitiveSourceGender != null ? detectGenitiveSourceGender : detectClauseSpeakerGender(str);
    }

    private static boolean startsWithCoordinatingConj(String str) {
        Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
        if (!matcher.find()) {
            return false;
        }
        String group = matcher.group();
        return "и".equals(group) || "а".equals(group) || "но".equals(group) || "затем".equals(group) || "потом".equals(group);
    }

    private String resolveReceivedMessageGender(String str, String str2) {
        String lowerCase = str.toLowerCase(RU);
        if (FROM_HER_RE.matcher(lowerCase).find()) {
            return ROLE_FEMALE;
        }
        if (FROM_HIM_RE.matcher(lowerCase).find()) {
            return ROLE_MALE;
        }
        String detectVoiceAdjectiveGender = detectVoiceAdjectiveGender(str);
        if (detectVoiceAdjectiveGender != null) {
            return detectVoiceAdjectiveGender;
        }
        String detectGenitiveSourceGender = detectGenitiveSourceGender(str);
        if (detectGenitiveSourceGender != null) {
            return detectGenitiveSourceGender;
        }
        String detectSelfGenderInSpeech = detectSelfGenderInSpeech(str2);
        if (detectSelfGenderInSpeech != null) {
            return detectSelfGenderInSpeech;
        }
        String detectClauseSpeakerGender = detectClauseSpeakerGender(str);
        if (detectClauseSpeakerGender == null && hasFirstPersonReference(str)) {
            detectClauseSpeakerGender = this.firstPersonGender;
        }
        if (detectClauseSpeakerGender == null) {
            return null;
        }
        if (this.seenFemaleAge <= 10 && this.seenMaleAge <= 10) {
            return opposite(detectClauseSpeakerGender);
        }
        return null;
    }

    private String extractTrailingIntroGender(String str) {
        String resolveReceivedMessageGender;
        if (str != null && !str.isEmpty()) {
            String trim = str.trim();
            boolean endsWith = trim.endsWith(":");
            String lastSentenceOf = lastSentenceOf(trim);
            if (lastSentenceOf.isEmpty()) {
                return null;
            }
            if (!endsWith) {
                String lastClauseOf = lastClauseOf(lastSentenceOf);
                if (hasDirectIntroSpeechVerb(lastClauseOf)) {
                    return detectClauseSpeakerGender(lastClauseOf);
                }
                return null;
            }
            String lastClauseOf2 = lastClauseOf(lastSentenceOf);
            if ((containsReceiveVerb(lastClauseOf2) || containsReceiveVerb(lastSentenceOf)) && (resolveReceivedMessageGender = resolveReceivedMessageGender(lastSentenceOf, "")) != null) {
                return resolveReceivedMessageGender;
            }
            String detectVoiceAdjectiveGender = detectVoiceAdjectiveGender(lastClauseOf2);
            if (detectVoiceAdjectiveGender != null) {
                return detectVoiceAdjectiveGender;
            }
            String detectGenitiveSourceGender = detectGenitiveSourceGender(lastClauseOf2);
            if (detectGenitiveSourceGender != null) {
                return detectGenitiveSourceGender;
            }
            String detectClauseSpeakerGender = detectClauseSpeakerGender(lastClauseOf2);
            if (detectClauseSpeakerGender != null) {
                return detectClauseSpeakerGender;
            }
            if (hasSpeechVerb(lastSentenceOf) || containsReceiveVerb(lastSentenceOf)) {
                String[] split = lastSentenceOf.split("[,;]");
                for (int length = split.length - 1; length >= 0; length--) {
                    String detectClauseSpeakerGender2 = detectClauseSpeakerGender(split[length].trim());
                    if (detectClauseSpeakerGender2 != null) {
                        return detectClauseSpeakerGender2;
                    }
                }
            }
        }
        return null;
    }

    private boolean hasDirectIntroSpeechVerb(String str) {
        if (str != null && str.length() <= 90) {
            Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
            while (matcher.find()) {
                String group = matcher.group();
                if ("говорю".equals(group) || "говорит".equals(group) || "сказал".equals(group) || "сказала".equals(group) || "спросил".equals(group) || "спросила".equals(group) || "спрашиваю".equals(group) || "спрашивает".equals(group) || "ответил".equals(group) || "ответила".equals(group) || "произнёс".equals(group) || "произнес".equals(group) || "произнесла".equals(group) || "произношу".equals(group) || "вымолвил".equals(group) || "вымолвила".equals(group) || "вымолвить".equals(group) || "прошептал".equals(group) || "прошептала".equals(group) || "шепнул".equals(group) || "шепнула".equals(group) || "воскликнул".equals(group) || "воскликнула".equals(group) || "крикнул".equals(group) || "крикнула".equals(group) || "добавил".equals(group) || "добавила".equals(group) || "проговорил".equals(group) || "проговорила".equals(group)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String detectClauseSpeakerGender(String str) {
        if (str != null && !str.isEmpty()) {
            boolean hasFirstPersonReference = hasFirstPersonReference(str);
            String detectGender = detectGender(str, true);
            if (hasFirstPersonReference && this.firstPersonGender != null && lastIndexOfWord(str, "я") >= lastIndexOfThirdPersonSubject(str)) {
                return this.firstPersonGender;
            }
            if (detectGender != null) {
                return detectGender;
            }
            if (hasFirstPersonReference) {
                return this.firstPersonGender;
            }
        }
        return null;
    }

    private boolean looksLikeSpeechContinuation(String str) {
        if (str == null || str.length() < 8 || str.length() > 420 || !CONTINUATION_START_RE.matcher(str).find() || !SECOND_PERSON_WORD_RE.matcher(str).find()) {
            return false;
        }
        return (containsAnyWord(str, "он", "она", "они") && hasSpeechVerb(str)) ? false : true;
    }

    String detectSelfGenderInSpeech(String str) {
        if (str != null && !str.isEmpty()) {
            String lowerCase = str.toLowerCase(RU);
            int i = MY_WIFE_RE.matcher(lowerCase).find() ? 4 : 0;
            int i2 = MY_HUSBAND_RE.matcher(lowerCase).find() ? 4 : 0;
            if (MY_GIRLFRIEND_RE.matcher(lowerCase).find()) {
                i += 3;
            }
            if (MY_BOYFRIEND_RE.matcher(lowerCase).find()) {
                i2 += 3;
            }
            for (String str2 : str.split("[.!?;:,\\u2014\\u2013]")) {
                String detectFirstPersonGenderInClause = detectFirstPersonGenderInClause(str2);
                if (ROLE_FEMALE.equals(detectFirstPersonGenderInClause)) {
                    i2 += 3;
                } else if (ROLE_MALE.equals(detectFirstPersonGenderInClause)) {
                    i += 3;
                }
            }
            if (i2 > i && i2 >= 3) {
                return ROLE_FEMALE;
            }
            if (i > i2 && i >= 3) {
                return ROLE_MALE;
            }
        }
        return null;
    }

    String detectAddresseeGenderInSpeech(String str) {
        boolean z;
        if (str == null || str.isEmpty()) {
            return null;
        }
        String lowerCase = str.toLowerCase(RU);
        int i = 3;
        boolean z2 = false;
        int i2 = YOUR_WIFE_RE.matcher(lowerCase).find() ? 3 : 0;
        int i3 = YOUR_HUSBAND_RE.matcher(lowerCase).find() ? 3 : 0;
        String[] split = str.split("[,!?;:\\u2014\\u2013\\.]");
        int length = split.length;
        int i4 = 0;
        while (i4 < length) {
            String trim = split[i4].trim();
            if (!trim.isEmpty()) {
                ArrayList arrayList = new ArrayList();
                ArrayList arrayList2 = new ArrayList();
                Matcher matcher = WORD_TOKEN.matcher(trim);
                while (matcher.find() && arrayList2.size() < 24) {
                    arrayList.add(matcher.group());
                    arrayList2.add(matcher.group().toLowerCase(RU));
                }
                if (!arrayList2.isEmpty()) {
                    if (arrayList2.size() <= i && !PREPOSITIONS.contains(arrayList2.get(z2 ? 1 : 0))) {
                        int i5 = z2 ? 1 : 0;
                        int i6 = i5;
                        int i7 = i6;
                        while (true) {
                            if (i5 >= arrayList2.size()) {
                                z = false;
                                break;
                            }
                            String str2 = (String) arrayList2.get(i5);
                            if (pastVerbGender(str2, z2) != null) {
                                z = true;
                                break;
                            }
                            if (isKnownFemaleVocative((String) arrayList.get(i5), str2)) {
                                i7 += 2;
                            } else if (isKnownMaleVocative((String) arrayList.get(i5), str2)) {
                                i6 += 2;
                            }
                            i5++;
                            z2 = false;
                        }
                        if (!z) {
                            if (i7 > i6) {
                                i3 += 3;
                            } else if (i6 > i7) {
                                i2 += 3;
                            }
                        }
                    }
                    for (int i8 = 0; i8 < arrayList2.size(); i8++) {
                        String str3 = (String) arrayList2.get(i8);
                        if ("ты".equals(str3)) {
                            String findAdjacentPredicateGender = findAdjacentPredicateGender(arrayList2, i8, true);
                            if (!ROLE_FEMALE.equals(findAdjacentPredicateGender)) {
                                if (!ROLE_MALE.equals(findAdjacentPredicateGender)) {
                                }
                                i2 += 2;
                            }
                            i3 += 2;
                        } else if ("вы".equals(str3)) {
                            String findPoliteVyGender = findPoliteVyGender(arrayList2, i8);
                            if (!ROLE_FEMALE.equals(findPoliteVyGender)) {
                                if (!ROLE_MALE.equals(findPoliteVyGender)) {
                                }
                                i2 += 2;
                            }
                            i3 += 2;
                        }
                    }
                    if (FEM_INSTR_PRED_RE.matcher(trim).find()) {
                        i3 += 2;
                    }
                }
            }
            i4++;
            i = 3;
            z2 = false;
        }
        if (i3 > i2 && i3 >= 2) {
            return ROLE_FEMALE;
        }
        if (i2 <= i3 || i2 < 2) {
            return null;
        }
        return ROLE_MALE;
    }

    private boolean isKnownFemaleVocative(String str, String str2) {
        if (FEMALE_NAMES.contains(str2) || ROLE_FEMALE.equals(this.learnedCharGenders.get(str2)) || isFemalePatronymic(str2)) {
            return true;
        }
        return (!FEMALE_PRONOUNS_NOUNS.contains(str2) || "она".equals(str2) || "та".equals(str2) || "эта".equals(str2) || "сама".equals(str2)) ? false : true;
    }

    private boolean isKnownMaleVocative(String str, String str2) {
        if (MALE_NAMES.contains(str2) || ROLE_MALE.equals(this.learnedCharGenders.get(str2)) || isMalePatronymic(str2)) {
            return true;
        }
        return (!MALE_PRONOUNS_NOUNS.contains(str2) || "он".equals(str2) || "тот".equals(str2) || "этот".equals(str2) || "сам".equals(str2) || "человек".equals(str2)) ? false : true;
    }

    private static String findPoliteVyGender(List<String> list, int i) {
        int i2;
        for (int i3 = 1; i3 <= 3 && (i2 = i + i3) < list.size(); i3++) {
            String str = list.get(i2);
            if (FEMALE_PREDICATES.contains(str)) {
                return ROLE_FEMALE;
            }
            if (MALE_PREDICATES.contains(str)) {
                return ROLE_MALE;
            }
            if (!INTERVENING_WORDS.contains(str)) {
                return null;
            }
        }
        return null;
    }

    private String detectFirstPersonGenderInText(String str) {
        if (str != null && !str.isEmpty()) {
            int i = 0;
            int i2 = 0;
            for (String str2 : str.split("[.!?;:,\\u2014\\u2013]")) {
                String detectFirstPersonGenderInClause = detectFirstPersonGenderInClause(str2);
                if (ROLE_FEMALE.equals(detectFirstPersonGenderInClause)) {
                    i++;
                } else if (ROLE_MALE.equals(detectFirstPersonGenderInClause)) {
                    i2++;
                }
            }
            if (i > i2) {
                return ROLE_FEMALE;
            }
            if (i2 > i) {
                return ROLE_MALE;
            }
        }
        return null;
    }

    private String detectFirstPersonGenderInClause(String str) {
        String findAdjacentPredicateGender;
        if (str != null && !str.isEmpty()) {
            ArrayList arrayList = new ArrayList();
            Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
            while (matcher.find() && arrayList.size() < 28) {
                arrayList.add(matcher.group());
            }
            for (int i = 0; i < arrayList.size(); i++) {
                if ("я".equals(arrayList.get(i)) && (findAdjacentPredicateGender = findAdjacentPredicateGender(arrayList, i, false)) != null) {
                    return findAdjacentPredicateGender;
                }
            }
        }
        return null;
    }

    /* JADX WARN: Code restructure failed: missing block: B:37:0x008f, code lost:
    
        r0 = 1;
     */
    /* JADX WARN: Code restructure failed: missing block: B:39:0x0091, code lost:
    
        if (r0 > 2) goto L92;
     */
    /* JADX WARN: Code restructure failed: missing block: B:40:0x0093, code lost:
    
        r1 = r11 - r0;
     */
    /* JADX WARN: Code restructure failed: missing block: B:41:0x0095, code lost:
    
        if (r1 >= 0) goto L48;
     */
    /* JADX WARN: Code restructure failed: missing block: B:42:0x0098, code lost:
    
        r1 = r10.get(r1);
     */
    /* JADX WARN: Code restructure failed: missing block: B:43:0x00a4, code lost:
    
        if (app.lista.reader.DialogueSegmenter.FEMALE_PREDICATES.contains(r1) == false) goto L51;
     */
    /* JADX WARN: Code restructure failed: missing block: B:45:0x00ad, code lost:
    
        if (app.lista.reader.DialogueSegmenter.MALE_PREDICATES.contains(r1) == false) goto L54;
     */
    /* JADX WARN: Code restructure failed: missing block: B:46:0x00b0, code lost:
    
        r8 = pastVerbGender(r1, true);
     */
    /* JADX WARN: Code restructure failed: missing block: B:47:0x00b4, code lost:
    
        if (r8 == null) goto L57;
     */
    /* JADX WARN: Code restructure failed: missing block: B:49:0x00bb, code lost:
    
        if ("была".equals(r1) != false) goto L96;
     */
    /* JADX WARN: Code restructure failed: missing block: B:51:0x00c1, code lost:
    
        if ("стала".equals(r1) == false) goto L62;
     */
    /* JADX WARN: Code restructure failed: missing block: B:53:0x00c8, code lost:
    
        if ("был".equals(r1) != false) goto L89;
     */
    /* JADX WARN: Code restructure failed: missing block: B:55:0x00ce, code lost:
    
        if ("стал".equals(r1) == false) goto L67;
     */
    /* JADX WARN: Code restructure failed: missing block: B:57:0x00d7, code lost:
    
        if (app.lista.reader.DialogueSegmenter.INTERVENING_WORDS.contains(r1) != false) goto L70;
     */
    /* JADX WARN: Code restructure failed: missing block: B:58:0x00da, code lost:
    
        r0 = r0 + 1;
     */
    /* JADX WARN: Code restructure failed: missing block: B:60:?, code lost:
    
        return null;
     */
    /* JADX WARN: Code restructure failed: missing block: B:62:0x00dd, code lost:
    
        return app.lista.reader.DialogueSegmenter.ROLE_MALE;
     */
    /* JADX WARN: Code restructure failed: missing block: B:65:0x00de, code lost:
    
        return app.lista.reader.DialogueSegmenter.ROLE_FEMALE;
     */
    /* JADX WARN: Code restructure failed: missing block: B:68:0x00b6, code lost:
    
        return r8;
     */
    /* JADX WARN: Code restructure failed: missing block: B:70:0x00af, code lost:
    
        return app.lista.reader.DialogueSegmenter.ROLE_MALE;
     */
    /* JADX WARN: Code restructure failed: missing block: B:72:0x00a6, code lost:
    
        return app.lista.reader.DialogueSegmenter.ROLE_FEMALE;
     */
    /* JADX WARN: Code restructure failed: missing block: B:74:?, code lost:
    
        return null;
     */
    /* JADX WARN: Code restructure failed: missing block: B:76:0x00df, code lost:
    
        return null;
     */
    /* JADX WARN: Code restructure failed: missing block: B:78:0x008d, code lost:
    
        return app.lista.reader.DialogueSegmenter.ROLE_MALE;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    private static String findAdjacentPredicateGender(List<String> list, int i, boolean z) {
        int i2;
        int i3;
        int i4 = 1;
        while (true) {
            if (i4 > 4 || (i2 = i + i4) >= list.size()) {
                break;
            }
            String str = list.get(i2);
            if (FEMALE_PREDICATES.contains(str)) {
                return ROLE_FEMALE;
            }
            if (MALE_PREDICATES.contains(str)) {
                return ROLE_MALE;
            }
            String pastVerbGender = pastVerbGender(str, true);
            if (pastVerbGender != null) {
                return pastVerbGender;
            }
            if ("была".equals(str) || "стала".equals(str)) {
                break;
            }
            if ("был".equals(str) || "стал".equals(str)) {
                break;
            }
            if (INTERVENING_WORDS.contains(str)) {
                i4++;
            } else if (PREPOSITIONS.contains(str) && (i3 = i2 + 2) < list.size()) {
                for (i3 = i2 + 2; i3 <= Math.min(list.size() - 1, i2 + 3); i3++) {
                    String pastVerbGender2 = pastVerbGender(list.get(i3), true);
                    if (pastVerbGender2 != null) {
                        return pastVerbGender2;
                    }
                }
            }
        }
        return ROLE_FEMALE;
    }

    private static String extractPrimaryAttributionClause(String str) {
        int i;
        if (str == null || str.isEmpty()) {
            return "";
        }
        int i2 = -1;
        int i3 = 0;
        while (true) {
            if (i3 >= str.length()) {
                break;
            }
            char charAt = str.charAt(i3);
            if ((charAt == '.' || charAt == '!' || charAt == '?') && (i = i3 + 1) < str.length() && Character.isWhitespace(str.charAt(i))) {
                i2 = i3;
                break;
            }
            i3++;
        }
        if (i2 > 2) {
            str = str.substring(0, i2);
        }
        String trim = str.trim();
        int indexOf = trim.indexOf(44);
        if (indexOf > 2) {
            String trim2 = trim.substring(0, indexOf).trim();
            Matcher matcher = WORD_TOKEN.matcher(trim.substring(indexOf + 1).trim().toLowerCase(RU));
            if (matcher.find()) {
                String group = matcher.group();
                if ((CLAUSE_BREAK_WORDS.contains(group) || group.endsWith("я") || group.endsWith("ясь") || group.endsWith("в") || group.endsWith("вшись")) && trim2.length() >= 4) {
                    return trim2;
                }
            }
        }
        return trim;
    }

    private String resolveUnattributedRole(String str) {
        String str2;
        int i = this.seenFemaleAge;
        if ((i <= 8 && this.seenMaleAge <= 8) && (str2 = this.lastSpeakerGender) != null) {
            return opposite(str2);
        }
        String str3 = this.lastSpeakerGender;
        return str3 != null ? str3 : (i > 4 || this.seenMaleAge <= 4) ? ((this.seenMaleAge > 4 || i <= 4) && !ROLE_MALE.equals(str)) ? ROLE_FEMALE : ROLE_MALE : ROLE_FEMALE;
    }

    private void recordSpeaker(String str) {
        if (ROLE_FEMALE.equals(str)) {
            this.lastSpeakerGender = ROLE_FEMALE;
            this.seenFemaleAge = 0;
        } else if (ROLE_MALE.equals(str)) {
            this.lastSpeakerGender = ROLE_MALE;
            this.seenMaleAge = 0;
        }
    }

    private boolean looksLikeAttribution(String str) {
        if (str.isEmpty()) {
            return false;
        }
        char firstLetter = firstLetter(str);
        if (firstLetter != 0 && Character.isLowerCase(firstLetter)) {
            if (hasSpeechVerb(str)) {
                return true;
            }
            if (detectGender(extractPrimaryAttributionClause(str), true) != null && str.length() < 120) {
                return true;
            }
        }
        return hasSpeechVerb(str);
    }

    private static boolean hasSpeechVerb(String str) {
        if (str != null && !str.isEmpty()) {
            Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
            int i = 0;
            while (matcher.find() && i < 14) {
                String group = matcher.group();
                i++;
                if (!FEMALE_VERBS.contains(group) && !MALE_VERBS.contains(group) && !FIRST_PERSON_PRESENT_SPEECH.contains(group)) {
                    Iterator<String> it = SPEECH_VERB_STEMS.iterator();
                    while (it.hasNext()) {
                        if (group.contains(it.next())) {
                        }
                    }
                }
                return true;
            }
        }
        return false;
    }

    private static boolean containsReceiveVerb(String str) {
        if (str != null && !str.isEmpty()) {
            Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
            while (matcher.find()) {
                if (RECEIVE_VERBS.contains(matcher.group())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasFirstPersonReference(String str) {
        if (str != null && !str.isEmpty()) {
            Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
            while (matcher.find()) {
                String group = matcher.group();
                if ("я".equals(group) || FIRST_PERSON_PRESENT_SPEECH.contains(group)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean mentionsGender(String str, String str2) {
        if (str != null && !str.isEmpty()) {
            Matcher matcher = WORD_TOKEN.matcher(str);
            int i = 0;
            while (matcher.find() && i < 60) {
                String lowerCase = matcher.group().toLowerCase(RU);
                i++;
                if (ROLE_FEMALE.equals(str2)) {
                    if ("она".equals(lowerCase) || "её".equals(lowerCase) || "ее".equals(lowerCase) || "ей".equals(lowerCase) || "неё".equals(lowerCase) || FEMALE_NAMES.contains(lowerCase) || isFemalePatronymic(lowerCase) || ROLE_FEMALE.equals(this.learnedCharGenders.get(lowerCase)) || FEMALE_PRONOUNS_NOUNS.contains(lowerCase) || FEMALE_VERBS.contains(lowerCase) || isGenitiveFemaleName(lowerCase)) {
                        return true;
                    }
                } else if ("он".equals(lowerCase) || "ему".equals(lowerCase) || "него".equals(lowerCase) || MALE_NAMES.contains(lowerCase) || isMalePatronymic(lowerCase) || ROLE_MALE.equals(this.learnedCharGenders.get(lowerCase)) || MALE_PRONOUNS_NOUNS.contains(lowerCase) || MALE_VERBS.contains(lowerCase)) {
                    return true;
                }
            }
        }
        return false;
    }

    String detectGender(String str, boolean z) {
        if (str != null && !str.isEmpty()) {
            Matcher matcher = WORD_TOKEN.matcher(str);
            int i = z ? 14 : 32;
            int i2 = 0;
            int i3 = 0;
            int i4 = 0;
            loop0: while (true) {
                int i5 = 0;
                while (matcher.find() && i2 < i) {
                    String group = matcher.group();
                    String lowerCase = group.toLowerCase(RU);
                    int i6 = (!z || i2 >= 4) ? 1 : 3;
                    i2++;
                    if (PREPOSITIONS.contains(lowerCase)) {
                        i5 = 2;
                    } else if (FEMALE_VERBS.contains(lowerCase)) {
                        i3 += i6 * 3;
                    } else if (MALE_VERBS.contains(lowerCase)) {
                        i4 += i6 * 3;
                    } else if (!z || i5 <= 0) {
                        if (!FEMALE_NAMES.contains(lowerCase) && !isFemalePatronymic(lowerCase) && !ROLE_FEMALE.equals(this.learnedCharGenders.get(lowerCase))) {
                            if (!MALE_NAMES.contains(lowerCase) && !isMalePatronymic(lowerCase) && !ROLE_MALE.equals(this.learnedCharGenders.get(lowerCase))) {
                                if (!FEMALE_PRONOUNS_NOUNS.contains(lowerCase)) {
                                    if (MALE_PRONOUNS_NOUNS.contains(lowerCase)) {
                                        i4 += (!"человек".equals(lowerCase) || z) ? i6 * 2 : 1;
                                    } else {
                                        if (!isCapitalizedFemaleSurname(group, lowerCase, i2 == 1)) {
                                            if (!isCapitalizedMaleSurname(group, lowerCase, i2 == 1)) {
                                                String pastVerbGender = pastVerbGender(lowerCase, z);
                                                if (ROLE_FEMALE.equals(pastVerbGender)) {
                                                    i3 += i6;
                                                } else if (ROLE_MALE.equals(pastVerbGender)) {
                                                    i4 += i6;
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            i6 *= 2;
                            i4 += i6;
                        }
                        i6 *= 2;
                        i3 += i6;
                    } else {
                        i5--;
                    }
                }
                break;
            }
            if (i3 == 0 && i4 == 0) {
                return null;
            }
            if (z) {
                if (i3 > i4) {
                    return ROLE_FEMALE;
                }
                if (i4 > i3) {
                    return ROLE_MALE;
                }
                return null;
            }
            if (i3 >= i4 + 2) {
                return ROLE_FEMALE;
            }
            if (i4 >= i3 + 2) {
                return ROLE_MALE;
            }
        }
        return null;
    }

    static String detectGenderStatic(String str, boolean z) {
        return new DialogueSegmenter().detectGender(str, z);
    }

    private static String pastVerbGender(String str, boolean z) {
        if (str != null && str.length() >= 3) {
            if (FEMALE_VERBS.contains(str)) {
                return ROLE_FEMALE;
            }
            if (MALE_VERBS.contains(str)) {
                return ROLE_MALE;
            }
            if (!SUFFIX_STOPWORDS.contains(str) && str.length() >= 5) {
                if (str.endsWith("лась") || str.endsWith("нулась") || str.endsWith("ала") || str.endsWith("ила") || str.endsWith("ела") || str.endsWith("ула") || str.endsWith("яла") || str.endsWith("ыла")) {
                    return ROLE_FEMALE;
                }
                if (str.endsWith("лся") || str.endsWith("нулся") || str.endsWith("нул") || (z && (str.endsWith("ал") || str.endsWith("ил") || str.endsWith("ел") || str.endsWith("ял") || str.endsWith("ыл")))) {
                    return ROLE_MALE;
                }
                return null;
            }
        }
        return null;
    }

    private static boolean isFemalePatronymic(String str) {
        return str.length() >= 7 && (str.endsWith("овна") || str.endsWith("евна") || str.endsWith("ична") || str.endsWith("инична"));
    }

    private static boolean isMalePatronymic(String str) {
        return str.length() >= 6 && (str.endsWith("ович") || str.endsWith("евич") || str.equals("ильич") || str.equals("кузьмич") || str.equals("фомич") || str.equals("саввич") || str.equals("никитич") || str.equals("лукич"));
    }

    private static boolean isCapitalizedFemaleSurname(String str, String str2, boolean z) {
        if (z || str.length() < 6 || !Character.isUpperCase(str.charAt(0)) || Character.isUpperCase(str.charAt(1)) || NON_NAME_WORDS.contains(str2) || SUFFIX_STOPWORDS.contains(str2)) {
            return false;
        }
        return str2.endsWith("ова") || str2.endsWith("ева") || str2.endsWith("ёва") || str2.endsWith("ская") || str2.endsWith("цкая") || str2.endsWith("ина");
    }

    private static boolean isCapitalizedMaleSurname(String str, String str2, boolean z) {
        if (z || str.length() < 6 || !Character.isUpperCase(str.charAt(0)) || Character.isUpperCase(str.charAt(1)) || NON_NAME_WORDS.contains(str2) || SUFFIX_STOPWORDS.contains(str2)) {
            return false;
        }
        return str2.endsWith("ский") || str2.endsWith("цкий") || str2.endsWith("нков") || str2.endsWith("оков");
    }

    private static String detectVoiceAdjectiveGender(String str) {
        Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
        while (matcher.find()) {
            String group = matcher.group();
            if (FEMALE_VOICE_ADJ.contains(group)) {
                return ROLE_FEMALE;
            }
            if (MALE_VOICE_ADJ.contains(group)) {
                return ROLE_MALE;
            }
        }
        return null;
    }

    private String detectGenitiveSourceGender(String str) {
        String lowerCase = str.toLowerCase(RU);
        ArrayList arrayList = new ArrayList();
        Matcher matcher = WORD_TOKEN.matcher(lowerCase);
        while (matcher.find()) {
            arrayList.add(matcher.group());
        }
        for (int i = 0; i < arrayList.size() - 1; i++) {
            String str2 = (String) arrayList.get(i);
            if ("от".equals(str2) || "голос".equals(str2) || "голосок".equals(str2) || "шёпот".equals(str2) || "шепот".equals(str2) || "крик".equals(str2) || "письмо".equals(str2) || "записка".equals(str2) || "записку".equals(str2) || "записочку".equals(str2)) {
                String str3 = (String) arrayList.get(i + 1);
                if (isGenitiveFemaleName(str3) || "мамы".equals(str3) || "матери".equals(str3) || "сестры".equals(str3) || "жены".equals(str3) || "дочери".equals(str3) || "подруги".equals(str3) || "девушки".equals(str3) || "женщины".equals(str3) || "бабушки".equals(str3) || "тёти".equals(str3) || "тети".equals(str3) || "невесты".equals(str3)) {
                    return ROLE_FEMALE;
                }
                if (isGenitiveMaleName(str3) || "отца".equals(str3) || "папы".equals(str3) || "брата".equals(str3) || "мужа".equals(str3) || "сына".equals(str3) || "друга".equals(str3) || "парня".equals(str3) || "мужчины".equals(str3) || "деда".equals(str3) || "дедушки".equals(str3) || "дяди".equals(str3) || "жениха".equals(str3)) {
                    return ROLE_MALE;
                }
            }
        }
        return null;
    }

    private boolean isGenitiveFemaleName(String str) {
        if (str.length() < 4) {
            return false;
        }
        if (str.endsWith("ы") || str.endsWith("и")) {
            String str2 = str.substring(0, str.length() - 1) + "а";
            String str3 = str.substring(0, str.length() - 1) + "я";
            Set<String> set = FEMALE_NAMES;
            if (set.contains(str2) || set.contains(str3) || ROLE_FEMALE.equals(this.learnedCharGenders.get(str2)) || ROLE_FEMALE.equals(this.learnedCharGenders.get(str3)) || isFemalePatronymic(str2)) {
                return true;
            }
        }
        return false;
    }

    private boolean isGenitiveMaleName(String str) {
        if (str.length() < 4) {
            return false;
        }
        if (str.endsWith("а") || str.endsWith("я")) {
            String substring = str.substring(0, str.length() - 1);
            String str2 = substring + "й";
            Set<String> set = MALE_NAMES;
            if (set.contains(substring) || set.contains(str2) || ROLE_MALE.equals(this.learnedCharGenders.get(substring)) || ROLE_MALE.equals(this.learnedCharGenders.get(str2)) || isMalePatronymic(substring)) {
                return true;
            }
        }
        return false;
    }

    private static String opposite(String str) {
        return ROLE_FEMALE.equals(str) ? ROLE_MALE : ROLE_FEMALE;
    }

    private static void replaceSpeechRole(List<Segment> list, String str) {
        for (int i = 0; i < list.size(); i++) {
            Segment segment = list.get(i);
            if (!ROLE_NARRATOR.equals(segment.role)) {
                list.set(i, new Segment(segment.text, str, segment.pitchMul, segment.rateMul));
            }
        }
    }

    private static boolean containsStandaloneWord(String str, String str2) {
        if (str != null && !str.isEmpty()) {
            Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
            while (matcher.find()) {
                if (str2.equals(matcher.group())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsAnyWord(String str, String... strArr) {
        if (str != null && !str.isEmpty()) {
            Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
            while (matcher.find()) {
                String group = matcher.group();
                for (String str2 : strArr) {
                    if (str2.equals(group)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static int lastIndexOfWord(String str, String str2) {
        Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
        int i = -1;
        while (matcher.find()) {
            if (str2.equals(matcher.group())) {
                i = matcher.start();
            }
        }
        return i;
    }

    private int lastIndexOfThirdPersonSubject(String str) {
        Matcher matcher = WORD_TOKEN.matcher(str.toLowerCase(RU));
        int i = -1;
        String str2 = "";
        while (matcher.find()) {
            String group = matcher.group();
            if (!PREPOSITIONS.contains(str2) && ("он".equals(group) || "она".equals(group) || FEMALE_NAMES.contains(group) || MALE_NAMES.contains(group) || this.learnedCharGenders.containsKey(group) || isFemalePatronymic(group) || isMalePatronymic(group))) {
                i = matcher.start();
            }
            str2 = group;
        }
        return i;
    }

    /* JADX DEBUG: Move duplicate insns, count: 1 to block B:9:0x0016 */
    private static String lastSentenceOf(String str) {
        int i;
        if (str == null) {
            return "";
        }
        String trim = str.trim();
        if (trim.isEmpty()) {
            return "";
        }
        int length = trim.length();
        while (true) {
            length--;
            if (length <= 0 || (trim.charAt(length) != ':' && trim.charAt(length) != '.' && trim.charAt(length) != '!' && trim.charAt(length) != '?')) {
                break;
            }
        }
        while (length >= 0) {
            char charAt = trim.charAt(length);
            if ((charAt == '.' || charAt == '!' || charAt == '?') && (i = length + 1) < trim.length() && Character.isWhitespace(trim.charAt(i))) {
                return trim.substring(i).trim();
            }
            length--;
        }
        return trim;
    }

    private static String lastClauseOf(String str) {
        int i;
        if (str == null) {
            return "";
        }
        String trim = str.trim();
        int max = Math.max(trim.lastIndexOf(59), trim.lastIndexOf(8212));
        if (max >= 0 && (i = max + 1) < trim.length()) {
            String trim2 = trim.substring(i).trim();
            if (trim2.length() >= 8) {
                return trim2;
            }
        }
        return trim;
    }

    private static boolean hasColonShortlyBefore(String str, int i) {
        for (int i2 = i - 1; i2 >= Math.max(0, i - 5); i2--) {
            char charAt = str.charAt(i2);
            if (charAt == ':') {
                return true;
            }
            if (!Character.isWhitespace(charAt)) {
                return false;
            }
        }
        return false;
    }

    private static boolean isOnomatopoeia(String str) {
        String replaceAll = str.toLowerCase(RU).replaceAll("[^\\p{L}]", "");
        if (replaceAll.length() < 3) {
            return true;
        }
        HashSet hashSet = new HashSet();
        for (int i = 0; i < replaceAll.length(); i++) {
            hashSet.add(Character.valueOf(replaceAll.charAt(i)));
        }
        return hashSet.size() <= 2;
    }

    private static float[] prosodyForSpeech(String str, String str2) {
        float f;
        float f2;
        float f3;
        Matcher matcher = WORD_TOKEN.matcher(str2 == null ? "" : str2.toLowerCase(RU));
        while (true) {
            f = 1.04f;
            if (!matcher.find()) {
                f2 = 1.0f;
                f3 = 1.0f;
                break;
            }
            String group = matcher.group();
            if (WHISPER_WORDS.contains(group)) {
                f2 = 0.93f;
                f3 = 0.97f;
                break;
            }
            if (SHOUT_WORDS.contains(group)) {
                f3 = 1.05f;
                f2 = 1.04f;
                break;
            }
        }
        String trim = str.trim();
        if (f3 == 1.0f) {
            if (trim.endsWith("!")) {
                f2 = Math.max(f2, 1.02f);
            } else if (trim.endsWith("?")) {
                f = 1.03f;
            }
            return new float[]{f, f2};
        }
        f = f3;
        return new float[]{f, f2};
    }

    private static boolean endsWithSpeechPunct(String str) {
        if (str == null || str.isEmpty()) {
            return false;
        }
        char charAt = str.charAt(str.length() - 1);
        return charAt == ',' || charAt == '.' || charAt == '!' || charAt == '?' || charAt == ':' || charAt == ';';
    }

    private static char firstLetter(String str) {
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (Character.isLetter(charAt)) {
                return charAt;
            }
        }
        return (char) 0;
    }

    private static void appendChunked(List<Segment> list, List<Segment> list2, int i) {
        if (list2 == null) {
            return;
        }
        for (Segment segment : list2) {
            for (String str : splitSentences(segment.text, i)) {
                if (isSpeakable(str)) {
                    list.add(new Segment(str, segment.role, segment.pitchMul, segment.rateMul));
                }
            }
        }
    }

    public static List<String> splitSentences(String str, int i) {
        ArrayList arrayList = new ArrayList();
        String trim = str == null ? "" : str.trim();
        if (trim.isEmpty()) {
            return arrayList;
        }
        if (i <= 0 || trim.length() <= i) {
            arrayList.add(trim);
            return arrayList;
        }
        int i2 = 0;
        int length = trim.length();
        while (true) {
            if (i2 >= length) {
                break;
            }
            while (i2 < length && Character.isWhitespace(trim.charAt(i2))) {
                i2++;
            }
            if (i2 >= length) {
                break;
            }
            if (length - i2 <= i) {
                String trim2 = trim.substring(i2).trim();
                if (!trim2.isEmpty()) {
                    arrayList.add(trim2);
                }
            } else {
                int i3 = i2 + i;
                int i4 = i3;
                while (true) {
                    if (i4 <= (i / 4) + i2) {
                        i4 = -1;
                        break;
                    }
                    char charAt = trim.charAt(i4 - 1);
                    if ((charAt == '.' || charAt == '!' || charAt == '?') && (i4 >= length || Character.isWhitespace(trim.charAt(i4)))) {
                        break;
                    }
                    i4--;
                }
                if (i4 < 0) {
                    for (int i5 = i3; i5 > (i / 3) + i2; i5--) {
                        char charAt2 = trim.charAt(i5 - 1);
                        if ((charAt2 == ';' || charAt2 == ':' || charAt2 == ',' || charAt2 == 8212) && (i5 >= length || Character.isWhitespace(trim.charAt(i5)))) {
                            i4 = i5;
                            break;
                        }
                    }
                }
                if (i4 < 0) {
                    int i6 = i3;
                    while (true) {
                        if (i6 <= i2 + 20) {
                            break;
                        }
                        if (Character.isWhitespace(trim.charAt(i6))) {
                            i4 = i6;
                            break;
                        }
                        i6--;
                    }
                }
                if (i4 >= 0) {
                    i3 = i4;
                }
                String trim3 = trim.substring(i2, i3).trim();
                if (!trim3.isEmpty()) {
                    arrayList.add(trim3);
                }
                i2 = i3;
            }
        }
        return arrayList;
    }
}
