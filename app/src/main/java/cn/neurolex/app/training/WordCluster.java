package cn.neurolex.app.training;

import java.util.ArrayList;
import java.util.List;

import cn.neurolex.app.model.Word;

public class WordCluster {
    public String id;
    public String name;
    public String reason;
    public List<Word> words = new ArrayList<>();

    public WordCluster(String id, String name, String reason) {
        this.id = id;
        this.name = name;
        this.reason = reason;
    }

    public String preview(int max) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.size() && i < max; i++) {
            if (i > 0) sb.append("、");
            sb.append(words.get(i).word);
        }
        if (words.size() > max) sb.append(" 等").append(words.size()).append("词");
        return sb.toString();
    }
}
