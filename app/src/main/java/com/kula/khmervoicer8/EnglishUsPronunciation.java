package com.kula.khmervoicer8;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline American-English pronunciation preparation for the single KHM R8
 * service. Known words use a reviewed pronunciation lexicon; other words use
 * grapheme-to-sound rules instead of spelling every letter as a letter name.
 *
 * Output is a Khmer-script pronunciation approximation because the KHM R8
 * acoustic model is Khmer. This is not a replacement TTS engine and it does
 * not modify Khmer-script spans.
 */
final class EnglishUsPronunciation {
    private static final Pattern LATIN_WORD =
            Pattern.compile("[A-Za-z]+(?:['’][A-Za-z]+)?");
    private static final Pattern ALL_CAPS = Pattern.compile("[A-Z]{2,8}");
    private static final java.util.Set<String> INITIALISMS = new java.util.HashSet<>(java.util.Arrays.asList(
            "ABC", "AI", "API", "CPU", "DVD", "FAQ", "GPS", "HTML", "HTTP", "ID", "IP", "PDF", "RAM", "SIM",
            "SMS", "SSD", "TV", "USB", "USA", "URL", "VIP", "VPN", "WWW", "WiFi".toUpperCase(Locale.US)
    ));

    private static final Map<String, String> WORDS = new HashMap<>();
    private static final String[] LETTER_NAMES = {
        "អេ", "ប៊ី", "ស៊ី", "ឌី", "អ៊ី", "អេហ្វ", "ជី", "អេច", "អាយ",
        "ជេ", "ខេ", "អែល", "អែម", "អិន", "អូ", "ភី", "ឃ្យូ", "អារ",
        "អេស", "ធី", "យូ", "វី", "ដាប់បលយូ", "អិច", "វ៉ាយ", "ហ្ស៊ី"
    };

