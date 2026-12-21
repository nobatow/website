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

        Calendar now = Calendar.getInstance();
        int month = now.get(Calendar.MONTH);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
        views.setTextViewText(R.id.weekday, DAYS[now.get(Calendar.DAY_OF_WEEK) - 1]);
        views.setTextViewText(R.id.month_year, MONTHS[month] + " " + now.get(Calendar.YEAR));
        views.setTextViewText(R.id.leaf_month, SHORT[month]);
        views.setTextViewText(R.id.leaf_day, String.valueOf(now.get(Calendar.DAY_OF_MONTH)));

        // A tap opens the phone's Clock app on its alarms.
        Intent clock = new Intent("android.intent.action.SHOW_ALARMS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        views.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(context, 0, clock, FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));

        manager.updateAppWidget(ids, views);

        Calendar next = Calendar.getInstance();
        next.add(Calendar.DAY_OF_MONTH, 1);
        next.set(Calendar.HOUR_OF_DAY, 0);
        next.set(Calendar.MINUTE, 0);
        next.set(Calendar.SECOND, 5);
        next.set(Calendar.MILLISECOND, 0);
        alarms(context).set(AlarmManager.RTC, next.getTimeInMillis(), midnightIntent(context));
    }

    static AlarmManager alarms(Context context) {
        return (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    }

    static PendingIntent midnightIntent(Context context) {
        Intent intent = new Intent(context, SagatWidget.class).setAction(MIDNIGHT);
        return PendingIntent.getBroadcast(context, 1, intent, FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
