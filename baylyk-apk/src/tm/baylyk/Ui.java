package tm.baylyk;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** The look of the app: colors, cards, rows, pills, chips, a progress meter and bottom-sheet dialogs. */
final class Ui {
    // The palette; dark() switches it. Views made after the switch take the new colors.
    static int BG, CARD, INK, SOFT, MUTED, LINE, ACCENT, ACCENT_SOFT, GREEN, GREEN_SOFT, RED, RED_SOFT;
    static boolean isDark;

    static {
        dark(false);
    }

    static void dark(boolean on) {
        isDark = on;
        if (on) {
            BG = 0xFF0F1115; CARD = 0xFF1B1E25; INK = 0xFFF2F4F7; SOFT = 0xFFAEB4BF; MUTED = 0xFF80878F; LINE = 0xFF2C313A;
            ACCENT = 0xFF6B96FF; ACCENT_SOFT = 0xFF1E2A44; GREEN = 0xFF45D08A; GREEN_SOFT = 0xFF163325; RED = 0xFFFF7070; RED_SOFT = 0xFF3B1F22;
        } else {
            BG = 0xFFF3F5F9; CARD = 0xFFFFFFFF; INK = 0xFF14171C; SOFT = 0xFF5B6270; MUTED = 0xFF8A909C; LINE = 0xFFE4E8EE;
            ACCENT = 0xFF2F6FE4; ACCENT_SOFT = 0xFFE7EFFD; GREEN = 0xFF17915A; GREEN_SOFT = 0xFFE3F4EB; RED = 0xFFD04343; RED_SOFT = 0xFFFBE9E9;
        }
    }
    static final int PRIMARY = 0, SECONDARY = 1, DANGER = 2, GHOST = 3;

    private final Context c;

    Ui(Context c) {
        this.c = c;
    }

    int dp(float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    GradientDrawable round(int color, float radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(L.t(s));
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(bold ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : Typeface.DEFAULT);
        if (bold && sp >= 20) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(dp(2), 1f);
        return t;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** A white card with soft corners and a light shadow. */
    LinearLayout card() {
        LinearLayout l = column();
        l.setBackground(round(CARD, 20, 0));
        l.setElevation(dp(1.5f));
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        return l;
    }

    LinearLayout.LayoutParams fill(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top);
        return p;
    }

    LinearLayout.LayoutParams weight(float w, int height) {
        return new LinearLayout.LayoutParams(0, height, w);
    }

    Button button(String label, int style) {
        Button b = new Button(c);
        b.setText(L.t(label));
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setStateListAnimator(null);
        b.setPadding(dp(12), 0, dp(12), 0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        style(b, style);
        return b;
    }

    void style(Button b, int style) {
        if (style == PRIMARY) {
            b.setBackground(round(ACCENT, 26, 0));
            b.setTextColor(isDark ? 0xFF0F1115 : Color.WHITE);
        } else if (style == DANGER) {
            b.setBackground(round(RED_SOFT, 26, 0));
            b.setTextColor(RED);
        } else if (style == GHOST) {
            b.setBackground(round(0x00000000, 26, 0));
            b.setTextColor(ACCENT);
        } else {
            b.setBackground(round(CARD, 26, LINE));
            b.setTextColor(INK);
        }
    }

    void enable(View v, boolean on) {
        v.setEnabled(on);
        v.setAlpha(on ? 1f : 0.4f);
    }

    TextView chip(String s, int fg, int bg) {
        TextView t = text(s, 13, fg, true);
        t.setBackground(round(bg, 14, 0));
        t.setPadding(dp(10), dp(4), dp(10), dp(4));
        return t;
    }

    View dot(int color, int size) {
        View v = new View(c);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        v.setBackground(d);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return v;
    }

    /** A line: the label at the start, the value at the end. */
    LinearLayout line(String label, String value, int valueColor, boolean bold) {
        LinearLayout r = row();
        r.setPadding(0, dp(7), 0, dp(7));
        TextView l = text(label, 15, bold ? INK : SOFT, bold);
        r.addView(l, weight(1, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView v = text(value, 15, valueColor, true);
        v.setGravity(Gravity.END);
        r.addView(v);
        return r;
    }

    View divider() {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        p.topMargin = dp(4);
        p.bottomMargin = dp(4);
        v.setLayoutParams(p);
        return v;
    }

    TextView title(String s) {
        TextView t = text(s, 13, MUTED, true);
        t.setLetterSpacing(0.06f);
        t.setText(L.t(s).toUpperCase());
        return t;
    }

    EditText number(int value) {
        EditText e = new EditText(c);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(value));
        e.setSelectAllOnFocus(true);
        e.setTextSize(17);
        e.setTextColor(INK);
        e.setBackground(round(BG, 14, LINE));
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        return e;
    }

    /** A dialog that rises from the bottom, holding the content in a white sheet. */
    Dialog sheet(View content, boolean cancelable) {
        Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll = new ScrollView(c);
        LinearLayout box = column();
        box.setPadding(dp(20), dp(20), dp(20), dp(20));
        box.addView(content);
        scroll.addView(box);
        GradientDrawable bg = round(CARD, 26, 0);
        scroll.setBackground(bg);
        d.setContentView(scroll);
        d.setCancelable(cancelable);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = c.getResources().getDisplayMetrics().widthPixels - dp(16);
            lp.y = dp(8);
            w.setAttributes(lp);
        }
        return d;
    }

    /** A full screen page with a back arrow and a title. */
    Dialog page(String heading, View content) {
        final Dialog d = new Dialog(c, isDark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout root = column();
        root.setBackgroundColor(BG);
        LinearLayout bar = row();
        bar.setPadding(dp(8), dp(8), dp(16), dp(8));
        Button back = button("←", GHOST);
        back.setTextSize(22);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
            }
        });
        bar.addView(back, new LinearLayout.LayoutParams(dp(52), dp(48)));
        bar.addView(text(heading, 20, INK, true));
        root.addView(bar);
        ScrollView scroll = new ScrollView(c);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        d.setContentView(root);
        return d;
    }

    /** A rounded bar that fills from 0 to 1. */
    static final class Meter extends View {
        private float value;
        private int fill = GREEN;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Meter(Context c) {
            super(c);
        }

        void set(float v, int color) {
            value = Math.max(0, Math.min(1, v));
            fill = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float h = getHeight(), w = getWidth();
            paint.setColor(LINE);
            r.set(0, 0, w, h);
            canvas.drawRoundRect(r, h / 2, h / 2, paint);
            if (value > 0) {
                paint.setColor(fill);
                r.set(0, 0, Math.max(h, w * value), h);
                canvas.drawRoundRect(r, h / 2, h / 2, paint);
            }
        }
    }
}
