package tm.sagat;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import java.lang.reflect.Method;

/** Says how to place the widget, and offers a button that asks the launcher to place it. */
public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        findViewById(R.id.add).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ((TextView) findViewById(R.id.status)).setText(pin() ? R.string.pin_asked : R.string.pin_unsupported);
            }
        });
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