    static {
        // Function words and common conversational vocabulary.
        add("a","អៈ"); add("an","អែន"); add("the","ដឹ"); add("and","អែន");
        add("or","អ័រ"); add("but","បាត់"); add("if","អ៊ីហ្វ"); add("is","អ៊ីស");
        add("are","អារ"); add("was","វ៉ាស់"); add("were","វើរ"); add("be","ប៊ី");
        add("been","ប៊ីន"); add("being","ប៊ីអ៊ីង"); add("am","អែម");
        add("i","អាយ"); add("you","យូ"); add("he","ហ៊ី"); add("she","ស៊ី");
        add("we","វី"); add("they","ដេ"); add("it","អ៊ីត"); add("this","ដីស");
        add("that","ដែត"); add("these","ឌីស"); add("those","ដោស");
        add("my","ម៉ាយ"); add("your","យ័រ"); add("his","ហ៊ីស"); add("her","ហើរ");
        add("our","អៅអ័រ"); add("their","ដែរ"); add("me","មី"); add("him","ហ៊ីម");
        add("them","ដែម"); add("who","ហ៊ូ"); add("what","វ៉ាត់"); add("when","វេន");
        add("where","វែរ"); add("why","វ៉ាយ"); add("how","ហៅ"); add("which","វិច");
        add("with","វីដ"); add("from","ហ្វ្រម"); add("for","ហ្វ័រ"); add("of","អឹវ");
        add("to","ធូ"); add("in","អ៊ីន"); add("on","អន"); add("at","អែត");
        add("by","បាយ"); add("as","អែស"); add("not","ណត"); add("no","ណូ");
        add("yes","យេស"); add("do","ឌូ"); add("does","ដឹស"); add("did","ឌីដ");
        add("have","ហែវ"); add("has","ហែស"); add("had","ហែដ"); add("can","ខែន");
        add("could","ខុដ"); add("will","វីល"); add("would","វុដ"); add("should","ស៊ុដ");
        add("please","ផ្លីស"); add("thank","ថែង"); add("thanks","ថែងស");
        add("hello","ហេឡូ"); add("hi","ហាយ"); add("hey","ហេ"); add("good","ហ្គុដ");
        add("morning","ម៉រនីង"); add("afternoon","អែហ្វធើរនូន");
        add("evening","អ៊ីវនីង"); add("night","ណៃត"); add("day","ដេ");
        add("today","ធូដេ"); add("tomorrow","ធូម៉រោ"); add("yesterday","យេស្ទើរដេ");
        add("name","ណេម"); add("myself","ម៉ាយសែលហ្វ"); add("friend","ហ្វ្រេនដ");
        add("family","ហ្វែមីលី"); add("people","ពីផុល"); add("person","ពើរសិន");
        add("love","ឡាវ"); add("like","ឡៃក"); add("want","វ៉ានត"); add("need","នីដ");
        add("know","ណូ"); add("think","ថ៊ីងខ"); add("see","ស៊ី"); add("look","លុក");
        add("read","រីដ"); add("write","រ៉ៃត"); add("speak","ស្ពីក");
        add("listen","លីសិន"); add("understand","អាន់ដើរស្តែនដ");
        add("work","វើក"); add("play","ផ្លេ"); add("start","ស្តាត");
        add("stop","ស្តប"); add("open","អូផិន"); add("close","ខ្លោស");
        add("help","ហែលផ"); add("test","ថេស្ត"); add("voice","វយស");
        add("word","វើដ"); add("words","វើដស"); add("letter","ឡេធើរ");
        add("english","អ៊ីងលីស"); add("american","អាមេរីខិន");
        add("america","អាមេរីខា"); add("computer","ខំភ្យូធើរ");
        add("phone","ហ្វូន"); add("android","អែនដ្រយដ"); add("google","ហ្គូហ្គល");
        add("samsung","សែមសាំង"); add("galaxy","ហ្គែឡាក់ស៊ី");
        add("screen","ស្គ្រីន"); add("reader","រីដើរ"); add("talkback","ថកបែក");
        add("language","ឡែងហ្គ្វិច"); add("dictionary","ឌិកសិនេរី");
        add("pronunciation","ប្រណាន់ស៊ីអេសិន"); add("beautiful","ប្យូធីហ្វុល");
        add("because","ប៊ីខស"); add("people","ពីផុល"); add("every","អេវរី");
        add("very","វេរី"); add("really","រីអាលី"); add("world","វើលដ");
        add("hello","ហេឡូ"); add("okay","អូខេ"); add("ok","អូខេ");
        add("one","វ៉ាន់"); add("two","ធូ"); add("three","ថ្រី");
        add("four","ហ្វ័រ"); add("five","ហ្វៃវ"); add("six","ស៊ីកស");
        add("seven","សេវិន"); add("eight","អេត"); add("nine","ណាញន");
        add("ten","ថេន"); add("hundred","ហាន់ដ្រិដ"); add("thousand","ថៅសិនដ");
        add("percent","ពើរសេនត"); add("email","អ៊ីមែល"); add("website","វេបសាយត");
        add("internet","អ៊ីនធើរណេត"); add("wifi","វ៉ាយហ្វាយ");
        add("cpu","ស៊ី ភី យូ"); add("ram","រែម"); add("usb","យូ អេស ប៊ី");
        add("api","អេ ភី អាយ"); add("app","អែប"); add("application","អែផ្លីខេសិន");
        add("about","អឹបៅត");
        add("above","អឹបាវ");
        add("across","អឹខ្រស");
        add("after","អែហ្វធើរ");
        add("again","អឹហ្គេន");
        add("against","អឹហ្គេនស្ត");
        add("almost","អលម៉ូស្ត");
        add("also","អលសូ");
        add("always","អលវ៉េយស");
        add("another","អឹណាដើរ");
        add("any","អេនី");
        add("anything","អេនីថីង");
        add("around","អឹរ៉ៅនដ");
        add("away","អឹវេ");
        add("back","បែក");
        add("before","ប៊ីហ្វ័រ");
        add("behind","ប៊ីហាយនដ");
        add("between","ប៊ីធ្វីន");
        add("both","បោថ");
        add("bring","ប្រីង");
        add("build","ប៊ីលដ");
        add("business","ប៊ីហ្សនេស");
        add("change","ឆេនច");
        add("children","ឆិលដ្រេន");
        add("city","ស៊ីធី");
        add("come","ខាំ");
        add("different","ឌីហ្វឺរិនត");
        add("done","ដាន់");
        add("down","ដៅន");
        add("each","អ៊ីច");
        add("early","អើរលី");
        add("enough","អ៊ីណាហ្វ");
        add("even","អ៊ីវិន");
        add("ever","អេវើរ");
        add("everything","អេវរីថីង");
        add("example","អិហ្សែមផុល");
        add("first","ហ្វើស្ត");
        add("follow","ហ្វឡូ");
        add("found","ហ្វៅនដ");
        add("give","ហ្គីវ");
        add("going","ហ្គោអ៊ីង");
        add("great","ហ្គ្រេត");
        add("group","ហ្គ្រូប");
        add("having","ហែវីង");
        add("here","ហៀរ");
        add("high","ហាយ");
        add("important","អ៊ីមផរថិនត");
        add("into","អ៊ីនធូ");
        add("just","ចាស់");
        add("keep","ឃីប");
        add("kind","ខាយនដ");
        add("large","ឡាច");
        add("last","ឡែស្ត");
        add("later","ឡេធើរ");
        add("learn","ឡើន");
        add("leave","លីវ");
        add("left","ឡេហ្វត");
        add("life","ឡាយហ្វ");
        add("little","លីធុល");
        add("long","ឡង");
        add("made","ម៉េដ");
        add("make","មេក");
        add("many","ម៉េនី");
        add("might","ម៉ាយត");
        add("more","ម៉័រ");
        add("most","ម៉ូស្ត");
        add("much","ម៉ាច");
        add("must","ម៉ាស់ត");
        add("never","ណេវើរ");
        add("new","ញូ");
        add("next","ណិចស្ត");
        add("often","អហ្វិន");
        add("only","អូនលី");
        add("other","អាដើរ");
        add("over","អូវើរ");
        add("part","ផាត");
        add("place","ផ្លេស");
        add("point","ផយនត");
        add("possible","ផស៊ីបុល");
        add("put","ផុត");
        add("question","ឃ្វេសឆិន");
        add("right","រ៉ាយត");
        add("same","សេម");
        add("say","សេ");
        add("said","សេដ");
        add("show","សូ");
        add("since","ស៊ីនស");
        add("small","ស្មល");
        add("something","សាំថីង");
        add("sometimes","សាំថាយមស");
        add("still","ស្ទីល");
        add("such","សាច");
        add("sure","សួរ");
        add("take","ថេក");
        add("tell","ថែល");
        add("than","ដែន");
        add("then","ដេន");
        add("there","ដែរ");
        add("thing","ថីង");
        add("through","ថ្រូ");
        add("though","ដោ");
        add("thought","ថត");
        add("together","ធូហ្គេដើរ");
        add("too","ធូ");
        add("try","ត្រាយ");
        add("under","អាន់ដើរ");
        add("until","អាន់ធីល");
        add("use","យូស");
        add("used","យូស្ត");
        add("using","យូស៊ីង");
        add("usually","យូហ្សួលី");
        add("while","វ៉ាយល");
        add("without","វីដៅត");
        add("woman","វូមិន");
        add("women","វីមិន");
        add("young","យ៉ាង");
        add("couldn't","ខុដិនត");
        add("wouldn't","វុដិនត");
        add("shouldn't","ស៊ុដិនត");
        add("haven't","ហែវិនត");
        add("hasn't","ហែសិនត");
        add("wasn't","វ៉ាស់ិនត");
        add("weren't","វើរនត");
        add("they'll","ដេល");
        add("we'll","វីល");
        add("you'll","យូល");
        add("they'd","ដេដ");
        add("we'd","វីដ");
        add("yourself","យ័រសែលហ្វ");
        add("themselves","ដឹមសែលវស");
        add("microsoft","ម៉ៃក្រូសូហ្វត");
        add("screenshot","ស្គ្រីនសត");
        add("software","សូហ្វវែរ");
        add("hardware","ហាដវែរ");
        add("settings","សេតធីងស");
        add("keyboard","ឃីបត");
        add("display","ឌីសផ្លេ");
        add("update","អាប់ដេត");
        add("download","ដោនឡូដ");
        add("upload","អាប់ឡូដ");
        add("install","អ៊ីនស្តល");
        add("version","វើរហ្សិន");
        add("model","ម៉ដល");
        add("battery","បែធើរី");
        add("network","ណេតវើក");
        add("message","មេសិច");
        add("system","ស៊ីស្ទឹម");
        add("accessibility","អែខសេស៊ីប៊ីលីធី");
        add("screenreader","ស្គ្រីនរីដើរ");
        // Additional high-frequency American English words, reviewed as
        // whole-word entries so the Khmer acoustic model does not spell them
        // letter-by-letter or guess from irregular English spelling.
        add("welcome","វែលខឹម");
        add("worldwide","វើលដវ៉ាយដ");
        add("welcome back","វែលខឹម បែក");
        add("name","ណេម");
        add("please","ផ្លីស");
        add("sorry","សារី");
        add("excuse","អិចស្គ្យូស");
        add("excuse me","អិចស្គ្យូស មី");
        add("welcome","វែលខឹម");
        add("new","ញូ");
        add("old","អូលដ");
        add("long","ឡង");
        add("short","សរត");
        add("fast","ហ្វែស្ត");
        add("slow","ស្លោ");
        add("correct","ខឺរ៉ិចត");
        add("incorrect","អ៊ីនខឺរ៉ិចត");
        add("clear","ខ្លៀរ");
        add("clearly","ខ្លៀរលី");
        add("sound","សៅនដ");
        add("sounds","សៅនដស");
        add("pronounce","ប្រណៅនស");
        add("pronounced","ប្រណៅនស្ត");
        add("speech","ស្ពីច");
        add("text","ថិចស្ត");
        add("sentence","សេនធិនស");
        add("sentences","សេនធិនស៊ីស");
        add("number","ណាំបើរ");
        add("numbers","ណាំបើរស");
        add("letter","ឡេធើរ");
        add("letters","ឡេធើរស");
        add("capital","ខែពីថល");
        add("lowercase","ឡោអើរខេស");
        add("uppercase","អាប់អើរខេស");
        add("menu","មេនយូ");
        add("select","ស៊ីឡិចត");
        add("selected","ស៊ីឡិចធីដ");
        add("selection","ស៊ីឡិចសិន");
        add("available","អឹវេឡឹបុល");
        add("unavailable","អាន់អឹវេឡឹបុល");
        add("language","ឡែងហ្គ្វិច");
        add("languages","ឡែងហ្គ្វិចស");
        add("khmer","ខ្មែរ");
        add("cambodia","ខេមបូឌា");
        add("cambodian","ខេមបូឌាន");
        add("russian","រ៉ាស្សិន");
        add("russia","រ៉ាស្សា");
        add("english","អ៊ីងលីស");
        add("american","អាមេរីខិន");
        add("pronunciation","ប្រណាន់ស៊ីអេសិន");
        add("vowel","វ៉ៅអែល");
        add("vowels","វ៉ៅអែលស");
        add("consonant","ខនសឹណិនត");
        add("consonants","ខនសឹណិនតស");
        add("grammar","ហ្គ្រែមើរ");
        add("dictionary","ឌិកសិនេរី");
        add("settings","សេតធីងស");
        add("preferred","ប្រីហ្វើរដ");
        add("engine","អែនជិន");
        add("system","ស៊ីស្ទឹម");
        add("voice","វយស");
        add("voices","វយស៊ីស");
        add("rate","រេត");
        add("pitch","ភិច");
        add("speed","ស្ពីដ");
        add("download","ដោនឡូដ");
        add("install","អ៊ីនស្តល");
        add("installed","អ៊ីនស្តលដ");
        add("update","អាប់ដេត");
        add("updated","អាប់ដេធីដ");
        add("compatible","ខឹមផែធីបុល");
        add("compatibility","ខឹមផែធីប៊ីលីធី");
        add("latest","ឡេធីស្ត");
        add("version","វើរហ្សិន");
        add("device","ឌីវ៉ាយស");
        add("phone","ហ្វូន");
        add("screen","ស្គ្រីន");
        add("reader","រីដើរ");
        add("accessibility","អែខសេស៊ីប៊ីលីធី");
        add("talkback","ថកបែក");
        add("application","អែផ្លីខេសិន");
        add("program","ប្រូហ្គ្រែម");
        add("problem","ប្រប្លឹម");
        add("problems","ប្រប្លឹមស");
        add("issue","អ៊ីស្យូ");
        add("error","អេរើរ");
        add("warning","វ៉រនីង");
        add("message","មេសិច");
        add("information","អ៊ីនហ្វរមេសិន");
        add("continue","ខឹនធីនយូ");
        add("cancel","ខែនសល");
        add("confirm","ខឹនហ្វើម");
        add("finish","ហ្វីនីស");
        add("finished","ហ្វីនីស្ត");
        add("ready","រេឌី");
        add("working","វើគីង");
        add("testing","ថេស្ទីង");
        add("example","អិហ្សែមផុល");
        add("again","អឹហ្គេន");
        add("repeat","រីភីត");
        add("repeatable","រីភីធឹបុល");
        add("always","អលវ៉េយស");
        add("sometimes","សាំថាយមស");
        add("never","ណេវើរ");
        add("every","អេវរី");
        add("everyone","អេវរីវ៉ាន់");
        add("everything","អេវរីថីង");
        add("something","សាំថីង");
        add("nothing","ណាថីង");
        add("because","ប៊ីខស");
        add("between","ប៊ីធ្វីន");
        add("different","ឌីហ្វឺរិនត");
        add("important","អ៊ីមផរថិនត");
        add("possible","ផស៊ីបុល");
        add("probably","ប្របឹប្លី");
        add("exactly","អិហ្សែកលី");
        add("actually","អែចឈួលី");
        add("especially","អិស្ពេសលី");
        add("beautiful","ប្យូធីហ្វុល");
        add("better","បេធើរ");
        add("best","បេស្ត");
        add("goodbye","ហ្គុដបាយ");
        add("goodnight","ហ្គុដណៃត");
        add("thank you","ថែងឃ្យូ");
        add("thank you very much","ថែងឃ្យូ វេរី ម៉ាច");
        add("how are you","ហៅ អារ យូ");
        add("what is your name","វ៉ាត់ អ៊ីស យ័រ ណេម");
        add("i am","អាយ អែម");
        add("i'm","អាយ អែម");
        add("you're","យ័រ");
        add("we're","វៀរ");
        add("they're","ដែរ");
        add("that's","ដែតស");
        add("there's","ដែរ ស");
        add("here's","ហៀរ ស");
        add("isn't","អ៊ីសិនត");
        add("aren't","អារិនត");
        add("doesn't","ដាស់សិនត");
        add("didn't","ឌីឌិនត");
        add("can't","ខែនត");
        add("couldn't","ខុដិនត");
        add("wouldn't","វុដិនត");
        add("shouldn't","ស៊ុដិនត");
        add("don't","ដោនត");
        add("won't","វោនត");
        add("haven't","ហែវិនត");
        add("hasn't","ហែសិនត");
        add("wasn't","វ៉ាស់ិនត");
        add("weren't","វើរនត");
        add("we'll","វីល");
        add("they'll","ដេល");
        add("you'll","យូល");
        add("yourself","យ័រសែលហ្វ");
        add("themselves","ដឹមសែលវស");
        add("microsoft","ម៉ៃក្រូសូហ្វត");
        add("screenshot","ស្គ្រីនសត");
        add("software","សូហ្វវែរ");
        add("hardware","ហាដវែរ");
        add("keyboard","ឃីបត");
        add("display","ឌីសផ្លេ");
        add("model","ម៉ដល");
        add("battery","បែធើរី");
        add("network","ណេតវើក");
        add("internet","អ៊ីនធើរណេត");
        add("website","វេបសាយត");
        add("email","អ៊ីមែល");
        add("google","ហ្គូហ្គល");
        add("samsung","សែមសាំង");
        add("galaxy","ហ្គែឡាក់ស៊ី");
        add("android","អែនដ្រយដ");
        add("talkback","ថកបែក");
        add("cpu","ស៊ី ភី យូ");
        add("usb","យូ អេស ប៊ី");
        add("gps","ជី ភី អេស");
        add("api","អេ ភី អាយ");
        add("www","ដាប់បលយូ ដាប់បលយូ ដាប់បលយូ");
    }

