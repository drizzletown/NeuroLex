package cn.neurolex.app.training;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import cn.neurolex.app.model.Word;

/**
 * 本地轻量“AI 分组器”。
 *
 * 不调用云端模型，使用可解释的启发式特征模拟 AI 分组：
 * 1. 语义关键词：从中文释义里抽取主题词，如教育、情绪、经济、环境等；
 * 2. 构词特征：常见前缀/后缀/root family；
 * 3. 词形相似：同前缀、同后缀、长度接近；
 * 4. 易混词：拼写接近，用于辨析记忆。
 *
 * 目标不是给词典分类，而是生成适合训练的“相似词组”。
 */
public class AiWordGrouper {
    private static final int MIN_GROUP_SIZE = 3;
    private static final int MAX_WORDS_PER_GROUP = 12;
    private static final Random RANDOM = new Random();

    private static final Map<String, List<String>> SEMANTIC_RULES = new LinkedHashMap<>();
    private static final List<String> PREFIXES = Arrays.asList(
            "anti", "auto", "bio", "co", "com", "con", "de", "dis", "en", "ex", "fore", "im", "in", "inter", "micro", "mis", "multi", "non", "over", "post", "pre", "pro", "re", "sub", "super", "trans", "un", "under"
    );
    private static final List<String> SUFFIXES = Arrays.asList(
            "tion", "sion", "ment", "ness", "ity", "ance", "ence", "able", "ible", "al", "ive", "ous", "ful", "less", "ward", "ship", "hood", "er", "or", "ist", "ize", "ise", "ify", "ly"
    );

    static {
        SEMANTIC_RULES.put("学习教育", Arrays.asList("学", "教育", "学校", "学生", "教师", "课程", "考试", "知识", "研究", "训练", "阅读", "写作"));
        SEMANTIC_RULES.put("情绪心理", Arrays.asList("情绪", "心理", "精神", "焦虑", "害怕", "担心", "快乐", "悲伤", "愤怒", "压力", "信心"));
        SEMANTIC_RULES.put("社会关系", Arrays.asList("社会", "家庭", "朋友", "关系", "交流", "合作", "组织", "成员", "公众", "文化"));
        SEMANTIC_RULES.put("经济商业", Arrays.asList("经济", "商业", "公司", "市场", "价格", "成本", "利润", "消费", "购买", "贸易", "金融"));
        SEMANTIC_RULES.put("自然环境", Arrays.asList("自然", "环境", "气候", "天气", "污染", "能源", "动物", "植物", "水", "空气", "地球"));
        SEMANTIC_RULES.put("科技工程", Arrays.asList("技术", "科学", "工程", "机器", "设备", "系统", "数据", "网络", "实验", "测试", "研究"));
        SEMANTIC_RULES.put("健康身体", Arrays.asList("健康", "身体", "疾病", "医疗", "医生", "医院", "疼痛", "食物", "运动", "睡眠"));
        SEMANTIC_RULES.put("时间空间", Arrays.asList("时间", "时期", "早", "晚", "空间", "位置", "方向", "距离", "地方", "区域"));
        SEMANTIC_RULES.put("动作变化", Arrays.asList("改变", "增加", "减少", "移动", "发展", "产生", "影响", "控制", "保持", "完成", "处理"));
        SEMANTIC_RULES.put("性质程度", Arrays.asList("重要", "主要", "特殊", "普通", "可能", "必要", "足够", "严重", "明显", "复杂", "简单"));
    }

    public static List<WordCluster> buildGroups(List<Word> words) {
        List<Word> cleaned = clean(words);
        List<WordCluster> groups = new ArrayList<>();
        groups.addAll(buildSemanticGroups(cleaned));
        groups.addAll(buildAffixGroups(cleaned));
        groups.addAll(buildShapeGroups(cleaned));
        deduplicate(groups);
        Collections.sort(groups, (a, b) -> Integer.compare(b.words.size(), a.words.size()));
        if (groups.size() > 40) return new ArrayList<>(groups.subList(0, 40));
        return groups;
    }

    public static WordCluster pickGroup(List<Word> words) {
        List<WordCluster> groups = buildGroups(words);
        if (groups.isEmpty()) return null;
        int bound = Math.min(12, groups.size());
        return groups.get(RANDOM.nextInt(bound));
    }

    public static Word pickTarget(WordCluster group) {
        if (group == null || group.words.isEmpty()) return null;
        return group.words.get(RANDOM.nextInt(group.words.size()));
    }

