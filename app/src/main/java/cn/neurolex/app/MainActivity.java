package cn.neurolex.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import cn.neurolex.app.data.ImportResult;
import cn.neurolex.app.data.Repository;
import cn.neurolex.app.data.Stats;
import cn.neurolex.app.model.AnswerEvent;
import cn.neurolex.app.model.Library;
import cn.neurolex.app.model.Session;
import cn.neurolex.app.model.Word;
import cn.neurolex.app.model.WordState;
import cn.neurolex.app.training.Question;
import cn.neurolex.app.training.WordCluster;
import cn.neurolex.app.training.TrainingEngine;
import cn.neurolex.app.util.TimeText;
import cn.neurolex.app.util.Ui;

public class MainActivity extends Activity {
    private static final int REQ_IMPORT = 1001;
    private static final int REQ_EXPORT = 1002;

    private Repository repo;
    private TrainingEngine trainingEngine;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String pendingAutoSpeak;
    private ExecutorService executor;

    private LinearLayout root;
    private LinearLayout header;
    private FrameLayout contentFrame;
    private LinearLayout nav;
    private String screen = "home";

    private String librarySearch = "";
    private int libraryPage = 0;
    private int pageSize = 50;
    private boolean wordListExpanded = false;
    private String pendingImportLibraryId;
    private String pendingExportLibraryId;

    private String sessionId;
    private String trainingMode;
    private int questionIndex;
    private int maxQuestions = 20;
    private Question currentQuestion;
    private AnswerEvent pendingEvent;
    private boolean dueListExpanded = false;
    private boolean groupListExpanded = false;