    private EnglishUsPronunciation() {}

    private static void add(String word, String sound) {
        WORDS.put(word, sound);
    }

    static String prepare(String input) {
        if (input == null || input.isEmpty()) return input;
        Matcher matcher = LATIN_WORD.matcher(input);
        StringBuffer output = new StringBuffer();
        while (matcher.find()) {
            String original = matcher.group();
            matcher.appendReplacement(output,
                    Matcher.quoteReplacement(pronounce(original)));
        }
        matcher.appendTail(output);
        return output.toString();
    }

    private static String pronounce(String original) {
        String lower = original.toLowerCase(Locale.US);
        if (original.length() == 1 && original.charAt(0) >= 'A' && original.charAt(0) <= 'Z') {
            return spellAbbreviation(original);
        }
        String normalized = lower.replace("’", "'");
        String known = WORDS.get(normalized);
        if (known != null) return known;

        // Only explicit all-capital abbreviations are letter-named. Ordinary
        // unknown words are sent through the pronunciation rules below.
        if (ALL_CAPS.matcher(original).matches() && INITIALISMS.contains(original)) {
            return spellAbbreviation(original);
        }

        String contraction = contraction(normalized);
        if (contraction != null) return contraction;

        String inflected = inflectedWord(normalized);
        if (inflected != null) return inflected;

        // Never invent a pronunciation from English spelling. English spelling is highly irregular;
        // the former grapheme fallback changed many unknown words into unrelated Khmer syllables.
        // Preserve unknown words until a pronunciation verified against a lexicon is available.
        return original;
    }