    private static List<Word> clean(List<Word> words) {
        List<Word> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (words == null) return out;
        for (Word w : words) {
            if (w == null || w.word == null || w.meaning == null) continue;
            String word = w.word.trim();
            if (word.length() < 3 || word.contains(" ")) continue;
            String key = word.toLowerCase(Locale.ROOT);
            if (seen.contains(key)) continue;
            seen.add(key);
            out.add(w);
        }
        return out;
    }

    private static List<WordCluster> buildSemanticGroups(List<Word> words) {
        List<WordCluster> groups = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : SEMANTIC_RULES.entrySet()) {
            WordCluster g = new WordCluster("sem_" + e.getKey(), "语义相近 · " + e.getKey(), "中文释义包含相近主题词，适合放在同一语义场中比较记忆。 ");
            for (Word w : words) {
                String m = safe(w.meaning);
                for (String kw : e.getValue()) {
                    if (m.contains(kw)) { g.words.add(w); break; }
                }
                if (g.words.size() >= MAX_WORDS_PER_GROUP) break;
            }
            if (g.words.size() >= MIN_GROUP_SIZE) groups.add(g);
        }
        return groups;
    }

    private static List<WordCluster> buildAffixGroups(List<Word> words) {
        List<WordCluster> groups = new ArrayList<>();
        for (String p : PREFIXES) {
            WordCluster g = new WordCluster("pre_" + p, "构词相似 · " + p + "-", "具有相同前缀，便于联想词义方向和构词规律。 ");
            for (Word w : words) {
                String s = lower(w.word);
                if (s.startsWith(p) && s.length() > p.length() + 2) g.words.add(w);
                if (g.words.size() >= MAX_WORDS_PER_GROUP) break;
            }
            if (g.words.size() >= MIN_GROUP_SIZE) groups.add(g);
        }
        for (String sfx : SUFFIXES) {
            WordCluster g = new WordCluster("suf_" + sfx, "构词相似 · -" + sfx, "具有相同后缀，便于归纳词性和词义模式。 ");
            for (Word w : words) {
                String s = lower(w.word);
                if (s.endsWith(sfx) && s.length() > sfx.length() + 2) g.words.add(w);
                if (g.words.size() >= MAX_WORDS_PER_GROUP) break;
            }
            if (g.words.size() >= MIN_GROUP_SIZE) groups.add(g);
        }
        return groups;
    }

    private static List<WordCluster> buildShapeGroups(List<Word> words) {
        Map<String, WordCluster> map = new HashMap<>();
        for (Word w : words) {
            String s = lower(w.word);
            if (s.length() < 5) continue;
            String head = s.substring(0, Math.min(4, s.length()));
            String tail = s.substring(Math.max(0, s.length() - 3));
            addToShape(map, "head_" + head, "词形相近 · " + head + "...", "开头字母相近，容易混淆，适合集中辨析。 ", w);
            addToShape(map, "tail_" + tail, "词形相近 · ..." + tail, "结尾字母相近，适合比较拼写和读音差异。 ", w);
        }
        List<WordCluster> groups = new ArrayList<>();
        for (WordCluster g : map.values()) {
            if (g.words.size() >= MIN_GROUP_SIZE) {
                sortByLength(g.words);
                if (g.words.size() > MAX_WORDS_PER_GROUP) g.words = new ArrayList<>(g.words.subList(0, MAX_WORDS_PER_GROUP));
                groups.add(g);
            }
        }
        return groups;
    }

    private static void addToShape(Map<String, WordCluster> map, String id, String name, String reason, Word w) {
        WordCluster g = map.get(id);
        if (g == null) { g = new WordCluster(id, name, reason); map.put(id, g); }
        g.words.add(w);
    }

    private static void deduplicate(List<WordCluster> groups) {
        Set<String> seen = new HashSet<>();
        List<WordCluster> out = new ArrayList<>();
        for (WordCluster g : groups) {
            String sig = signature(g);
            if (seen.contains(sig)) continue;
            seen.add(sig);
            out.add(g);
        }
        groups.clear();
        groups.addAll(out);
    }

    private static String signature(WordCluster g) {
        List<String> keys = new ArrayList<>();
        for (Word w : g.words) keys.add(lower(w.word));
        Collections.sort(keys);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < keys.size() && i < 8; i++) sb.append(keys.get(i)).append('|');
        return sb.toString();
    }

    private static void sortByLength(List<Word> words) {
        Collections.sort(words, new Comparator<Word>() {
            @Override public int compare(Word a, Word b) {
                int d = Integer.compare(a.word.length(), b.word.length());
                return d != 0 ? d : a.word.compareToIgnoreCase(b.word);
            }
        });
    }

    private static String safe(String s) { return s == null ? "" : s; }
    private static String lower(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT).trim(); }
}
