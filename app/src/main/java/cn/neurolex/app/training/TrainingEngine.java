package cn.neurolex.app.training;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import cn.neurolex.app.data.Repository;
import cn.neurolex.app.model.Word;

public class TrainingEngine {
    private final Repository repo;
    private final Random random = new Random();

    public TrainingEngine(Repository repo) {
        this.repo = repo;
    }

    public Question next(String libraryId, String mode) {
        List<Word> pool;
        if ("wrong".equals(mode)) pool = repo.wrongWords(libraryId, 30);
        else if ("new".equals(mode)) pool = repo.newWords(libraryId, 30);
        else if ("due".equals(mode) || "adaptive".equals(mode)) pool = repo.dueWords(libraryId, 30);
        else pool = repo.randomWords(libraryId, 30);
        if (pool.isEmpty()) pool = repo.randomWords(libraryId, 30);
        if (pool.isEmpty()) return null;
        if ("ai_group".equals(mode)) {
            Question q = makeAiGroupQuestion(libraryId);
            if (q != null) return q;
        }
        Word target = pool.get(random.nextInt(pool.size()));
        String type = chooseType(mode, target);
        return makeQuestion(libraryId, target, type);
    }

    private String chooseType(String mode, Word target) {
        if ("en2cn".equals(mode) || "cn2en".equals(mode) || "listening".equals(mode) || "discrimination".equals(mode) || "ai_group".equals(mode)) return mode;
        List<String> types = new ArrayList<>();
        types.add("en2cn");
        types.add("cn2en");
        types.add("listening");
        types.add("discrimination");
        return types.get(random.nextInt(types.size()));
    }

    public List<WordCluster> previewGroups(String libraryId, int limit) {
        List<Word> words = repo.allWords(libraryId, Math.max(300, limit * 80));
        List<WordCluster> groups = AiWordGrouper.buildGroups(words);
        if (groups.size() > limit) return new ArrayList<>(groups.subList(0, limit));
        return groups;
    }

    private Question makeAiGroupQuestion(String libraryId) {
        List<Word> words = repo.allWords(libraryId, 1200);
        WordCluster group = AiWordGrouper.pickGroup(words);
        Word target = AiWordGrouper.pickTarget(group);
        if (group == null || target == null) return null;
        Question q = new Question();
        q.type = "ai_group";
        q.target = target;
        q.groupName = group.name;
        q.groupReason = group.reason;
        q.groupPreview = group.preview(8);
        q.groupWords = groupWordsForDisplay(target, group, 10);
        q.displayExample = ContextSentenceFactory.exampleFor(target);
        q.startTime = System.currentTimeMillis();
        q.prompt = "AI分组记忆 · " + group.name + "\n请选择 “" + target.meaning + "” 对应的英文";
        q.options = groupedWordOptions(libraryId, target, group);
        q.correctIndex = q.options.indexOf(target.word);
        q.correctText = target.word;
        return q;
    }

    private Question makeQuestion(String libraryId, Word target, String type) {
        Question q = new Question();
        q.type = type;
        q.target = target;
        q.displayExample = ContextSentenceFactory.exampleFor(target);
        q.startTime = System.currentTimeMillis();
        if ("cn2en".equals(type)) {
            q.prompt = "根据释义选择英文：" + target.meaning;
            q.options = wordOptions(libraryId, target);
            q.correctIndex = q.options.indexOf(target.word);
            q.correctText = target.word;
        } else if ("listening".equals(type)) {
            q.prompt = "听发音，选择正确释义";
            q.options = meaningOptions(libraryId, target);
            q.correctIndex = q.options.indexOf(target.meaning);
            q.correctText = target.meaning;
        } else if ("discrimination".equals(type)) {
            boolean match = random.nextBoolean();
            String shown = match ? target.meaning : randomOtherMeaning(libraryId, target);
            q.prompt = "判断 “" + target.word + "” 是否表示：" + shown;
            q.options.add("匹配"); q.options.add("不匹配");
            q.correctIndex = match ? 0 : 1;
            q.correctText = q.options.get(q.correctIndex);
        } else {
            q.prompt = "选择 “" + target.word + "” 的中文释义";
            q.options = meaningOptions(libraryId, target);
            q.correctIndex = q.options.indexOf(target.meaning);
            q.correctText = target.meaning;
        }
        return q;
    }

    private List<String> meaningOptions(String libraryId, Word target) {
        List<String> opts = new ArrayList<>();
        opts.add(target.meaning);
        for (Word w : repo.randomWords(libraryId, 20)) {
            if (!w.word.equalsIgnoreCase(target.word) && w.meaning != null && !opts.contains(w.meaning)) opts.add(w.meaning);
            if (opts.size() >= 4) break;
        }
        while (opts.size() < 4) opts.add("以上都不确定");
        Collections.shuffle(opts);
        return opts;
    }

    private List<Word> groupWordsForDisplay(Word target, WordCluster group, int limit) {
        List<Word> out = new ArrayList<>();
        if (target != null) out.add(target);
        if (group != null) {
            for (Word w : group.words) {
                if (w == null || w.word == null) continue;
                boolean exists = false;
                for (Word old : out) {
                    if (old.word != null && old.word.equalsIgnoreCase(w.word)) { exists = true; break; }
                }
                if (!exists) out.add(w);
                if (out.size() >= limit) break;
            }
        }
        Collections.shuffle(out);
        return out;
    }

    private List<String> groupedWordOptions(String libraryId, Word target, WordCluster group) {
        List<String> opts = new ArrayList<>();
        opts.add(target.word);
        if (group != null) {
            for (Word w : group.words) {
                if (!w.word.equalsIgnoreCase(target.word) && !opts.contains(w.word)) opts.add(w.word);
                if (opts.size() >= 3) break;
            }
        }
        for (Word w : repo.randomWords(libraryId, 30)) {
            if (!w.word.equalsIgnoreCase(target.word) && !opts.contains(w.word)) opts.add(w.word);
            if (opts.size() >= 4) break;
        }
        while (opts.size() < 4) opts.add(target.word);
        Collections.shuffle(opts);
        return opts;
    }

    private List<String> wordOptions(String libraryId, Word target) {
        List<String> opts = new ArrayList<>();
        opts.add(target.word);
        for (Word w : repo.randomWords(libraryId, 20)) {
            if (!w.word.equalsIgnoreCase(target.word) && !opts.contains(w.word)) opts.add(w.word);
            if (opts.size() >= 4) break;
        }
        while (opts.size() < 4) opts.add(target.word);
        Collections.shuffle(opts);
        return opts;
    }

    private String randomOtherMeaning(String libraryId, Word target) {
        for (Word w : repo.randomWords(libraryId, 20)) {
            if (!w.word.equalsIgnoreCase(target.word) && w.meaning != null && w.meaning.trim().length() > 0) return w.meaning;
        }
        return "与目标单词无关的释义";
    }

}
