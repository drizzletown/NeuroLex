package cn.neurolex.app.model;

public class Library {
    public String id;
    public String name;
    public String description;
    public boolean builtIn;
    public int wordCount;

    public Library(String id, String name, String description, boolean builtIn) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.builtIn = builtIn;
    }
}