    private static String contraction(String word) {
        switch (word) {
            case "i'm": return "អាយ អែម";
            case "you're": return "យ័រ";
            case "we're": return "វៀរ";
            case "they're": return "ដែរ";
            case "it's": return "អ៊ីតស";
            case "that's": return "ដែតស";
            case "don't": return "ដោនត";
            case "can't": return "ខែនត";
            case "won't": return "វោនត";
            case "isn't": return "អ៊ីសិនត";
            case "aren't": return "អារិនត";
            case "didn't": return "ឌីឌិនត";
            case "doesn't": return "ដាស់សិនត";
            case "i've": return "អាយវ";
            case "i'll": return "អាយល";
            case "i'd": return "អាយដ";
            default: return null;
        }
    }

    private static String inflectedWord(String word) {
        String base;
        if (word.endsWith("ies") && word.length() > 4) {
            base = WORDS.get(word.substring(0, word.length() - 3) + "y");
            if (base != null) return base;
        }
        if (word.endsWith("es") && word.length() > 4) {
            base = WORDS.get(word.substring(0, word.length() - 2));
            if (base != null) return base + "អ៊ីស";
        }
        if (word.endsWith("s") && word.length() > 3) {
            base = WORDS.get(word.substring(0, word.length() - 1));
            if (base != null) return base + "ស";
        }
        if (word.endsWith("ed") && word.length() > 3) {
            base = WORDS.get(word.substring(0, word.length() - 2));
            if (base != null) return base + "ដ";
        }
        if (word.endsWith("ing") && word.length() > 4) {
            base = WORDS.get(word.substring(0, word.length() - 3));
            if (base != null) return base + "អ៊ីង";
        }
        return null;
    }