    private List<MatchCard> matchCards = new ArrayList<>();
    private int matchSelectedIndex = -1;
    private int matchPairsDone = 0;
    private String matchMessage = "";
    private long matchTurnStartTime = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        repo = new Repository(this);
        trainingEngine = new TrainingEngine(repo);
        executor = Executors.newSingleThreadExecutor();
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.US);
                ttsReady = true;
                if (pendingAutoSpeak != null) {
                    String word = pendingAutoSpeak;
                    pendingAutoSpeak = null;
                    speak(word);
                }
            }
        });
        showLoading("正在初始化内置词库...");
        executor.execute(() -> {
            try {
                repo.ensureBuiltinLibraries((message, done, total) -> runOnUiThread(() -> showLoading(message + (done > 0 ? " " + done : ""))));
                runOnUiThread(() -> renderBase("home"));
            } catch (Exception e) {
                runOnUiThread(() -> Ui.alert(this, "初始化失败", e.getMessage()));
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (tts != null) tts.shutdown();
        if (executor != null) executor.shutdownNow();
    }

    private void showLoading(String message) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 20));
        ProgressBar pb = new ProgressBar(this);
        TextView tv = Ui.text(this, message, 15, Ui.TEXT, Typeface.NORMAL);
        tv.setGravity(Gravity.CENTER);
        box.addView(pb);
        box.addView(tv);
        setContentView(box);
    }

    private void renderBase(String target) {
        screen = target;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 10));
        header.setBackground(Ui.panelDrawable(0xfff8fbff, 0, 0xffdbeafe, 1));
        contentFrame = new FrameLayout(this);
        contentFrame.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
        nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 10));
        nav.setBackgroundColor(Ui.BG);
        root.addView(header);
        root.addView(contentFrame);
        root.addView(nav);
        setContentView(root);
        refreshHeader();
        refreshNav();
        navigate(target);
    }

    private void refreshHeader() {
        header.removeAllViews();
        Library lib = repo.getCurrentLibrary();
        LinearLayout row = Ui.row(this);
        TextView title = Ui.text(this, "NeuroLex", 24, Ui.TEXT, Typeface.BOLD);
        TextView sub = Ui.text(this, "英语单词认知舱", 12, Ui.MUTED, Typeface.BOLD);
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.addView(title);
        titleBox.addView(sub);
        row.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1));
        TextView current = Ui.badge(this, lib == null ? "未选词库" : lib.name, Ui.SOFT_BLUE, Ui.BLUE_DARK);
        row.addView(current);
        header.addView(row);
    }

    private void refreshNav() {
        nav.removeAllViews();
        addNav("首页", "home");
        addNav("训练", "train");
        addNav("词库", "library");
        addNav("记录", "records");
        addNav("帮助", "help");
    }

    private void addNav(String text, String key) {
        Button b = Ui.navButton(this, text, key.equals(screen));
        b.setOnClickListener(v -> navigate(key));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1);
        lp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        nav.addView(b, lp);
    }

    private ScrollView screenScroll() {
        contentFrame.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 80));
        sv.addView(box);
        contentFrame.addView(sv);
        sv.setTag(box);
        return sv;
    }

    private LinearLayout body(ScrollView sv) { return (LinearLayout) sv.getTag(); }

    private void navigate(String key) {
        screen = key;
        refreshHeader();
        refreshNav();
        if ("home".equals(key)) renderHome();
        else if ("train".equals(key)) renderTrain();
        else if ("library".equals(key)) renderLibrary();
        else if ("records".equals(key)) renderRecords();
        else renderHelp();
    }

    private void renderHome() {
        ScrollView sv = screenScroll();
        LinearLayout box = body(sv);
        Library lib = repo.getCurrentLibrary();
        if (lib == null) { box.addView(Ui.text(this, "暂无词库，请先创建或恢复内置词库。", 15, Ui.TEXT, Typeface.BOLD)); return; }
        Stats s = repo.getStats(lib.id);
        LinearLayout stats = Ui.softCard(this, Ui.SOFT_BLUE, 0xffbfdbfe);
        stats.addView(Ui.text(this, "✦ 今日状态 · " + lib.name, 16, Ui.TEXT, Typeface.BOLD));
        LinearLayout grid = Ui.row(this);
        grid.addView(statBox("今日复习", String.valueOf(s.dueToday)), new LinearLayout.LayoutParams(0, -2, 1));
        grid.addView(statBox("训练次数", String.valueOf(s.sessionCount)), new LinearLayout.LayoutParams(0, -2, 1));
        grid.addView(statBox("累计分钟", String.valueOf(s.totalMinutes)), new LinearLayout.LayoutParams(0, -2, 1));
        grid.addView(statBox("平均掌握", Math.round(s.averageMastery * 100) + "%"), new LinearLayout.LayoutParams(0, -2, 1));
        stats.addView(grid);
        box.addView(stats);

        LinearLayout tasks = Ui.softCard(this, Ui.SOFT_PURPLE, 0xffddd6fe);
        tasks.addView(Ui.text(this, "⚡ 今日学习任务", 16, Ui.TEXT, Typeface.BOLD));
        Button due = Ui.primaryButton(this, "到期复习 · " + s.dueToday);
        due.setOnClickListener(v -> startTraining("due"));
        Button wrong = Ui.button(this, "错题修复 · " + s.wrongCount);
        wrong.setOnClickListener(v -> startTraining("wrong"));
        Button fresh = Ui.button(this, "新词预检");
        fresh.setOnClickListener(v -> startTraining("new"));
        tasks.addView(due, compactButtonLp());
        tasks.addView(wrong, compactButtonLp());
        tasks.addView(fresh, compactButtonLp());
        box.addView(tasks);
    }

    private LinearLayout.LayoutParams compactButtonLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 40));
        lp.setMargins(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        return lp;
    }

    private LinearLayout statBox(String name, String value) {
        int fill = Ui.SOFT_BLUE;
        int accent = Ui.BLUE;
        if (name.contains("训练")) { fill = Ui.SOFT_PURPLE; accent = Ui.PURPLE; }
        else if (name.contains("分钟")) { fill = Ui.SOFT_GREEN; accent = Ui.GREEN; }
        else if (name.contains("掌握")) { fill = Ui.SOFT_AMBER; accent = Ui.AMBER; }
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
        b.setBackground(Ui.panelDrawable(fill, Ui.dp(this, 16), 0x20ffffff, 0));
        TextView v = Ui.text(this, value, 18, accent, Typeface.BOLD);
        v.setGravity(Gravity.CENTER);
        TextView n = Ui.text(this, name, 11, Ui.MUTED, Typeface.BOLD);
        n.setGravity(Gravity.CENTER);
        b.addView(v); b.addView(n);
        return b;
    }

    private void renderTrain() {
        ScrollView sv = screenScroll();
        LinearLayout box = body(sv);
        Library lib = repo.getCurrentLibrary();
        if (lib == null) return;
        LinearLayout modes = Ui.softCard(this, Ui.SOFT_BLUE, 0xffbfdbfe);
        modes.addView(Ui.text(this, "🚀 训练舱 · " + lib.name, 16, Ui.TEXT, Typeface.BOLD));
        String[][] arr = {
                {"自适应", "adaptive"}, {"错题", "wrong"}, {"新词", "new"}, {"消消乐", "match"},
                {"英→中", "en2cn"}, {"中→英", "cn2en"}, {"听音", "listening"}, {"辨析", "discrimination"}
        };
        for (int i = 0; i < arr.length; i += 2) {
            LinearLayout row = Ui.row(this);
            row.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
            for (int j = i; j < i + 2 && j < arr.length; j++) {
                String label = arr[j][0], key = arr[j][1];
                Button b = "自适应".equals(label) ? Ui.primaryButton(this, label) : Ui.button(this, label);
                b.setOnClickListener(v -> startTraining(key));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1);
                lp.setMargins(Ui.dp(this, 5), 0, Ui.dp(this, 5), 0);
                row.addView(b, lp);
            }
            modes.addView(row);
        }
        box.addView(modes);

        LinearLayout due = Ui.softCard(this, Ui.SOFT_AMBER, 0xfffde68a);
        Button toggle = Ui.button(this, (dueListExpanded ? "收起" : "展开") + "：当前最该复习");
        toggle.setOnClickListener(v -> { dueListExpanded = !dueListExpanded; renderTrain(); });
        due.addView(toggle);
        if (dueListExpanded) {
            List<Word> ws = repo.dueWords(lib.id, 20);
            if (ws.isEmpty()) due.addView(Ui.text(this, "暂无到期词。", 13, Ui.MUTED, Typeface.NORMAL));
            for (Word w : ws) due.addView(Ui.text(this, w.word + "  ·  " + w.meaning, 13, Ui.TEXT, Typeface.NORMAL));
        }
        box.addView(due);
    }

    private void startTraining(String mode) {
        Library lib = repo.getCurrentLibrary();
        if (lib == null || lib.wordCount == 0) { Ui.alert(this, "无法训练", "当前词库没有单词。"); return; }
        trainingMode = mode;
        questionIndex = 0;
        maxQuestions = "match".equals(mode) ? 6 : 20;
        sessionId = repo.startSession(lib.id, lib.name, mode);
        if ("match".equals(mode)) {
            if (!initMatchGame(lib)) {
                repo.finishSession(sessionId, "abandoned");
                sessionId = null;
                Ui.alert(this, "无法开始", "当前词库至少需要 2 个不同单词才能进行消消乐训练。");
                navigate("train");
                return;
            }
            renderMatchGame();
        } else {
            showNextQuestion();
        }
    }

    private boolean initMatchGame(Library lib) {
        matchCards.clear();
        matchSelectedIndex = -1;
        matchPairsDone = 0;
        matchMessage = "";
        matchTurnStartTime = System.currentTimeMillis();
        List<Word> source = new ArrayList<>();
        source.addAll(repo.dueWords(lib.id, 30));
        source.addAll(repo.randomWords(lib.id, 60));
        List<Word> picked = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Word w : source) {
            if (w == null || w.word == null || w.meaning == null) continue;
            String key = w.word.trim().toLowerCase(Locale.ROOT);
            if (key.length() == 0 || seen.contains(key)) continue;
            seen.add(key);
            picked.add(w);
            if (picked.size() >= 6) break;
        }
        if (picked.size() < 2) return false;
        for (Word w : picked) {
            matchCards.add(new MatchCard(w, true));
            matchCards.add(new MatchCard(w, false));
        }
        Collections.shuffle(matchCards);
        maxQuestions = picked.size();
        return true;
    }

    private void renderMatchGame() {
        Library lib = repo.getCurrentLibrary();
        contentFrame.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 80));
        sv.addView(box);
        contentFrame.addView(sv);

        LinearLayout card = Ui.softCard(this, Ui.CARD, 0xffcbd5e1);
        card.addView(Ui.text(this, "消消乐 · " + (lib == null ? "当前词库" : lib.name), 18, Ui.TEXT, Typeface.BOLD));
        card.addView(Ui.text(this, "点击英文和对应中文释义配对。答错会进入错题。", 12, Ui.MUTED, Typeface.NORMAL));
        card.addView(Ui.text(this, "已完成 " + matchPairsDone + " / " + maxQuestions, 13, Ui.BLUE_DARK, Typeface.BOLD));
        if (matchMessage != null && matchMessage.length() > 0) {
            int c = matchMessage.startsWith("配对成功") ? Ui.GREEN : Ui.AMBER;
            card.addView(Ui.text(this, matchMessage, 13, c, Typeface.BOLD));
        }

        for (int i = 0; i < matchCards.size(); i += 3) {
            LinearLayout row = Ui.row(this);
            for (int j = i; j < i + 3 && j < matchCards.size(); j++) {
                final int idx = j;
                MatchCard mc = matchCards.get(j);
                Button b = Ui.button(this, mc.matched ? "✓" : mc.text());
                b.setTextSize(mc.isWord ? 13 : 11);
                b.setGravity(Gravity.CENTER);
                b.setEnabled(!mc.matched);
                if (mc.matched) {
                    b.setTextColor(Ui.GREEN);
                    b.setBackground(Ui.chipDrawable(Ui.SOFT_GREEN, Ui.dp(this, 14), 0xffbbf7d0, 1));
                } else if (idx == matchSelectedIndex) {
                    b.setTextColor(Ui.BLUE_DARK);
                    b.setBackground(Ui.chipDrawable(Ui.SOFT_BLUE, Ui.dp(this, 14), 0xff93c5fd, 1));
                }
                b.setOnClickListener(v -> onMatchCardClick(idx));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 70), 1);
                lp.setMargins(Ui.dp(this, 3), Ui.dp(this, 4), Ui.dp(this, 3), Ui.dp(this, 4));
                row.addView(b, lp);
            }
            card.addView(row);
        }
        Button end = Ui.dangerButton(this, "结束");
        end.setOnClickListener(v -> finishTraining("abandoned"));
        card.addView(end);
        box.addView(card);
    }

    private void onMatchCardClick(int index) {
        if (index < 0 || index >= matchCards.size()) return;
        MatchCard current = matchCards.get(index);
        if (current.matched) return;
        if (matchSelectedIndex < 0) {
            matchSelectedIndex = index;
            matchMessage = "已选择：" + current.text();
            renderMatchGame();
            return;
        }
        if (matchSelectedIndex == index) {
            matchSelectedIndex = -1;
            matchMessage = "";
            renderMatchGame();
            return;
        }
        MatchCard first = matchCards.get(matchSelectedIndex);
        boolean ok = sameWord(first.word, current.word) && first.isWord != current.isWord;
        if (ok) {
            first.matched = true;
            current.matched = true;
            matchPairsDone++;
            saveMatchReview(first.word, true, first.text() + " / " + current.text(), first.word.word + " / " + first.word.meaning, 3);
            matchMessage = "配对成功：" + first.word.word;
        } else {
            saveMatchReview(first.word, false, first.text() + " / " + current.text(), first.word.word + " / " + first.word.meaning, 1);
            if (!sameWord(first.word, current.word)) {
                repo.updateState(current.word.libraryId, current.word.word, 1);
            }
            matchMessage = "配对错误，已加入错题：" + first.word.word + (sameWord(first.word, current.word) ? "" : " / " + current.word.word);
        }
        matchSelectedIndex = -1;
        matchTurnStartTime = System.currentTimeMillis();
        if (matchPairsDone >= maxQuestions) finishTraining("completed");
        else renderMatchGame();
    }

    private boolean sameWord(Word a, Word b) {
        if (a == null || b == null || a.word == null || b.word == null) return false;
        return a.libraryId.equals(b.libraryId) && a.word.equalsIgnoreCase(b.word);
    }

    private void saveMatchReview(Word target, boolean correct, String userAnswer, String correctAnswer, int rating) {
        WordState before = repo.getState(target.libraryId, target.word);
        repo.updateState(target.libraryId, target.word, rating);
        WordState after = repo.getState(target.libraryId, target.word);
        AnswerEvent e = new AnswerEvent();
        e.sessionId = sessionId;
        e.time = System.currentTimeMillis();
        e.libraryId = target.libraryId;
        e.word = target.word;
        e.meaning = target.meaning;
        e.taskType = "match";
        e.prompt = "消消乐配对";
        e.userAnswer = userAnswer;
        e.correctAnswer = correctAnswer;
        e.correct = correct;
        e.responseTimeMs = System.currentTimeMillis() - matchTurnStartTime;
        e.beforeStability = before.stability;
        e.beforeDifficulty = before.difficulty;
        e.afterStability = after.stability;
        e.afterDifficulty = after.difficulty;
        repo.saveAnswerEvent(e);
    }

    private static class MatchCard {
        final Word word;
        final boolean isWord;
        boolean matched;
        MatchCard(Word word, boolean isWord) { this.word = word; this.isWord = isWord; }
        String text() { return isWord ? word.word : word.meaning; }
    }

    private void showNextQuestion() {
        Library lib = repo.getCurrentLibrary();
        currentQuestion = trainingEngine.next(lib.id, trainingMode);
        if (currentQuestion == null) {
            finishTraining("completed");
            return;
        }
        questionIndex++;
        contentFrame.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 80));
        sv.addView(box);
        contentFrame.addView(sv);
        LinearLayout card = Ui.softCard(this, Ui.CARD, 0xffcbd5e1);
        card.addView(Ui.text(this, "第 " + questionIndex + " / " + maxQuestions + " 题 · " + modeName(trainingMode), 13, Ui.MUTED, Typeface.BOLD));
        TextView prompt = Ui.text(this, currentQuestion.prompt, 18, Ui.TEXT, Typeface.BOLD);
        card.addView(prompt);
        if (currentQuestion.groupName != null) {
            card.addView(Ui.text(this, currentQuestion.groupReason == null ? "" : currentQuestion.groupReason, 12, Ui.MUTED, Typeface.NORMAL));
        }
        if (shouldShowSoundButton(currentQuestion.type)) {
            autoSpeak(currentQuestion.target.word);
            Button sound = Ui.button(this, "🔊 发音");
            sound.setOnClickListener(v -> speak(currentQuestion.target.word));
            card.addView(sound);
        }
        for (int i = 0; i < currentQuestion.options.size(); i++) {
            final int idx = i;
            Button opt = Ui.button(this, currentQuestion.options.get(i));
            opt.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            opt.setOnClickListener(v -> submitChoice(idx));
            card.addView(opt);
        }
        if ("ai_group".equals(currentQuestion.type)) {
            addAiGroupContrastList(card);
        }
        Button end = Ui.dangerButton(this, "结束");
        end.setOnClickListener(v -> finishTraining("abandoned"));
        card.addView(end);
        box.addView(card);
    }

    private void addAiGroupContrastList(LinearLayout card) {
        if (currentQuestion == null || currentQuestion.groupWords == null || currentQuestion.groupWords.isEmpty()) return;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, Ui.dp(this, 8), 0, Ui.dp(this, 6));
        box.setLayoutParams(lp);
        box.setBackground(Ui.panelDrawable(Ui.SOFT_PURPLE, Ui.dp(this, 16), 0xffddd6fe, 1));

        box.addView(Ui.text(this, "相似词辨析", 13, Ui.PURPLE, Typeface.BOLD));
        if (currentQuestion.groupReason != null && currentQuestion.groupReason.trim().length() > 0) {
            box.addView(Ui.text(this, currentQuestion.groupReason, 11, Ui.MUTED, Typeface.NORMAL));
        }
        int shown = 0;
        for (Word w : currentQuestion.groupWords) {
            if (w == null || w.word == null || w.word.trim().isEmpty()) continue;
            String meaning = w.meaning == null ? "" : w.meaning.trim();
            String line = "• " + w.word.trim() + (meaning.length() > 0 ? "  —  " + meaning : "");
            TextView item = Ui.text(this, line, 12, Ui.TEXT, Typeface.NORMAL);
            item.setPadding(0, Ui.dp(this, 2), 0, 0);
            box.addView(item);
            shown++;
            if (shown >= 10) break;
        }
        card.addView(box);
    }

    private boolean shouldShowSoundButton(String type) {
        return "en2cn".equals(type) || "listening".equals(type) || "discrimination".equals(type) || "ai_group".equals(type);
    }

    private void submitChoice(int index) {
        boolean ok = index == currentQuestion.correctIndex;
        String ans = currentQuestion.options.get(index);
        showFeedback(ok, ans, currentQuestion.correctText);
    }

    private void showFeedback(boolean correct, String userAnswer, String correctAnswer) {
        WordState before = repo.getState(currentQuestion.target.libraryId, currentQuestion.target.word);
        pendingEvent = new AnswerEvent();
        pendingEvent.sessionId = sessionId;
        pendingEvent.time = System.currentTimeMillis();
        pendingEvent.libraryId = currentQuestion.target.libraryId;
        pendingEvent.word = currentQuestion.target.word;
        pendingEvent.meaning = currentQuestion.target.meaning;
        pendingEvent.taskType = currentQuestion.type;
        pendingEvent.prompt = currentQuestion.prompt;
        pendingEvent.userAnswer = userAnswer;
        pendingEvent.correctAnswer = correctAnswer;
        pendingEvent.correct = correct;
        pendingEvent.responseTimeMs = System.currentTimeMillis() - currentQuestion.startTime;
        pendingEvent.beforeStability = before.stability;
        pendingEvent.beforeDifficulty = before.difficulty;

        contentFrame.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 80));
        sv.addView(box);
        contentFrame.addView(sv);
        LinearLayout card = Ui.softCard(this, correct ? Ui.SOFT_GREEN : Ui.SOFT_RED, correct ? 0xff86efac : 0xfffca5a5);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.setMargins(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        card.setLayoutParams(cp);
        card.addView(Ui.text(this, correct ? "✅ 检索成功" : "⚠ 需要强化", 17, correct ? Ui.GREEN : Ui.RED, Typeface.BOLD));
        card.addView(Ui.text(this, currentQuestion.target.word + "  ·  " + currentQuestion.target.meaning, 15, Ui.TEXT, Typeface.BOLD));
        if (currentQuestion.groupName != null && currentQuestion.groupPreview != null) {
            card.addView(Ui.text(this, currentQuestion.groupName + "：" + currentQuestion.groupPreview, 12, Ui.MUTED, Typeface.NORMAL));
        }
        if (currentQuestion.displayExample != null && currentQuestion.displayExample.trim().length() > 0) card.addView(Ui.text(this, currentQuestion.displayExample, 12, Ui.MUTED, Typeface.NORMAL));
        LinearLayout row = Ui.row(this);
        int defaultRating = correct ? 3 : 2;
        int[] ratings = {1, 2, 3, 4};
        String[] names = {"重来", "困难", "正常", "容易"};
        Button defaultButton = null;
        for (int i = 0; i < ratings.length; i++) {
            final int rating = ratings[i];
            Button b = Ui.button(this, names[i]);
            if (rating == defaultRating) {
                markDefaultRatingButton(b);
                defaultButton = b;
            }
            b.setOnClickListener(v -> scoreAndNext(rating));
            row.addView(b, new LinearLayout.LayoutParams(0, Ui.dp(this, 38), 1));
        }
        card.addView(row);
        box.addView(card);
        if (defaultButton != null) {
            Button focusButton = defaultButton;
            focusButton.post(() -> focusButton.requestFocus());
        }
    }

    private void markDefaultRatingButton(Button b) {
        b.setText(b.getText() + " ✓");
        b.setTextColor(Ui.BLUE_DARK);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(Ui.chipDrawable(Ui.SOFT_BLUE, Ui.dp(this, 14), 0xff93c5fd, 1));
        b.setSelected(true);
    }

    private void scoreAndNext(int rating) {
        repo.updateState(currentQuestion.target.libraryId, currentQuestion.target.word, rating);
        WordState after = repo.getState(currentQuestion.target.libraryId, currentQuestion.target.word);
        pendingEvent.afterStability = after.stability;
        pendingEvent.afterDifficulty = after.difficulty;
        repo.saveAnswerEvent(pendingEvent);
        if (questionIndex >= maxQuestions) finishTraining("completed");
        else showNextQuestion();
    }

    private void finishTraining(String status) {
        if (sessionId != null) repo.finishSession(sessionId, status);
        sessionId = null;
        Ui.alert(this, "训练结束", "本次训练已记录。");
        navigate("train");
    }

    private void autoSpeak(String word) {
        if (word == null || word.trim().isEmpty()) return;
        if (ttsReady) speak(word);
        else pendingAutoSpeak = word;
    }

    private void speak(String word) {
        if (tts != null && word != null) tts.speak(word, TextToSpeech.QUEUE_FLUSH, null, "word");
    }

    private String modeName(String m) {
        if ("adaptive".equals(m)) return "自适应"; if ("match".equals(m)) return "消消乐"; if ("wrong".equals(m)) return "错题"; if ("new".equals(m)) return "新词"; if ("ai_group".equals(m)) return "AI分组"; if ("en2cn".equals(m)) return "英→中"; if ("cn2en".equals(m)) return "中→英"; if ("listening".equals(m)) return "听音"; if ("discrimination".equals(m)) return "辨析"; return m;
    }

    private void renderLibrary() {
        ScrollView sv = screenScroll();
        LinearLayout box = body(sv);
        Library current = repo.getCurrentLibrary();
        LinearLayout libs = Ui.softCard(this, Ui.SOFT_BLUE, 0xffbfdbfe);
        LinearLayout libraryHeader = Ui.row(this);
        TextView libraryTitle = Ui.text(this, "📚 词库", 16, Ui.TEXT, Typeface.BOLD);
        libraryHeader.addView(libraryTitle, new LinearLayout.LayoutParams(0, -2, 1));
        Button create = Ui.primaryButton(this, "新建");
        create.setOnClickListener(v -> showLibraryDialog(null));
        Button restore = Ui.button(this, "恢复内置");
        restore.setOnClickListener(v -> restoreBuiltins());
        LinearLayout.LayoutParams headerButtonLp = new LinearLayout.LayoutParams(Ui.dp(this, 86), Ui.dp(this, 34));
        headerButtonLp.setMargins(Ui.dp(this, 6), 0, 0, 0);
        libraryHeader.addView(create, headerButtonLp);
        LinearLayout.LayoutParams restoreButtonLp = new LinearLayout.LayoutParams(Ui.dp(this, 98), Ui.dp(this, 34));
        restoreButtonLp.setMargins(Ui.dp(this, 6), 0, 0, 0);
        libraryHeader.addView(restore, restoreButtonLp);
        libs.addView(libraryHeader);
        List<Library> all = repo.getLibraries();
        for (Library lib : all) {
            boolean active = lib.id.equals(current == null ? "" : current.id);
            LinearLayout card = Ui.softCard(this, active ? Ui.SOFT_GREEN : Color.WHITE, active ? 0xff86efac : 0xffe2e8f0);
            card.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
            LinearLayout top = Ui.row(this);
            TextView name = Ui.text(this, lib.name + "（" + lib.wordCount + "）", 14, active ? Ui.GREEN : Ui.TEXT, Typeface.BOLD);
            top.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            if (active) top.addView(Ui.badge(this, "当前", 0xffdcfce7, Ui.GREEN));
            card.addView(top);
            if (lib.description != null && lib.description.length() > 0) card.addView(Ui.text(this, lib.description, 11, Ui.MUTED, Typeface.NORMAL));
            LinearLayout actions = Ui.row(this);
            Button select = active ? Ui.successButton(this, "已选") : Ui.primaryButton(this, "选择");
            select.setOnClickListener(v -> { repo.setCurrentLibrary(lib.id); libraryPage = 0; wordListExpanded = false; renderBase("library"); });
            Button rename = Ui.button(this, "改名");
            rename.setOnClickListener(v -> showLibraryDialog(lib));
            Button del = Ui.button(this, "删除");
            del.setOnClickListener(v -> confirmDeleteLibrary(lib));
            LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, Ui.dp(this, 34), 1);
            a1.setMargins(0, Ui.dp(this, 6), Ui.dp(this, 4), 0);
            LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, Ui.dp(this, 34), 1);
            a2.setMargins(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), 0);
            LinearLayout.LayoutParams a3 = new LinearLayout.LayoutParams(0, Ui.dp(this, 34), 1);
            a3.setMargins(Ui.dp(this, 4), Ui.dp(this, 6), 0, 0);
            actions.addView(select, a1);
            actions.addView(rename, a2);
            actions.addView(del, a3);
            card.addView(actions);
            libs.addView(card);
        }
        box.addView(libs);

        current = repo.getCurrentLibrary();
        if (current == null) return;
        LinearLayout tools = Ui.softCard(this, Ui.SOFT_PURPLE, 0xffddd6fe);
        tools.addView(Ui.text(this, "✨ 当前词库：" + current.name, 15, Ui.TEXT, Typeface.BOLD));
        LinearLayout row = Ui.row(this);
        Button add = Ui.primaryButton(this, "加词");
        add.setOnClickListener(v -> showWordDialog(null));
        Button imp = Ui.button(this, "导入");
        imp.setOnClickListener(v -> importCurrentLibrary());
        Button exp = Ui.button(this, "导出");
        exp.setOnClickListener(v -> exportCurrentLibrary());
        row.addView(add, new LinearLayout.LayoutParams(0, Ui.dp(this, 38), 1));
        row.addView(imp, new LinearLayout.LayoutParams(0, Ui.dp(this, 38), 1));
        row.addView(exp, new LinearLayout.LayoutParams(0, Ui.dp(this, 38), 1));
        tools.addView(row);
        EditText search = Ui.input(this, "搜索单词/释义", librarySearch);
        search.setSingleLine(true);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { librarySearch = s.toString(); libraryPage = 0; renderLibraryDelayed(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        tools.addView(search);
        box.addView(tools);

        LinearLayout list = Ui.softCard(this, Ui.CARD, 0xffcbd5e1);
        int total = repo.countSearchWords(current.id, librarySearch);
        LinearLayout listHead = Ui.row(this);
        TextView listTitle = Ui.text(this, "单词列表 · " + total + " 个", 14, Ui.TEXT, Typeface.BOLD);
        Button toggleList = Ui.button(this, wordListExpanded ? "收起" : "展开");
        toggleList.setOnClickListener(v -> { wordListExpanded = !wordListExpanded; renderLibrary(); });
        listHead.addView(listTitle, new LinearLayout.LayoutParams(0, -2, 2));
        listHead.addView(toggleList, new LinearLayout.LayoutParams(0, Ui.dp(this, 34), 1));
        list.addView(listHead);
        if (!wordListExpanded) {
            list.addView(Ui.text(this, "默认折叠，展开后可分页查看、编辑或删除单词。", 12, Ui.MUTED, Typeface.NORMAL));
            box.addView(list);
            return;
        }
        int offset = libraryPage * pageSize;
        int pageCount = Math.max(1, (int) Math.ceil(total / (double) pageSize));
        if (libraryPage >= pageCount) { libraryPage = pageCount - 1; offset = libraryPage * pageSize; }
        list.addView(Ui.text(this, "显示 " + (total == 0 ? 0 : offset + 1) + "-" + Math.min(total, offset + pageSize) + " / " + total, 12, Ui.MUTED, Typeface.NORMAL));
        LinearLayout pager = Ui.row(this);
        Button prev = Ui.button(this, "上一页"); prev.setOnClickListener(v -> { if (libraryPage > 0) { libraryPage--; renderLibrary(); } });
        Button next = Ui.button(this, "下一页"); next.setOnClickListener(v -> { if (libraryPage + 1 < pageCount) { libraryPage++; renderLibrary(); } });
        pager.addView(prev, new LinearLayout.LayoutParams(0, Ui.dp(this, 34), 1));
        pager.addView(Ui.text(this, (libraryPage + 1) + " / " + pageCount, 13, Ui.MUTED, Typeface.NORMAL), new LinearLayout.LayoutParams(0, -2, 1));
        pager.addView(next, new LinearLayout.LayoutParams(0, Ui.dp(this, 34), 1));
        list.addView(pager);
        for (Word w : repo.searchWords(current.id, librarySearch, pageSize, offset)) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
            item.addView(Ui.text(this, w.word + "  ·  " + w.meaning, 13, Ui.TEXT, Typeface.BOLD));
            LinearLayout ar = Ui.row(this);
            Button edit = Ui.button(this, "编辑"); edit.setOnClickListener(v -> showWordDialog(w));
            Button del = Ui.button(this, "删除"); del.setOnClickListener(v -> confirmDeleteWord(w));
            ar.addView(edit, new LinearLayout.LayoutParams(0, Ui.dp(this, 32), 1));
            ar.addView(del, new LinearLayout.LayoutParams(0, Ui.dp(this, 32), 1));
            item.addView(ar);
            list.addView(item);
        }
        box.addView(list);
    }

    private void renderLibraryDelayed() {
        header.postDelayed(() -> { if ("library".equals(screen)) renderLibrary(); }, 350);
    }

    private void showLibraryDialog(Library lib) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        EditText name = Ui.input(this, "词库名称", lib == null ? "" : lib.name);
        EditText desc = Ui.input(this, "说明", lib == null ? "" : lib.description);
        box.addView(name); box.addView(desc);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(lib == null ? "新建词库" : "修改词库")
                .setView(box)
                .setPositiveButton("保存", null)
                .setNegativeButton("取消", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) { name.setError("请输入名称"); return; }
            if (lib == null) repo.createLibrary(n, desc.getText().toString().trim());
            else repo.renameLibrary(lib.id, n, desc.getText().toString().trim());
            dialog.dismiss();
            renderBase("library");
        }));
        dialog.show();
    }

    private void confirmDeleteLibrary(Library lib) {
        new AlertDialog.Builder(this)
                .setTitle("删除词库")
                .setMessage("确定删除“" + lib.name + "”及其单词、记录和状态吗？")
                .setPositiveButton("删除", (d, w) -> { repo.deleteLibrary(lib.id); renderBase("library"); })
                .setNegativeButton("取消", null).show();
    }

    private void restoreBuiltins() {
        showLoading("正在恢复内置词库...");
        executor.execute(() -> {
            try {
                repo.restoreBuiltins((message, done, total) -> runOnUiThread(() -> showLoading(message + (done > 0 ? " " + done : ""))));
                runOnUiThread(() -> renderBase("library"));
            } catch (Exception e) { runOnUiThread(() -> Ui.alert(this, "恢复失败", e.getMessage())); }
        });
    }

    private void showWordDialog(Word w) {
        Library lib = repo.getCurrentLibrary();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        EditText word = Ui.input(this, "英文单词", w == null ? "" : w.word);
        EditText meaning = Ui.input(this, "中文释义", w == null ? "" : w.meaning);
        EditText example = Ui.input(this, "例句", w == null ? "" : w.example);
        EditText tag = Ui.input(this, "标签", w == null ? "" : w.tag);
        EditText hints = Ui.input(this, "提示", w == null ? "" : w.hints);
        box.addView(word); box.addView(meaning); box.addView(example); box.addView(tag); box.addView(hints);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(w == null ? "添加单词" : "编辑单词").setView(box).setPositiveButton("保存", null).setNegativeButton("取消", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (word.getText().toString().trim().isEmpty()) { word.setError("请输入单词"); return; }
            if (meaning.getText().toString().trim().isEmpty()) { meaning.setError("请输入释义"); return; }
            Word nw = w == null ? new Word() : w;
            nw.libraryId = lib.id; nw.word = word.getText().toString().trim(); nw.meaning = meaning.getText().toString().trim(); nw.example = example.getText().toString().trim(); nw.tag = tag.getText().toString().trim(); nw.hints = hints.getText().toString().trim();
            repo.saveWord(nw);
            dialog.dismiss(); renderBase("library");
        }));
        dialog.show();
    }

    private void confirmDeleteWord(Word w) {
        new AlertDialog.Builder(this).setTitle("删除单词").setMessage("确定删除 “" + w.word + "” 吗？").setPositiveButton("删除", (d, which) -> { repo.deleteWord(w.id); renderBase("library"); }).setNegativeButton("取消", null).show();
    }

    private void importCurrentLibrary() {
        Library lib = repo.getCurrentLibrary();
        if (lib == null) return;
        pendingImportLibraryId = lib.id;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/*");
        startActivityForResult(intent, REQ_IMPORT);
    }

    private void exportCurrentLibrary() {
        Library lib = repo.getCurrentLibrary();
        if (lib == null) return;
        pendingExportLibraryId = lib.id;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/csv");
        intent.putExtra(Intent.EXTRA_TITLE, lib.name + ".csv");
        startActivityForResult(intent, REQ_EXPORT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_IMPORT) {
            String libId = pendingImportLibraryId;
            showLoading("正在导入词库...");
            executor.execute(() -> {
                try {
                    ImportResult r = repo.importCsvUri(uri, libId, (message, done, total) -> runOnUiThread(() -> showLoading(message + " " + done + "/" + Math.max(done, total))));
                    runOnUiThread(() -> { Ui.alert(this, "导入完成", "新增 " + r.inserted + " 个，跳过 " + r.skipped + " 个；当前共 " + r.totalAfter + " 个。" ); renderBase("library"); });
                } catch (Exception e) { runOnUiThread(() -> { Ui.alert(this, "导入失败", e.getMessage()); renderBase("library"); }); }
            });
        } else if (requestCode == REQ_EXPORT) {
            String libId = pendingExportLibraryId;
            executor.execute(() -> {
                try { repo.exportLibraryCsv(uri, libId); runOnUiThread(() -> Ui.alert(this, "导出完成", "CSV 文件已写入。")); }
                catch (Exception e) { runOnUiThread(() -> Ui.alert(this, "导出失败", e.getMessage())); }
            });
        }
    }

    private void renderRecords() {
        ScrollView sv = screenScroll();
        LinearLayout box = body(sv);
        Library lib = repo.getCurrentLibrary();
        if (lib == null) return;
        Stats st = repo.getStats(lib.id);
        LinearLayout stats = Ui.softCard(this, Ui.SOFT_BLUE, 0xffbfdbfe);
        stats.addView(Ui.text(this, "📈 掌握统计 · " + lib.name, 16, Ui.TEXT, Typeface.BOLD));
        stats.addView(Ui.text(this, "词库规模：" + st.wordCount + "；已接触：" + st.touchedCount + "；错题：" + st.wrongCount, 13, Ui.TEXT, Typeface.NORMAL));
        stats.addView(Ui.text(this, "平均掌握：" + Math.round(st.averageMastery * 100) + "%；总体正确率：" + Math.round(st.accuracy * 100) + "%", 13, Ui.TEXT, Typeface.NORMAL));
        box.addView(stats);

        LinearLayout trace = Ui.softCard(this, Ui.SOFT_GREEN, 0xff86efac);
        trace.addView(Ui.text(this, "🛰 学习轨迹 · " + lib.name, 16, Ui.TEXT, Typeface.BOLD));
        List<AnswerEvent> events = repo.getRecentEvents(lib.id, 30);
        if (events.isEmpty()) trace.addView(Ui.text(this, "暂无答题轨迹。", 13, Ui.MUTED, Typeface.NORMAL));
        for (AnswerEvent e : events) {
            trace.addView(Ui.text(this, TimeText.dt(e.time) + "  " + (e.correct ? "✓" : "×") + "  " + e.word + "  ·  " + e.taskType, 12, e.correct ? Ui.GREEN : Ui.RED, Typeface.NORMAL));
        }
        box.addView(trace);

        LinearLayout sessions = Ui.softCard(this, Ui.SOFT_AMBER, 0xfffde68a);
        sessions.addView(Ui.text(this, "🗂 训练历史 · " + lib.name, 16, Ui.TEXT, Typeface.BOLD));
        List<Session> ss = repo.getSessions(lib.id, 50);
        if (ss.isEmpty()) sessions.addView(Ui.text(this, "暂无训练记录。", 13, Ui.MUTED, Typeface.NORMAL));
        for (Session s : ss) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            int acc = s.totalQuestions == 0 ? 0 : Math.round(s.correctCount * 100f / s.totalQuestions);
            item.addView(Ui.text(this, TimeText.dt(s.startTime) + "  ·  " + modeName(s.mode), 13, Ui.TEXT, Typeface.BOLD));
            item.addView(Ui.text(this, s.totalQuestions + "题 · 正确率" + acc + "% · " + s.status, 12, Ui.MUTED, Typeface.NORMAL));
            Button del = Ui.button(this, "删除记录");
            del.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("删除训练记录").setMessage("确定删除本次训练记录吗？").setPositiveButton("删除", (d, w) -> { repo.deleteSession(s.id); renderRecords(); }).setNegativeButton("取消", null).show());
            item.addView(del);
            sessions.addView(item);
        }
        box.addView(sessions);
    }

    private void renderHelp() {
        ScrollView sv = screenScroll();
        LinearLayout box = body(sv);
        LinearLayout quick = Ui.softCard(this, Ui.SOFT_BLUE, 0xffbfdbfe);
        quick.addView(Ui.text(this, "⚡ 快速使用", 16, Ui.TEXT, Typeface.BOLD));
        quick.addView(Ui.text(this, "1. 在“词库”选择当前词库。\n2. 在“训练”开始到期复习、错题、新词或专项训练。\n3. 答题后用“重来/困难/正常/容易”标记记忆状态。\n4. 在“记录”查看当前词库掌握程度和训练轨迹。", 13, Ui.TEXT, Typeface.NORMAL));
        box.addView(quick);

        LinearLayout theory = Ui.softCard(this, Ui.SOFT_PURPLE, 0xffddd6fe);
        theory.addView(Ui.text(this, "🧠 原理", 16, Ui.TEXT, Typeface.BOLD));
        theory.addView(Ui.text(this, "系统围绕检索练习、即时反馈、间隔复习和干扰辨析组织训练。每个单词会形成独立记忆状态：稳定性、难度、到期时间、错题标记和掌握度。", 13, Ui.TEXT, Typeface.NORMAL));
        box.addView(theory);

        LinearLayout features = Ui.softCard(this, Ui.SOFT_GREEN, 0xff86efac);
        features.addView(Ui.text(this, "🛠 功能介绍", 16, Ui.TEXT, Typeface.BOLD));
        features.addView(Ui.text(this, "训练：自适应、错题、新词、消消乐、英译中、看中文选英文、听音选义和辨析判断；全部采用选择/判断，不再做拼写输入，不再设置语境填空题。消消乐会把英文和中文释义混排，配对成功即消除，配错自动进入错题。\n词库：新建、改名、删除、CSV导入/导出、搜索、分页浏览、单词增删改查。CSV格式：word,meaning,example,tag,hints,source。\n记录：掌握统计、训练历史、答题轨迹和训练成效。", 13, Ui.TEXT, Typeface.NORMAL));
        box.addView(features);
    }
}
