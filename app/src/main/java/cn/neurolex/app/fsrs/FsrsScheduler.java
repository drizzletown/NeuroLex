package cn.neurolex.app.fsrs;

import cn.neurolex.app.model.WordState;

/**
 * Local lightweight FSRS-style scheduler.
 *
 * Rating mapping used by NeuroLex:
 * 1 = Again, 2 = Hard, 3 = Good, 4 = Easy.
 *
 * The implementation follows the FSRS memory-state idea: each word owns
 * stability S and difficulty D; retrievability is R(t,S)=exp(-t/S).
 * Scheduling updates S/D according to rating and elapsed time, then sets the
 * next review interval for the configured target retention.
 */
public final class FsrsScheduler {
    private static final double MIN_STABILITY = 0.10;
    private static final double MAX_STABILITY = 3650.0;
    private static final double DEFAULT_STABILITY = 0.50;
    private static final double DEFAULT_DIFFICULTY = 5.00;
    private static final double TARGET_RETENTION = 0.90;
    private static final long MINUTE = 60_000L;
    private static final long DAY = 24L * 60L * 60L * 1000L;

    private FsrsScheduler() {}

    public static void apply(WordState s, int rating, long now) {
        if (s.stability <= 0) s.stability = DEFAULT_STABILITY;
        if (s.difficulty <= 0) s.difficulty = DEFAULT_DIFFICULTY;

        double elapsedDays = elapsedDays(s.lastReviewedAt, now);
        double r = retrievability(elapsedDays, s.stability);
        double oldS = s.stability;
        double oldD = s.difficulty;

        s.reps++;
        s.lastReviewedAt = now;

        if (rating <= 1) {
            s.lapses++;
            s.wrong = true;
            s.difficulty = clamp(oldD + 0.85 + (1.0 - r) * 0.40, 1.0, 10.0);
            s.stability = clamp(Math.min(1.0, oldS * 0.55 + 0.12), MIN_STABILITY, MAX_STABILITY);
            s.mastery = clamp(s.mastery * 0.72 - 0.04, 0.0, 1.0);
            s.dueAt = now + 10L * MINUTE;
            return;
        }

        double difficultyDelta;
        double ratingBonus;
        double intervalFloor;
        if (rating == 2) {
            s.wrong = false;
            difficultyDelta = 0.18;
            ratingBonus = 0.85;
            intervalFloor = 0.5;      // half day
        } else if (rating == 3) {
            s.wrong = false;
            difficultyDelta = -0.22;
            ratingBonus = 1.35;
            intervalFloor = 1.0;
        } else {
            s.wrong = false;
            difficultyDelta = -0.55;
            ratingBonus = 2.20;
            intervalFloor = 3.0;
        }

        s.difficulty = clamp(oldD + difficultyDelta - 0.06 * Math.max(0, s.reps - s.lapses), 1.0, 10.0);

        double difficultyFactor = 11.0 - s.difficulty;
        double retrievabilityFactor = Math.pow(Math.max(0.05, 1.0 - r), 0.35);
        double elapsedFactor = Math.log1p(Math.max(0.0, elapsedDays));
        double growth = 1.0 + ratingBonus * (difficultyFactor / 10.0) * (0.65 + retrievabilityFactor) + 0.08 * elapsedFactor;
        if (s.reps <= 1) {
            // First successful review should create a usable first interval.
            s.stability = rating == 2 ? 0.7 : (rating == 3 ? 1.4 : 3.2);
        } else {
            s.stability = clamp(oldS * growth, MIN_STABILITY, MAX_STABILITY);
        }

        double masteryGain = rating == 2 ? 0.07 : (rating == 3 ? 0.13 : 0.22);
        s.mastery = clamp(s.mastery + masteryGain * (1.0 - s.mastery) + (rating == 4 ? 0.03 : 0), 0.0, 1.0);

        double intervalDays = Math.max(intervalFloor, intervalForTargetRetention(s.stability, TARGET_RETENTION));
        s.dueAt = now + Math.max(1L, Math.round(intervalDays * DAY));
    }

    public static double retrievability(double elapsedDays, double stability) {
        return Math.exp(-Math.max(0.0, elapsedDays) / Math.max(MIN_STABILITY, stability));
    }

    public static double intervalForTargetRetention(double stability, double targetRetention) {
        double retention = clamp(targetRetention, 0.70, 0.97);
        return Math.max(0.04, -Math.max(MIN_STABILITY, stability) * Math.log(retention));
    }

    private static double elapsedDays(long lastReviewedAt, long now) {
        if (lastReviewedAt <= 0) return 0.0;
        return Math.max(0.0, (now - lastReviewedAt) / (double) DAY);
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
