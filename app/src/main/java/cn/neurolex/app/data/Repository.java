package cn.neurolex.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import java.io.BufferedWriter;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import cn.neurolex.app.model.AnswerEvent;
import cn.neurolex.app.model.Library;
import cn.neurolex.app.model.Session;
import cn.neurolex.app.model.Word;
import cn.neurolex.app.model.WordState;
import cn.neurolex.app.fsrs.FsrsScheduler;
import cn.neurolex.app.util.CsvUtils;

public class Repository {
    public static final String LIB_CET4 = "builtin_cet4";
    public static final String LIB_CET6 = "builtin_cet6";
    public static final String LIB_IELTS = "builtin_ielts";

    private final Context context;
    private final NeuroLexDbHelper helper;

    public Repository(Context context) {
        this.context = context.getApplicationContext();
        this.helper = new NeuroLexDbHelper(context);
    }

    public synchronized void ensureBuiltinLibraries(Progress progress) throws Exception {
        String seeded = getSetting("builtin_seed_java_v2", "0");
        ensureLibrary(LIB_CET4, "四级 CET4", "内置 CET4 完整词库", true);
        ensureLibrary(LIB_CET6, "六级 CET6", "内置 CET6 完整词库", true);
        ensureLibrary(LIB_IELTS, "雅思 IELTS", "内置雅思完整词库", true);
        if (!"1".equals(seeded)) {
            importAsset("vocab/cet4_complete.csv", LIB_CET4, progress, "四级 CET4");
            importAsset("vocab/cet6_complete.csv", LIB_CET6, progress, "六级 CET6");
            importAsset("vocab/ielts_complete.csv", LIB_IELTS, progress, "雅思 IELTS");
            setSetting("current_library", LIB_CET4);
            setSetting("builtin_seed_java_v2", "1");
        } else if (getCurrentLibraryId() == null) {
            setSetting("current_library", LIB_CET4);
        }
    }

    public void restoreBuiltins(Progress progress) throws Exception {
        ensureLibrary(LIB_CET4, "四级 CET4", "内置 CET4 完整词库", true);
        ensureLibrary(LIB_CET6, "六级 CET6", "内置 CET6 完整词库", true);
        ensureLibrary(LIB_IELTS, "雅思 IELTS", "内置雅思完整词库", true);
        importAsset("vocab/cet4_complete.csv", LIB_CET4, progress, "四级 CET4");
        importAsset("vocab/cet6_complete.csv", LIB_CET6, progress, "六级 CET6");
        importAsset("vocab/ielts_complete.csv", LIB_IELTS, progress, "雅思 IELTS");
    }

    private void importAsset(String asset, String libraryId, Progress progress, String name) throws Exception {
        if (progress != null) progress.onProgress("初始化 " + name + "...", 0, 0);
        InputStream input = context.getAssets().open(asset);
        importCsvStream(input, libraryId, progress);
    }

    public ImportResult importCsvUri(Uri uri, String libraryId, Progress progress) throws Exception {
        InputStream input = context.getContentResolver().openInputStream(uri);
        if (input == null) throw new IllegalArgumentException("文件无法打开");
        return importCsvStream(input, libraryId, progress);
    }

    public ImportResult importCsvStream(InputStream input, String libraryId, Progress progress) throws Exception {
        ImportResult result = new ImportResult();
        SQLiteDatabase db = helper.getWritableDatabase();
        Set<String> existing = getWordSet(libraryId);
        long now = System.currentTimeMillis();
        List<Word> batch = new ArrayList<>();
        int batchSize = 300;
        CsvUtils.readWords(input, libraryId, word -> {
            result.parsed++;
            String key = word.word.trim().toLowerCase(Locale.ROOT);
            if (existing.contains(key)) {
                result.skipped++;
                return;
            }
            existing.add(key);
            batch.add(word);
            if (batch.size() >= batchSize) {
                insertBatch(db, batch, now);
                result.inserted += batch.size();
                batch.clear();
                if (progress != null) progress.onProgress("正在导入...", result.inserted, result.parsed);
            }
        });
        if (!batch.isEmpty()) {
            insertBatch(db, batch, now);
            result.inserted += batch.size();
            batch.clear();
        }
        result.totalAfter = countWords(libraryId);
        if (progress != null) progress.onProgress("导入完成", result.inserted, result.parsed);
        return result;
    }

