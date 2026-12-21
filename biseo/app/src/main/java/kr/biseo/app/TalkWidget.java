package kr.biseo.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** 홈 화면 마이크 버튼 */
public final class TalkWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget);
        r.setOnClickPendingIntent(R.id.mic, PendingIntent.getActivity(c, 3, new Intent(c, TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE));
        m.updateAppWidget(ids, r);
    }
}
