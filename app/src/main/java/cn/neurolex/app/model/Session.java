package cn.neurolex.app.model;

import java.util.ArrayList;
import java.util.List;

public class Session {
    public String id;
    public String libraryId;
    public String libraryName;
    public String mode;
    public long startTime;
    public long endTime;
    public int totalQuestions;
    public int correctCount;
    public int wrongCount;
    public String status;
    public final List<String> touchedWords = new ArrayList<>();
    public final List<String> wrongWords = new ArrayList<>();
}
