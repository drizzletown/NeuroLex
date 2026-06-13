package cn.neurolex.app.util;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class TimeText {
    private static final SimpleDateFormat DATE_TIME = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
    private static final SimpleDateFormat DATE = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);

    private TimeText() {}

    public static String dt(long millis) { return DATE_TIME.format(new Date(millis)); }
    public static String day(long millis) { return DATE.format(new Date(millis)); }
    public static String minutes(long seconds) { return String.format(Locale.CHINA, "%.1f", seconds / 60.0); }
}
