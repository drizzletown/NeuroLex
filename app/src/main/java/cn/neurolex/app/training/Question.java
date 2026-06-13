package cn.neurolex.app.training;

import java.util.ArrayList;
import java.util.List;

import cn.neurolex.app.model.Word;

public class Question {
    public String type;
    public Word target;
    public String prompt;
    public List<String> options = new ArrayList<>();
    public int correctIndex = -1;
    public String correctText;
    public String displayExample;
    public String groupName;
    public String groupReason;
    public String groupPreview;
    public List<Word> groupWords = new ArrayList<>();
    public long startTime;
}