    private static String spellAbbreviation(String word) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < word.length(); i++) {
            char c = Character.toLowerCase(word.charAt(i));
            if (c < 'a' || c > 'z') continue;
            if (out.length() > 0) out.append(' ');
            out.append(LETTER_NAMES[c - 'a']);
        }
        return out.toString();
    }

    /**
     * Lightweight grapheme-to-sound fallback. It consumes common English
     * letter groups as sounds (not letter names), then maps the sound sequence
     * to Khmer-readable syllabic text. Irregular words belong in WORDS.
     */
    private static String graphemeToKhmerSound(String word) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < word.length()) {
            String rest = word.substring(i);
            String sound = null;
            int consumed = 1;

            if (rest.startsWith("tion")) { sound = "សិន"; consumed = 4; }
            else if (rest.startsWith("sion")) { sound = "ហ្សិន"; consumed = 4; }
            else if (rest.startsWith("tch")) { sound = "ឆ"; consumed = 3; }
            else if (rest.startsWith("igh")) { sound = "អាយ"; consumed = 3; }
            else if (rest.startsWith("ough")) { sound = "អហ្វ"; consumed = 4; }
            else if (rest.startsWith("eigh")) { sound = "អេ"; consumed = 4; }
            else if (rest.startsWith("sh")) { sound = "ស"; consumed = 2; }
            else if (rest.startsWith("ch")) { sound = "ឆ"; consumed = 2; }
            else if (rest.startsWith("th")) { sound = "ថ"; consumed = 2; }
            else if (rest.startsWith("ph")) { sound = "ហ្វ"; consumed = 2; }
            else if (rest.startsWith("wh")) { sound = "វ"; consumed = 2; }
            else if (rest.startsWith("ng")) { sound = "ង"; consumed = 2; }
            else if (rest.startsWith("ck")) { sound = "ក"; consumed = 2; }
            else if (rest.startsWith("qu")) { sound = "ឃ្វ"; consumed = 2; }
            else if (rest.startsWith("ee") || rest.startsWith("ea")) { sound = "អ៊ី"; consumed = 2; }
            else if (rest.startsWith("oo")) { sound = "អ៊ូ"; consumed = 2; }
            else if (rest.startsWith("ou") || rest.startsWith("ow")) { sound = "អៅ"; consumed = 2; }
            else if (rest.startsWith("oi") || rest.startsWith("oy")) { sound = "អយ"; consumed = 2; }
            else if (rest.startsWith("ai") || rest.startsWith("ay")) { sound = "អេ"; consumed = 2; }
            else if (rest.startsWith("oa")) { sound = "អូ"; consumed = 2; }
            else if (rest.startsWith("ar")) { sound = "អារ"; consumed = 2; }
            else if (rest.startsWith("er") || rest.startsWith("ir") || rest.startsWith("ur")) { sound = "អើរ"; consumed = 2; }
            else if (rest.startsWith("or")) { sound = "អ័រ"; consumed = 2; }
            else if (rest.startsWith("c") && rest.length() > 1
                    && (rest.charAt(1) == 'e' || rest.charAt(1) == 'i' || rest.charAt(1) == 'y')) {
                sound = "ស";
            } else if (rest.startsWith("g") && rest.length() > 1
                    && (rest.charAt(1) == 'e' || rest.charAt(1) == 'i' || rest.charAt(1) == 'y')) {
                sound = "ច";
            } else {
                char c = word.charAt(i);
                switch (c) {
                    case 'a': sound = "អែ"; break;
                    case 'e': sound = (i == word.length() - 1) ? "" : "អេ"; break;
                    case 'i': sound = "អ៊ី"; break;
                    case 'o': sound = "អ"; break;
                    case 'u': sound = "អា"; break;
                    case 'b': sound = "ប"; break;
                    case 'c': sound = "ក"; break;
                    case 'd': sound = "ដ"; break;
                    case 'f': sound = "ហ្វ"; break;
                    case 'g': sound = "ហ្គ"; break;
                    case 'h': sound = "ហ"; break;
                    case 'j': sound = "ច"; break;
                    case 'k': sound = "ក"; break;
                    case 'l': sound = "ល"; break;
                    case 'm': sound = "ម"; break;
                    case 'n': sound = "ន"; break;
                    case 'p': sound = "ព"; break;
                    case 'q': sound = "ឃ"; break;
                    case 'r': sound = "រ"; break;
                    case 's': sound = "ស"; break;
                    case 't': sound = "ត"; break;
                    case 'v': sound = "វ"; break;
                    case 'w': sound = "វ"; break;
                    case 'x': sound = "កស"; break;
                    case 'y': sound = "យ"; break;
                    case 'z': sound = "ហ្ស"; break;
                    case '\'': i++; continue;
                    default: sound = ""; break;
                }
            }

            if (sound != null && !sound.isEmpty()) out.append(sound);
            i += consumed;
        }
        return out.length() == 0 ? word : out.toString();
    }
}
