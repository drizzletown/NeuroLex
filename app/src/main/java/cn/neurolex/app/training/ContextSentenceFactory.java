package cn.neurolex.app.training;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cn.neurolex.app.model.Word;

public final class ContextSentenceFactory {
    private ContextSentenceFactory() {}

    /**
     * Returns the original example only when it is a usable real sentence.
     * Empty examples and obvious machine templates are not converted into
     * synthetic context questions. This keeps context training meaningful and
     * avoids asking fill-in-the-blank questions without a real sentence.
     */
    public static String exampleFor(Word word) {
        if (word == null) return "";
        String existing = clean(word.example);
        String target = clean(word.word);
        return isUsableExistingExample(existing, target) ? existing : "";
    }

    public static boolean hasRealExample(Word word) {
        return exampleFor(word).length() > 0;
    }

    public static String promptFor(Word word) {
        String example = exampleFor(word);
        if (example.isEmpty()) return "";
        String target = clean(word.word);
        if (target.isEmpty()) return "";
        String prompt = blankFirstTarget(example, target);
        return prompt.equals(example) ? "" : prompt;
    }

    public static boolean isArtificialExample(String s) {
        String t = clean(s).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (t.isEmpty()) return true;

        // Old generated template sentences. They are grammatical shells, but
        // after arbitrary word substitution they often become meaningless,
        // for example: "The report showed how the cake changed during the test."
        // Context questions must use real sentences only.
        if (t.contains("i can use the word")) return true;
        if (t.contains("i need to use")) return true;
        if (t.contains("the word \"")) return true;
        if (t.contains(" is useful for ")) return true;
        if (t.contains(" often appears in ")) return true;
        if (t.contains(" is common in reading and writing")) return true;
        if (t.contains("the report showed how the ") && t.contains(" changed during the test")) return true;
        if (t.contains("a student pointed to the ") && t.contains(" on the classroom table")) return true;
        if (t.contains(" stood beside the window in the morning light")) return true;
        if (t.contains("the teacher wrote ") && t.contains(" on the board during the lesson")) return true;
        if (t.contains("the student ") && t.contains(" the broken chair after class")) return true;
        if (t.contains("engineers ") && t.contains(" the machine before sunset")) return true;
        if (t.contains("workers ") && t.contains(" the road after heavy rain")) return true;
        if (t.contains("rain fell ") && t.contains(" on the empty street")) return true;
        if (t.contains("the nurse checked the patient ") && t.contains(" during the night")) return true;
        if (t.contains("the train moved ") && t.contains(" along the dark tunnel")) return true;
        if (t.contains(" solved the problem before class ended")) return true;
        if (t.contains(" signal appeared on the laboratory screen")) return true;
        if (t.contains(" bridge carried trucks across the river")) return true;
        if (t.matches(".*\\bword\\s+[a-zA-Z -]+\\s+in a sentence.*")) return true;
        return false;
    }

    private static boolean isUsableExistingExample(String example, String target) {
        if (example.length() < 8 || target.isEmpty()) return false;
        if (isArtificialExample(example)) return false;
        return containsTarget(example, target);
    }

    private static String blankFirstTarget(String sentence, String target) {
        try {
            String pattern = target.contains(" ")
                    ? "(?i)" + Pattern.quote(target)
                    : "(?i)\\b" + Pattern.quote(target) + "\\b";
            Matcher matcher = Pattern.compile(pattern).matcher(sentence);
            return matcher.replaceFirst("____");
        } catch (Exception e) {
            return sentence.replace(target, "____");
        }
    }

    private static boolean containsTarget(String sentence, String target) {
        try {
            String pattern = target.contains(" ")
                    ? "(?i)" + Pattern.quote(target)
                    : "(?i)\\b" + Pattern.quote(target) + "\\b";
            return Pattern.compile(pattern).matcher(sentence).find();
        } catch (Exception e) {
            return sentence.toLowerCase(Locale.ROOT).contains(target.toLowerCase(Locale.ROOT));
        }
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }
}
