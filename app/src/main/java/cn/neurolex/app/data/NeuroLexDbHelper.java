package cn.neurolex.app.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class NeuroLexDbHelper extends SQLiteOpenHelper {
    public static final String DB_NAME = "neurolex_native.db";
    public static final int DB_VERSION = 1;

    public NeuroLexDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE libraries (" +
                "id TEXT PRIMARY KEY," +
                "name TEXT NOT NULL," +
                "description TEXT," +
                "built_in INTEGER DEFAULT 0," +
                "created_at INTEGER," +
                "updated_at INTEGER)");
        db.execSQL("CREATE TABLE words (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "library_id TEXT NOT NULL," +
                "word TEXT NOT NULL," +
                "meaning TEXT NOT NULL," +
                "example TEXT," +
                "tag TEXT," +
                "hints TEXT," +
                "created_at INTEGER," +
                "updated_at INTEGER," +
                "UNIQUE(library_id, word COLLATE NOCASE))");
        db.execSQL("CREATE INDEX idx_words_library ON words(library_id)");
        db.execSQL("CREATE INDEX idx_words_lookup ON words(library_id, word COLLATE NOCASE)");
        db.execSQL("CREATE TABLE word_state (" +
                "library_id TEXT NOT NULL," +
                "word TEXT NOT NULL," +
                "stability REAL DEFAULT 0," +
                "difficulty REAL DEFAULT 5," +
                "reps INTEGER DEFAULT 0," +
                "lapses INTEGER DEFAULT 0," +
                "due_at INTEGER DEFAULT 0," +
                "last_reviewed_at INTEGER DEFAULT 0," +
                "mastery REAL DEFAULT 0," +
                "wrong INTEGER DEFAULT 0," +
                "PRIMARY KEY(library_id, word COLLATE NOCASE))");
        db.execSQL("CREATE INDEX idx_state_due ON word_state(library_id, due_at)");
        db.execSQL("CREATE TABLE sessions (" +
                "id TEXT PRIMARY KEY," +
                "library_id TEXT," +
                "library_name TEXT," +
                "mode TEXT," +
                "start_time INTEGER," +
                "end_time INTEGER," +
                "duration_seconds INTEGER," +
                "total_questions INTEGER," +
                "correct_count INTEGER," +
                "wrong_count INTEGER," +
                "status TEXT)");
        db.execSQL("CREATE INDEX idx_sessions_library_time ON sessions(library_id, start_time DESC)");
        db.execSQL("CREATE TABLE answer_events (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "session_id TEXT," +
                "time INTEGER," +
                "library_id TEXT," +
                "word TEXT," +
                "meaning TEXT," +
                "task_type TEXT," +
                "prompt TEXT," +
                "user_answer TEXT," +
                "correct_answer TEXT," +
                "correct INTEGER," +
                "response_time_ms INTEGER," +
                "before_stability REAL," +
                "after_stability REAL," +
                "before_difficulty REAL," +
                "after_difficulty REAL)");
        db.execSQL("CREATE INDEX idx_events_library_time ON answer_events(library_id, time DESC)");
        db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS answer_events");
        db.execSQL("DROP TABLE IF EXISTS sessions");
        db.execSQL("DROP TABLE IF EXISTS word_state");
        db.execSQL("DROP TABLE IF EXISTS words");
        db.execSQL("DROP TABLE IF EXISTS libraries");
        db.execSQL("DROP TABLE IF EXISTS settings");
        onCreate(db);
    }
}
