package tm.sagat;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import java.util.Calendar;

/** Home screen clock: the time ticks by itself (TextClock), the date is set here and renewed at midnight. */
public class SagatWidget extends AppWidgetProvider {
    static final String MIDNIGHT = "tm.sagat.MIDNIGHT";
    static final int FLAG_IMMUTABLE = 0x04000000; // PendingIntent.FLAG_IMMUTABLE, API 23+

    static final String[] DAYS = {"Ýekşenbe", "Duşenbe", "Sişenbe", "Çarşenbe", "Penşenbe", "Anna", "Şenbe"}; // Calendar.SUNDAY is 1
    static final String[] MONTHS = {"Ýanwar", "Fewral", "Mart", "Aprel", "Maý", "Iýun", "Iýul", "Awgust", "Sentýabr", "Oktýabr", "Noýabr", "Dekabr"};
    static final int[] CLOCKS = {R.id.clock, R.id.clock_on, R.id.clock_off};
    static final String[] SHORT = {"ÝAN", "FEW", "MAR", "APR", "MAÝ", "IÝN", "IÝL", "AWG", "SEN", "OKT", "NOÝ", "DEK"};

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        refresh(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        if (MIDNIGHT.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                || Intent.ACTION_DATE_CHANGED.equals(action)
                || "android.intent.action.MY_PACKAGE_REPLACED".equals(action)) {
            refresh(context);
        }
    }

    @Override
    public void onDisabled(Context context) {
        alarms(context).cancel(midnightIntent(context));
    }

    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, SagatWidget.class));
        if (ids == null || ids.length == 0) return;

        manager.updateAppWidget(ids, build(context));

        Calendar next = Calendar.getInstance();
        next.add(Calendar.DAY_OF_MONTH, 1);
        next.set(Calendar.HOUR_OF_DAY, 0);
        next.set(Calendar.MINUTE, 0);
        next.set(Calendar.SECOND, 5);
        next.set(Calendar.MILLISECOND, 0);
        alarms(context).set(AlarmManager.RTC, next.getTimeInMillis(), midnightIntent(context));
    }

    /** The widget as it shows now, with the person's colors. The app shows the same views as its preview. */
    static RemoteViews build(Context context) {
        Calendar now = Calendar.getInstance();
        int month = now.get(Calendar.MONTH);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
        views.setTextViewText(R.id.weekday, DAYS[now.get(Calendar.DAY_OF_WEEK) - 1]);
        views.setTextViewText(R.id.month_year, MONTHS[month] + " " + now.get(Calendar.YEAR));
        views.setTextViewText(R.id.leaf_month, SHORT[month]);
        views.setTextViewText(R.id.leaf_day, String.valueOf(now.get(Calendar.DAY_OF_MONTH)));

        // Colors left on AUTO keep the layout's own, which follow light and dark mode.
        Look look = Look.of(context);
        int ground = look.ground();
        if (ground != Look.AUTO) views.setInt(R.id.bg, "setColorFilter", ground);
        views.setInt(R.id.bg, "setImageAlpha", Math.round(look.alpha * 2.55f));
        // The blinking colon is a flipper of 2 clocks; the still one stands in its place when blinking is off.
        views.setViewVisibility(R.id.clock, look.blink ? android.view.View.GONE : android.view.View.VISIBLE);
        views.setViewVisibility(R.id.flipper, look.blink ? android.view.View.VISIBLE : android.view.View.GONE);
        views.setViewVisibility(R.id.seconds, look.seconds ? android.view.View.VISIBLE : android.view.View.GONE);
        for (int id : CLOCKS) {
            if (look.clock != Look.AUTO) views.setTextColor(id, look.clock);
        }
        if (look.clock != Look.AUTO) views.setTextColor(R.id.seconds, Look.faded(look.clock, 0.7f));
        if (look.date != Look.AUTO) {
            views.setTextColor(R.id.weekday, look.date);
            views.setTextColor(R.id.month_year, Look.faded(look.date, 0.75f));
        }
        int sp = android.util.TypedValue.COMPLEX_UNIT_SP;
        for (int id : CLOCKS) views.setTextViewTextSize(id, sp, look.clockSize);
        views.setTextViewTextSize(R.id.seconds, sp, Math.max(12, Math.round(look.clockSize * 0.5f)));
        views.setTextViewTextSize(R.id.weekday, sp, look.dateSize);
        views.setTextViewTextSize(R.id.month_year, sp, Math.max(10, look.dateSize - 2));
        views.setTextViewTextSize(R.id.leaf_day, sp, look.leafSize);
        views.setTextViewTextSize(R.id.leaf_month, sp, Math.max(10, Math.round(look.leafSize * 0.46f)));
        if (look.leaf != Look.AUTO) {
            views.setInt(R.id.leaf_head, "setColorFilter", look.leaf);
            views.setTextColor(R.id.leaf_month, onColor(look.leaf));
        }

        // A tap opens the phone's Clock app on its alarms.
        Intent clock = new Intent("android.intent.action.SHOW_ALARMS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        views.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(context, 0, clock, FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return views;
    }

    /** White or near black, whichever reads better on the color. */
    static int onColor(int color) {
        double l = 0.2126 * channel(android.graphics.Color.red(color)) + 0.7152 * channel(android.graphics.Color.green(color)) + 0.0722 * channel(android.graphics.Color.blue(color));
        return (1.05 / (l + 0.05)) >= ((l + 0.05) / 0.05) ? 0xFFFFFFFF : 0xFF14171C;
    }

    private static double channel(int v) {
        double c = v / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    static AlarmManager alarms(Context context) {
        return (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    }

    static PendingIntent midnightIntent(Context context) {
        Intent intent = new Intent(context, SagatWidget.class).setAction(MIDNIGHT);
        return PendingIntent.getBroadcast(context, 1, intent, FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
