package tm.sagat;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.lang.reflect.Method;

/** Settings for the widget's colors, a live preview, and a button that asks the launcher to place the widget. */
public class MainActivity extends Activity {
    private FrameLayout preview;
    private TextView status;
    private LinearLayout page;
    private SeekBar lightBar;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        build();
    }

    private void build() {
        int ground = getColor(R.color.ground), ink = getColor(R.color.ink), soft = getColor(R.color.soft);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(40), dp(24), dp(32));
        page.setBackgroundColor(ground);

        page.addView(text(getString(R.string.app_name), 34, true, ink));

        // The preview stands on a gray field, as on a wallpaper, so that a clear ground shows.
        preview = new FrameLayout(this);
        GradientDrawable wall = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF56708F, 0xFF8E9DB0});
        wall.setCornerRadius(dp(20));
        preview.setBackground(wall);
        preview.setPadding(dp(16), dp(16), dp(16), dp(16));
        page.addView(preview, rowParams(dp(16), dp(170)));

        Button add = new Button(this);
        add.setText(R.string.add);
        add.setAllCaps(false);
        add.setTextSize(17);
        add.setTypeface(Typeface.DEFAULT_BOLD);
        add.setTextColor(getColor(R.color.on_accent));
        add.setBackgroundResource(R.drawable.button);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                status.setText(pin() ? R.string.pin_asked : R.string.pin_unsupported);
            }
        });
        page.addView(add, rowParams(dp(16), dp(56)));
        status = text("", 15, false, ink);
        page.addView(status, rowParams(dp(8), ViewGroup.LayoutParams.WRAP_CONTENT));

        Look look = Look.of(this);
        section(getString(R.string.ground), ink);
        swatches(Look.GROUNDS, Look.BG, look.bg);
        section(getString(R.string.light), ink);
        lightBar = slider(Look.LIGHT, look.light, 0, 100);
        lightBar.setEnabled(look.bg != Look.AUTO);
        page.addView(text(getString(R.string.light_hint), 13, false, soft));
        section(getString(R.string.alpha), ink);
        slider(Look.ALPHA, look.alpha, 0, 100);
        section(getString(R.string.clock_color), ink);
        swatches(Look.INKS, Look.CLOCK, look.clock);
        section(getString(R.string.date_color), ink);
        swatches(Look.INKS, Look.DATE, look.date);
        section(getString(R.string.leaf_color), ink);
        swatches(Look.INKS, Look.LEAF, look.leaf);

        section(getString(R.string.motion), ink);
        toggle(getString(R.string.blink), Look.BLINK, look.blink, ink);
        toggle(getString(R.string.seconds), Look.SECONDS, look.seconds, ink);

        section(getString(R.string.clock_size), ink);
        slider(Look.CLOCK_SIZE, look.clockSize, Look.CLOCK_SIZES[0], Look.CLOCK_SIZES[1]);
        section(getString(R.string.date_size), ink);
        slider(Look.DATE_SIZE, look.dateSize, Look.DATE_SIZES[0], Look.DATE_SIZES[1]);
        section(getString(R.string.leaf_size), ink);
        slider(Look.LEAF_SIZE, look.leafSize, Look.LEAF_SIZES[0], Look.LEAF_SIZES[1]);
        page.addView(text(getString(R.string.size_hint), 13, false, soft));

        Button reset = new Button(this);
        reset.setText(R.string.reset);
        reset.setAllCaps(false);
        reset.setTextSize(15);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Look.reset(MainActivity.this);
                changed();
                build();
            }
        });
        page.addView(reset, rowParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(text(getString(R.string.how_to), 15, false, soft), rowParams(dp(16), ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ground);
        scroll.addView(page);
        setContentView(scroll);
        showPreview();
    }

    private void section(String title, int ink) {
        TextView t = text(title, 17, true, ink);
        page.addView(t, rowParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** A row of round color buttons; the first, AUTO, is marked with "A". */
    private void swatches(final int[] colors, final String key, int chosen) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(8), 0, dp(4));
        final View[] dots = new View[colors.length];
        for (int i = 0; i < colors.length; i++) {
            final int color = colors[i];
            TextView dot = new TextView(this);
            dot.setGravity(Gravity.CENTER);
            dot.setTypeface(Typeface.DEFAULT_BOLD);
            if (color == Look.AUTO) {
                dot.setText("A");
                dot.setTextColor(getColor(R.color.ink));
                dot.setContentDescription(getString(R.string.auto));
            }
            dot.setBackground(circle(color, color == chosen));
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    for (int k = 0; k < dots.length; k++) dots[k].setBackground(circle(colors[k], dots[k] == v));
                    Look.put(MainActivity.this, key, color);
                    if (Look.BG.equals(key)) lightBar.setEnabled(color != Look.AUTO);
                    changed();
                }
            });
            dots[i] = dot;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(44), dp(44));
            p.setMarginEnd(dp(10));
            row.addView(dot, p);
        }
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(row);
        page.addView(scroll);
    }

    private void toggle(String title, final String key, boolean on, int ink) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextSize(16);
        s.setTextColor(ink);
        s.setChecked(on);
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                Look.put(MainActivity.this, key, checked ? 1 : 0);
                changed();
            }
        });
        page.addView(s, rowParams(dp(8), dp(48)));
    }

    private GradientDrawable circle(int color, boolean chosen) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color == Look.AUTO ? getColor(R.color.paper) : color);
        d.setStroke(dp(chosen ? 4 : 1), chosen ? getColor(R.color.accent) : 0xFF9B9EA3);
        return d;
    }

    /** A slider from least to most; SeekBar itself starts at 0. */
    private SeekBar slider(final String key, int value, final int least, int most) {
        SeekBar bar = new SeekBar(this);
        bar.setMax(most - least);
        bar.setProgress(value - least);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int v, boolean fromUser) {
                if (!fromUser) return;
                Look.put(MainActivity.this, key, v + least);
                showPreview();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                changed();
            }
        });
        page.addView(bar, rowParams(dp(8), dp(40)));
        return bar;
    }

    /** Saves are done: renew the placed widgets and the preview. */
    private void changed() {
        SagatWidget.refresh(this);
        showPreview();
    }

    private void showPreview() {
        preview.removeAllViews();
        View v = SagatWidget.build(this).apply(this, preview);
        v.setClickable(false);
        preview.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private TextView text(String s, int size, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLineSpacing(dp(3), 1f);
        return t;
    }

    private LinearLayout.LayoutParams rowParams(int top, int height) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
        p.topMargin = top;
        return p;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** AppWidgetManager.requestPinAppWidget (Android 8+), called by name: this app builds against an older SDK. */
    private boolean pin() {
        if (Build.VERSION.SDK_INT < 26) return false;
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(this);
            Method supported = AppWidgetManager.class.getMethod("isRequestPinAppWidgetSupported");
            if (!(Boolean) supported.invoke(manager)) return false;
            Method request = AppWidgetManager.class.getMethod("requestPinAppWidget", ComponentName.class, Bundle.class, android.app.PendingIntent.class);
            return (Boolean) request.invoke(manager, new ComponentName(this, SagatWidget.class), null, null);
        } catch (Exception e) {
            return false;
        }
    }
}
