package com.kula.khmervoicer8;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline American-English text preparation for the Khmer-only KHM R8 voice.
 *
 * KHM R8 contains Khmer G2P/phonology, not an English acoustic model. This
 * class therefore converts recognized English words to Khmer-script phonetic
 * approximations before synthesis. It does not alter Khmer-script text.
 *
 * The lexicon is deliberately explicit and takes priority over fallback rules.
 * The fallback is conservative: unknown words are letter-named rather than
 * guessed with unreliable English spelling rules.
 */
final class EnglishUsPronunciation {
    private static final Pattern LATIN_WORD =
            Pattern.compile("[A-Za-z]+(?:['’][A-Za-z]+)?");

    private static final Map<String, String> WORDS = new HashMap<>();
    private static final String[] LETTER_NAMES = {
        "អេ", "ប៊ី", "ស៊ី", "ឌី", "អ៊ី", "អេហ្វ", "ជី", "អេច", "អាយ",
        "ជេ", "ខេ", "អែល", "អែម", "អិន", "អូ", "ភី", "ឃ្យូ", "អារ",
        "អេស", "ធី", "យូ", "វី", "ដាប់បលយូ", "អិច", "វ៉ាយ", "ហ្ស៊ី"
    };

    static {
        add("a","អេ"); add("i","អាយ"); add("am","អែម");
        add("an","អែន"); add("and","អែន"); add("are","អារ");
        add("as","អែស"); add("at","អែត"); add("be","ប៊ី");
        add("been","ប៊ីន"); add("but","បាត់"); add("by","បាយ");
        add("can","ខែន"); add("can't","ខែន អត់"); add("could","ខុដ");
        add("day","ដេ"); add("do","ឌូ"); add("does","ដឹស");
        add("did","ឌីដ"); add("for","ហ្វ័រ"); add("from","ហ្វ្រម");
        add(" get","ហ្គេត"); add("go","ហ្គោ"); add("good","ហ្គុដ");
        add("great","ហ្គ្រេត"); add("had","ហែដ"); add("has","ហែស");
        add("have","ហែវ"); add("he","ហ៊ី"); add("hello","ហេឡូ");
        add("her","ហើរ"); add("here","ហៀរ"); add("hi","ហាយ");
        add("him","ហ៊ីម"); add("his","ហ៊ីស"); add("how","ហៅ");
        add("i'm","អាយ អែម"); add("in","អ៊ីន"); add("is","អ៊ីស");
        add("it","អ៊ីត"); add("it's","អ៊ីតស"); add("just","ចាស់");
        add("know","ណូ"); add("like","ឡៃក"); add("little","លីតល");
        add("love","ឡាវ"); add("make","មេក"); add("me","មី");
        add("more","ម័រ"); add("my","ម៉ាយ"); add("name","ណេម");
        add("need","នីដ"); add("no","ណូ"); add("not","ណត");
        add("of","អាវ"); add("on","អន"); add("one","វ៉ាន់");
        add("or","អ័រ"); add("our","អៅអ័រ"); add("please","ផ្លីស");
        add("really","រីអាលី"); add("right","រ៉ៃត"); add("say","សេ");
        add("she","ស៊ី"); add("so","សូ"); add("some","សាំ");
        add("thank","ថែង"); add("thanks","ថែងស"); add("that","ដែត");
        add("the","ដឹ"); add("their","ដែរ"); add("them","ដែម");
        add("there","ដែរ"); add("these","ឌីស"); add("they","ដេ");
        add("thing","ថ៊ីង"); add("this","ដីស"); add("time","ថៃម");
        add("to","ធូ"); add("today","ធូដេ"); add("too","ធូ");
        add("up","អាប់"); add("us","អាស់"); add("very","វេរី");
        add("want","វ៉ាន់ត"); add("was","វ៉ាស់"); add("we","វី");
        add("well","វែល"); add("were","វើរ"); add("what","វ៉ាត់");
        add("when","វេន"); add("where","វែរ"); add("who","ហ៊ូ");
        add("will","វីល"); add("with","វីដ"); add("would","វុដ");
        add("yes","យេស"); add("you","យូ"); add("your","យ័រ");
        add("world","វើលដ"); add("computer","ខំភ្យូធើរ");
        add("phone","ហ្វូន"); add("android","អែនដ្រយដ");
        add("google","ហ្គូហ្គល"); add("english","អ៊ីងលីស");
        add("america","អាមេរីខា"); add("american","អាមេរីខិន");
        add("united","យូណៃធីដ"); add("states","ស្តេតស");
        add("please","ផ្លីស"); add("screen","ស្គ្រីន");
        add("reader","រីដើរ"); add("talkback","ថកបែក");
        add("open","អូផិន"); add("close","ខ្លោស");
        add("start","ស្តាត"); add("stop","ស្តប");
        add("test","ថេស្ត"); add("voice","វយស");
        add("language","ឡែងហ្គ្វិច"); add("dictionary","ឌិកសិនេរី");
        add("pronunciation","ប្រណាន់ស៊ីអេសិន");
    }

    private EnglishUsPronunciation() {}

    private static void add(String word, String khmerSound) {
        WORDS.put(word, khmerSound);
    }

    static String prepare(String input) {
        if (input == null || input.isEmpty()) return input;
        Matcher matcher = LATIN_WORD.matcher(input);
        StringBuffer output = new StringBuffer();
        while (matcher.find()) {
            String original = matcher.group();
            String replacement = pronounce(original);
            matcher.appendReplacement(output, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(output);
        return output.toString();
    }

    private static String pronounce(String original) {
        String lower = original.toLowerCase(Locale.US);
        String known = WORDS.get(lower);
        if (known != null) return known;

        // Possessive/plural suffixes: keep the known base pronunciation.
        if (lower.endsWith("'s") && lower.length() > 2) {
            String base = WORDS.get(lower.substring(0, lower.length() - 2));
            if (base != null) return base + "ស";
        }
        if (lower.endsWith("s") && lower.length() > 2) {
            String base = WORDS.get(lower.substring(0, lower.length() - 1));
            if (base != null) return base + "ស";
        }
        if (lower.endsWith("ed") && lower.length() > 3) {
            String base = WORDS.get(lower.substring(0, lower.length() - 2));
            if (base != null) return base + "ដ";
        }
        if (lower.endsWith("ing") && lower.length() > 4) {
            String base = WORDS.get(lower.substring(0, lower.length() - 3));
            if (base != null) return base + "អ៊ីង";
        }

        // Safe fallback for words absent from the offline lexicon: spell the
        // letters with American letter names, avoiding misleading guesses.
        StringBuilder spelled = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c >= 'a' && c <= 'z') {
                if (spelled.length() > 0) spelled.append(' ');
                spelled.append(LETTER_NAMES[c - 'a']);
            } else if (c == '\'') {
                spelled.append(" អាប៉ស្ត្រហ្វី ");
            }
        }
        return spelled.toString();
    }
}
