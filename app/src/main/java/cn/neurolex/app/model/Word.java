package cn.neurolex.app.model;

public class Word {
    public long id;
    public String libraryId;
    public String word;
    public String meaning;
    public String example;
    public String tag;
    public String hints;

    public Word() {}

    public Word(String libraryId, String word, String meaning, String example, String tag, String hints) {
        this.libraryId = libraryId;
        this.word = word;
        this.meaning = meaning;
        this.example = example;
        this.tag = tag;
        this.hints = hints;
    }
}