    private void insertBatch(SQLiteDatabase db, List<Word> batch, long now) {
        db.beginTransaction();
        try {
            for (Word w : batch) {
                ContentValues v = new ContentValues();
                v.put("library_id", w.libraryId);
                v.put("word", w.word.trim());
                v.put("meaning", w.meaning.trim());
                v.put("example", w.example);
                v.put("tag", w.tag);
                v.put("hints", w.hints);
                v.put("created_at", now);
                v.put("updated_at", now);
                db.insertWithOnConflict("words", null, v, SQLiteDatabase.CONFLICT_IGNORE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private Set<String> getWordSet(String libraryId) {
        Set<String> set = new HashSet<>();
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT word FROM words WHERE library_id=?", new String[]{libraryId});
        try {
            while (c.moveToNext()) set.add(c.getString(0).toLowerCase(Locale.ROOT));
        } finally {
            c.close();
        }
        return set;
    }

    public void exportLibraryCsv(Uri uri, String libraryId) throws Exception {
        OutputStream out = context.getContentResolver().openOutputStream(uri);
        if (out == null) throw new IllegalArgumentException("无法写入文件");
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        writer.write("word,meaning,example,tag,hints,source\n");
        Library lib = getLibrary(libraryId);
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT word,meaning,example,tag,hints FROM words WHERE library_id=? ORDER BY word COLLATE NOCASE", new String[]{libraryId});
        try {
            while (c.moveToNext()) {
                writer.write(CsvUtils.escape(c.getString(0)) + "," + CsvUtils.escape(c.getString(1)) + "," + CsvUtils.escape(c.getString(2)) + "," + CsvUtils.escape(c.getString(3)) + "," + CsvUtils.escape(c.getString(4)) + "," + CsvUtils.escape(lib == null ? libraryId : lib.name) + "\n");
            }
        } finally {
            c.close();
            writer.flush();
            writer.close();
        }
    }

    public String getCurrentLibraryId() {
        String id = getSetting("current_library", null);
        if (id == null || getLibrary(id) == null) {
            List<Library> libs = getLibraries();
            if (libs.isEmpty()) return null;
            id = libs.get(0).id;
            setSetting("current_library", id);
        }
        return id;
    }

    public void setCurrentLibrary(String id) { setSetting("current_library", id); }

    public Library getCurrentLibrary() { return getLibrary(getCurrentLibraryId()); }

    public List<Library> getLibraries() {
        List<Library> list = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT id,name,description,built_in FROM libraries ORDER BY built_in DESC, name", null);
        try {
            while (c.moveToNext()) {
                Library l = new Library(c.getString(0), c.getString(1), c.getString(2), c.getInt(3) == 1);
                l.wordCount = countWords(l.id);
                list.add(l);
            }
        } finally { c.close(); }
        return list;
    }

    public Library getLibrary(String id) {
        if (id == null) return null;
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT id,name,description,built_in FROM libraries WHERE id=?", new String[]{id});
        try {
            if (c.moveToFirst()) {
                Library l = new Library(c.getString(0), c.getString(1), c.getString(2), c.getInt(3) == 1);
                l.wordCount = countWords(l.id);
                return l;
            }
            return null;
        } finally { c.close(); }
    }

    public Library createLibrary(String name, String description) {
        String id = "lib_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        ensureLibrary(id, name, description, false);
        setCurrentLibrary(id);
        return getLibrary(id);
    }

    public void ensureLibrary(String id, String name, String description, boolean builtIn) {
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("id", id);
        v.put("name", name);
        v.put("description", description);
        v.put("built_in", builtIn ? 1 : 0);
        v.put("created_at", now);
        v.put("updated_at", now);
        helper.getWritableDatabase().insertWithOnConflict("libraries", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public void renameLibrary(String id, String name, String description) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("description", description);
        v.put("updated_at", System.currentTimeMillis());
        helper.getWritableDatabase().update("libraries", v, "id=?", new String[]{id});
    }

    public void deleteLibrary(String id) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("answer_events", "library_id=?", new String[]{id});
            db.delete("sessions", "library_id=?", new String[]{id});
            db.delete("word_state", "library_id=?", new String[]{id});
            db.delete("words", "library_id=?", new String[]{id});
            db.delete("libraries", "id=?", new String[]{id});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        if (id.equals(getSetting("current_library", ""))) {
            List<Library> libs = getLibraries();
            if (!libs.isEmpty()) setCurrentLibrary(libs.get(0).id);
        }
    }

    public int countWords(String libraryId) {
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM words WHERE library_id=?", new String[]{libraryId});
        try { return c.moveToFirst() ? c.getInt(0) : 0; } finally { c.close(); }
    }

    public List<Word> searchWords(String libraryId, String query, int limit, int offset) {
        List<Word> list = new ArrayList<>();
        String q = query == null ? "" : query.trim();
        String sql;
        String[] args;
        if (q.isEmpty()) {
            sql = "SELECT id,library_id,word,meaning,example,tag,hints FROM words WHERE library_id=? ORDER BY word COLLATE NOCASE LIMIT ? OFFSET ?";
            args = new String[]{libraryId, String.valueOf(limit), String.valueOf(offset)};
        } else {
            sql = "SELECT id,library_id,word,meaning,example,tag,hints FROM words WHERE library_id=? AND (word LIKE ? OR meaning LIKE ? OR tag LIKE ?) ORDER BY word COLLATE NOCASE LIMIT ? OFFSET ?";
            String like = "%" + q + "%";
            args = new String[]{libraryId, like, like, like, String.valueOf(limit), String.valueOf(offset)};
        }
        Cursor c = helper.getReadableDatabase().rawQuery(sql, args);
        try {
            while (c.moveToNext()) list.add(readWord(c));
        } finally { c.close(); }
        return list;
    }

    public int countSearchWords(String libraryId, String query) {
        String q = query == null ? "" : query.trim();
        Cursor c;
        if (q.isEmpty()) c = helper.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM words WHERE library_id=?", new String[]{libraryId});
        else {
            String like = "%" + q + "%";
            c = helper.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM words WHERE library_id=? AND (word LIKE ? OR meaning LIKE ? OR tag LIKE ?)", new String[]{libraryId, like, like, like});
        }
        try { return c.moveToFirst() ? c.getInt(0) : 0; } finally { c.close(); }
    }

    public Word getWordById(long id) {
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT id,library_id,word,meaning,example,tag,hints FROM words WHERE id=?", new String[]{String.valueOf(id)});
        try { return c.moveToFirst() ? readWord(c) : null; } finally { c.close(); }
    }

    public Word getWord(String libraryId, String word) {
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT id,library_id,word,meaning,example,tag,hints FROM words WHERE library_id=? AND word=? COLLATE NOCASE", new String[]{libraryId, word});
        try { return c.moveToFirst() ? readWord(c) : null; } finally { c.close(); }
    }

    public long saveWord(Word w) {
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("library_id", w.libraryId);
        v.put("word", w.word.trim());
        v.put("meaning", w.meaning.trim());
        v.put("example", w.example);
        v.put("tag", w.tag);
        v.put("hints", w.hints);
        v.put("updated_at", now);
        if (w.id > 0) {
            helper.getWritableDatabase().update("words", v, "id=?", new String[]{String.valueOf(w.id)});
            return w.id;
        } else {
            v.put("created_at", now);
            return helper.getWritableDatabase().insertWithOnConflict("words", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        }
    }

    public void deleteWord(long id) {
        Word w = getWordById(id);
        if (w != null) helper.getWritableDatabase().delete("word_state", "library_id=? AND word=?", new String[]{w.libraryId, w.word});
        helper.getWritableDatabase().delete("words", "id=?", new String[]{String.valueOf(id)});
    }

    private Word readWord(Cursor c) {
        Word w = new Word();
        w.id = c.getLong(0);
        w.libraryId = c.getString(1);
        w.word = c.getString(2);
        w.meaning = c.getString(3);
        w.example = c.getString(4);
        w.tag = c.getString(5);
        w.hints = c.getString(6);
        return w;
    }

    public List<Word> allWords(String libraryId, int limit) {
        return queryWords("SELECT id,library_id,word,meaning,example,tag,hints FROM words WHERE library_id=? ORDER BY word COLLATE NOCASE LIMIT ?", new String[]{libraryId, String.valueOf(limit)});
    }

    public List<Word> randomWords(String libraryId, int limit) {
        return queryWords("SELECT id,library_id,word,meaning,example,tag,hints FROM words WHERE library_id=? ORDER BY RANDOM() LIMIT ?", new String[]{libraryId, String.valueOf(limit)});
    }

    public List<Word> dueWords(String libraryId, int limit) {
        long now = System.currentTimeMillis();
        return queryWords("SELECT w.id,w.library_id,w.word,w.meaning,w.example,w.tag,w.hints FROM words w LEFT JOIN word_state s ON w.library_id=s.library_id AND w.word=s.word WHERE w.library_id=? AND (s.due_at IS NULL OR s.due_at<=?) ORDER BY COALESCE(s.due_at,0), RANDOM() LIMIT ?", new String[]{libraryId, String.valueOf(now), String.valueOf(limit)});
    }

    public List<Word> wrongWords(String libraryId, int limit) {
        return queryWords("SELECT w.id,w.library_id,w.word,w.meaning,w.example,w.tag,w.hints FROM words w JOIN word_state s ON w.library_id=s.library_id AND w.word=s.word WHERE w.library_id=? AND s.wrong=1 ORDER BY s.last_reviewed_at DESC LIMIT ?", new String[]{libraryId, String.valueOf(limit)});
    }

    public List<Word> newWords(String libraryId, int limit) {
        return queryWords("SELECT w.id,w.library_id,w.word,w.meaning,w.example,w.tag,w.hints FROM words w LEFT JOIN word_state s ON w.library_id=s.library_id AND w.word=s.word WHERE w.library_id=? AND s.word IS NULL ORDER BY RANDOM() LIMIT ?", new String[]{libraryId, String.valueOf(limit)});
    }

    private List<Word> queryWords(String sql, String[] args) {
        List<Word> list = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery(sql, args);
        try { while (c.moveToNext()) list.add(readWord(c)); } finally { c.close(); }
        return list;
    }

    public WordState getState(String libraryId, String word) {
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT library_id,word,stability,difficulty,reps,lapses,due_at,last_reviewed_at,mastery,wrong FROM word_state WHERE library_id=? AND word=? COLLATE NOCASE", new String[]{libraryId, word});
        try {
            if (c.moveToFirst()) {
                WordState s = new WordState();
                s.libraryId = c.getString(0); s.word = c.getString(1); s.stability = c.getDouble(2); s.difficulty = c.getDouble(3); s.reps = c.getInt(4); s.lapses = c.getInt(5); s.dueAt = c.getLong(6); s.lastReviewedAt = c.getLong(7); s.mastery = c.getDouble(8); s.wrong = c.getInt(9) == 1;
                return s;
            }
        } finally { c.close(); }
        WordState s = new WordState();
        s.libraryId = libraryId; s.word = word; s.stability = 0; s.difficulty = 5; s.mastery = 0; s.dueAt = 0; s.wrong = false;
        return s;
    }

    public void updateState(String libraryId, String word, int rating) {
        WordState s = getState(libraryId, word);
        long now = System.currentTimeMillis();
        FsrsScheduler.apply(s, rating, now);
        saveState(s);
    }

    private void saveState(WordState s) {
        ContentValues v = new ContentValues();
        v.put("library_id", s.libraryId); v.put("word", s.word); v.put("stability", s.stability); v.put("difficulty", s.difficulty); v.put("reps", s.reps); v.put("lapses", s.lapses); v.put("due_at", s.dueAt); v.put("last_reviewed_at", s.lastReviewedAt); v.put("mastery", s.mastery); v.put("wrong", s.wrong ? 1 : 0);
        helper.getWritableDatabase().insertWithOnConflict("word_state", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public String startSession(String libraryId, String libraryName, String mode) {
        String id = "s_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 6);
        ContentValues v = new ContentValues();
        v.put("id", id); v.put("library_id", libraryId); v.put("library_name", libraryName); v.put("mode", mode); v.put("start_time", System.currentTimeMillis()); v.put("status", "running");
        helper.getWritableDatabase().insert("sessions", null, v);
        return id;
    }

    public void finishSession(String id, String status) {
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT start_time FROM sessions WHERE id=?", new String[]{id});
        long start = System.currentTimeMillis();
        try { if (c.moveToFirst()) start = c.getLong(0); } finally { c.close(); }
        Cursor cc = helper.getReadableDatabase().rawQuery("SELECT COUNT(*), SUM(CASE WHEN correct=1 THEN 1 ELSE 0 END) FROM answer_events WHERE session_id=?", new String[]{id});
        int total = 0, correct = 0;
        try { if (cc.moveToFirst()) { total = cc.getInt(0); correct = cc.getInt(1); } } finally { cc.close(); }
        long end = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("end_time", end); v.put("duration_seconds", Math.max(1, (end - start) / 1000)); v.put("total_questions", total); v.put("correct_count", correct); v.put("wrong_count", Math.max(0, total - correct)); v.put("status", status);
        helper.getWritableDatabase().update("sessions", v, "id=?", new String[]{id});
    }

    public void saveAnswerEvent(AnswerEvent e) {
        ContentValues v = new ContentValues();
        v.put("session_id", e.sessionId); v.put("time", e.time); v.put("library_id", e.libraryId); v.put("word", e.word); v.put("meaning", e.meaning); v.put("task_type", e.taskType); v.put("prompt", e.prompt); v.put("user_answer", e.userAnswer); v.put("correct_answer", e.correctAnswer); v.put("correct", e.correct ? 1 : 0); v.put("response_time_ms", e.responseTimeMs); v.put("before_stability", e.beforeStability); v.put("after_stability", e.afterStability); v.put("before_difficulty", e.beforeDifficulty); v.put("after_difficulty", e.afterDifficulty);
        helper.getWritableDatabase().insert("answer_events", null, v);
    }

    public Stats getStats(String libraryId) {
        Stats s = new Stats();
        s.wordCount = countWords(libraryId);
        long now = System.currentTimeMillis();
        s.dueToday = scalarInt("SELECT COUNT(*) FROM words w LEFT JOIN word_state st ON w.library_id=st.library_id AND w.word=st.word WHERE w.library_id=? AND (st.due_at IS NULL OR st.due_at<=?)", new String[]{libraryId, String.valueOf(now)});
        s.wrongCount = scalarInt("SELECT COUNT(*) FROM word_state WHERE library_id=? AND wrong=1", new String[]{libraryId});
        s.touchedCount = scalarInt("SELECT COUNT(*) FROM word_state WHERE library_id=? AND reps>0", new String[]{libraryId});
        s.sessionCount = scalarInt("SELECT COUNT(*) FROM sessions WHERE library_id=? AND status!='running'", new String[]{libraryId});
        s.totalMinutes = scalarInt("SELECT COALESCE(SUM(duration_seconds),0)/60 FROM sessions WHERE library_id=?", new String[]{libraryId});
        s.averageMastery = scalarDouble("SELECT COALESCE(AVG(mastery),0) FROM word_state WHERE library_id=?", new String[]{libraryId});
        double total = scalarDouble("SELECT COUNT(*) FROM answer_events WHERE library_id=?", new String[]{libraryId});
        double correct = scalarDouble("SELECT COUNT(*) FROM answer_events WHERE library_id=? AND correct=1", new String[]{libraryId});
        s.accuracy = total <= 0 ? 0 : correct / total;
        return s;
    }

    private int scalarInt(String sql, String[] args) {
        Cursor c = helper.getReadableDatabase().rawQuery(sql, args);
        try { return c.moveToFirst() ? c.getInt(0) : 0; } finally { c.close(); }
    }
    private double scalarDouble(String sql, String[] args) {
        Cursor c = helper.getReadableDatabase().rawQuery(sql, args);
        try { return c.moveToFirst() ? c.getDouble(0) : 0; } finally { c.close(); }
    }

    public List<Session> getSessions(String libraryId, int limit) {
        List<Session> list = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT id,library_id,library_name,mode,start_time,end_time,total_questions,correct_count,wrong_count,status FROM sessions WHERE library_id=? AND status!='running' ORDER BY start_time DESC LIMIT ?", new String[]{libraryId, String.valueOf(limit)});
        try {
            while (c.moveToNext()) {
                Session s = new Session();
                s.id = c.getString(0); s.libraryId = c.getString(1); s.libraryName = c.getString(2); s.mode = c.getString(3); s.startTime = c.getLong(4); s.endTime = c.getLong(5); s.totalQuestions = c.getInt(6); s.correctCount = c.getInt(7); s.wrongCount = c.getInt(8); s.status = c.getString(9);
                list.add(s);
            }
        } finally { c.close(); }
        return list;
    }

    public List<AnswerEvent> getRecentEvents(String libraryId, int limit) {
        List<AnswerEvent> list = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT time,word,meaning,task_type,user_answer,correct_answer,correct,response_time_ms FROM answer_events WHERE library_id=? ORDER BY time DESC LIMIT ?", new String[]{libraryId, String.valueOf(limit)});
        try {
            while (c.moveToNext()) {
                AnswerEvent e = new AnswerEvent();
                e.time = c.getLong(0); e.word = c.getString(1); e.meaning = c.getString(2); e.taskType = c.getString(3); e.userAnswer = c.getString(4); e.correctAnswer = c.getString(5); e.correct = c.getInt(6) == 1; e.responseTimeMs = c.getLong(7);
                list.add(e);
            }
        } finally { c.close(); }
        return list;
    }

    public void deleteSession(String id) {
        helper.getWritableDatabase().delete("answer_events", "session_id=?", new String[]{id});
        helper.getWritableDatabase().delete("sessions", "id=?", new String[]{id});
    }

    public String getSetting(String key, String def) {
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT value FROM settings WHERE key=?", new String[]{key});
        try { return c.moveToFirst() ? c.getString(0) : def; } finally { c.close(); }
    }
    public void setSetting(String key, String value) {
        ContentValues v = new ContentValues(); v.put("key", key); v.put("value", value);
        helper.getWritableDatabase().insertWithOnConflict("settings", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public interface Progress { void onProgress(String message, int done, int total); }
}
