package cn.neurolex.app.model;

public class AnswerEvent {
    public String sessionId;
    public long time;
    public String libraryId;
    public String word;
    public String meaning;
    public String taskType;
    public String prompt;
    public String userAnswer;
    public String correctAnswer;
    public boolean correct;
    public long responseTimeMs;
    public double beforeStability;
    public double afterStability;
    public double beforeDifficulty;
    public double afterDifficulty;
}
