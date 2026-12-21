package kr.biseo.app;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

/** 빠른 설정에서 누르면 말하기 창을 연다. */
public final class TalkTile extends TileService {
    @SuppressLint("StartActivityAndCollapseDeprecated") @SuppressWarnings("deprecation")
    @Override public void onClick() {
        Intent i = new Intent(this, TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 2, i, PendingIntent.FLAG_IMMUTABLE)); else startActivityAndCollapse(i);
    }
}
