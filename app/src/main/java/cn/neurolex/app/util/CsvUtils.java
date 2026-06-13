package cn.neurolex.app.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import cn.neurolex.app.model.Word;

public final class CsvUtils {
    private CsvUtils() {}

    public interface RowCallback {
        void onWord(Word word) throws Exception;
    }

    public static int readWords(InputStream input, String targetLibraryId, RowCallback callback) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        String first = reader.readLine();
        if (first == null) return 0;
        first = stripBom(first);
        List<String> firstCells = parseLine(first);
        boolean header = looksLikeHeader(firstCells);
        Map<String, Integer> index = new HashMap<>();
        int count = 0;
        if (header) {
            for (int i = 0; i < firstCells.size(); i++) {
                index.put(norm(firstCells.get(i)), i);
            }
        } else {
            Word word = fromCells(targetLibraryId, firstCells, null);
            if (isValid(word)) {
                callback.onWord(word);
                count++;
            }
        }
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.trim().isEmpty()) continue;
            List<String> cells = parseLine(line);
            Word word = fromCells(targetLibraryId, cells, index);
            if (isValid(word)) {
                callback.onWord(word);
                count++;
            }
        }
        return count;
    }

    private static String stripBom(String s) {
        if (s != null && s.length() > 0 && s.charAt(0) == '\uFEFF') return s.substring(1);
        return s;
    }

    private static boolean looksLikeHeader(List<String> cells) {
        if (cells.isEmpty()) return false;
        String joined = String.join(",", cells).toLowerCase(Locale.ROOT);
        return joined.contains("word") || joined.contains("meaning") || joined.contains("单词") || joined.contains("释义");
    }

    private static String norm(String s) {
        if (s == null) return "";
        s = s.trim().toLowerCase(Locale.ROOT);
        if ("单词".equals(s) || "english".equals(s) || "term".equals(s)) return "word";
        if ("释义".equals(s) || "中文".equals(s) || "meaning_cn".equals(s)) return "meaning";
        if ("例句".equals(s)) return "example";
        if ("标签".equals(s)) return "tag";
        if ("提示".equals(s)) return "hints";
        return s;
    }

    private static Word fromCells(String libraryId, List<String> cells, Map<String, Integer> index) {
        String word;
        String meaning;
        String example;
        String tag;
        String hints;
        if (index == null || index.isEmpty()) {
            word = get(cells, 0);
            meaning = get(cells, 1);
            example = get(cells, 2);
            tag = get(cells, 3);
            hints = get(cells, 4);
        } else {
            word = get(cells, index.get("word"));
            meaning = get(cells, index.get("meaning"));
            example = get(cells, index.get("example"));
            tag = get(cells, index.get("tag"));
            hints = get(cells, index.get("hints"));
        }
        return new Word(libraryId, clean(word), clean(meaning), clean(example), clean(tag), clean(hints));
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }

    private static boolean isValid(Word word) {
        return word != null && word.word != null && word.word.trim().length() > 0 && word.meaning != null && word.meaning.trim().length() > 0;
    }

    private static String get(List<String> cells, Integer index) {
        if (index == null || index < 0 || index >= cells.size()) return "";
        return cells.get(index);
    }

    public static List<String> parseLine(String line) throws IOException {
        List<String> result = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuote && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    sb.append('"');
                    i++;
                } else {
                    inQuote = !inQuote;
                }
            } else if (c == ',' && !inQuote) {
                result.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        result.add(sb.toString());
        return result;
    }

    public static String escape(String s) {
        if (s == null) return "";
        boolean q = s.contains(",") || s.contains("\n") || s.contains("\r") || s.contains("\"");
        String t = s.replace("\"", "\"\"");
        return q ? "\"" + t + "\"" : t;
    }
}
