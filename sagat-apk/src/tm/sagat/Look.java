package tm.sagat;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

/** The person's choices for the widget's look, kept in SharedPreferences. AUTO means: follow light and dark mode. */
final class Look {
    static final int AUTO = 1; // an almost clear color that no swatch uses

    static final String BG = "bg", CLOCK = "clock", DATE = "date", LEAF = "leaf", LIGHT = "light", ALPHA = "alpha";
    static final String BLINK = "blink", SECONDS = "seconds"; // 1 on, 0 off
    static final String CLOCK_SIZE = "clock_size", DATE_SIZE = "date_size", LEAF_SIZE = "leaf_size";
    // Text sizes in sp: {least, most, default}
    static final int[] CLOCK_SIZES = {24, 80, 48}, DATE_SIZES = {11, 26, 17}, LEAF_SIZES = {16, 44, 28};

    static final int[] GROUNDS = {AUTO, 0xFFFFFFFF, 0xFFEDF0F5, 0xFF22262E, 0xFF000000, 0xFF1F4FD1, 0xFF1E7B34, 0xFFC62828, 0xFF5E35B1, 0xFFEF6C00, 0xFFD81B60};
    static final int[] INKS = {AUTO, 0xFFFFFFFF, 0xFF14171C, 0xFF1F4FD1, 0xFF9DBBFF, 0xFFFFD54F, 0xFF66BB6A, 0xFFEF5350, 0xFFF48FB1, 0xFFFFA726};

    final int bg, clock, date, leaf, light, alpha; // light and alpha: 0 to 100
    final int clockSize, dateSize, leafSize;
    final boolean blink, seconds;

    private Look(SharedPreferences p) {
        blink = p.getInt(BLINK, 1) == 1;
        seconds = p.getInt(SECONDS, 0) == 1;
        clockSize = p.getInt(CLOCK_SIZE, CLOCK_SIZES[2]);
        dateSize = p.getInt(DATE_SIZE, DATE_SIZES[2]);
        leafSize = p.getInt(LEAF_SIZE, LEAF_SIZES[2]);
        bg = p.getInt(BG, AUTO);
        clock = p.getInt(CLOCK, AUTO);
        date = p.getInt(DATE, AUTO);
        leaf = p.getInt(LEAF, AUTO);
        light = p.getInt(LIGHT, 50);
        alpha = p.getInt(ALPHA, 100);
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("look", Context.MODE_PRIVATE);
    }

    static Look of(Context c) {
        return new Look(prefs(c));
    }

    static void put(Context c, String key, int value) {
        prefs(c).edit().putInt(key, value).apply();
    }

    static void reset(Context c) {
        prefs(c).edit().clear().apply();
    }

    /** The ground with its brightness: below 50 toward black, above 50 toward white. */
    int ground() {
        if (bg == AUTO) return AUTO;
        float t = (light - 50) / 50f;
        int to = t < 0 ? Color.BLACK : Color.WHITE;
        float k = Math.abs(t) * 0.85f; // never all the way, so the color stays
        return Color.rgb(mix(Color.red(bg), Color.red(to), k), mix(Color.green(bg), Color.green(to), k), mix(Color.blue(bg), Color.blue(to), k));
    }

    private static int mix(int a, int b, float k) {
        return Math.round(a + (b - a) * k);
    }

    static int faded(int color, float share) {
        return Color.argb(Math.round(255 * share), Color.red(color), Color.green(color), Color.blue(color));
    }
}
