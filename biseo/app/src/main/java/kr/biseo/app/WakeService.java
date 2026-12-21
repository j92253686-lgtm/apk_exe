package kr.biseo.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.SpeechRecognizer;

/** 이름을 부르면 듣는다(시험 기능). 직접 켤 때만 돌고, 켜 둔 동안 알림이 떠 있으며 거기서 끌 수 있다. */
public final class WakeService extends Service implements Voice.Ear {
    static final String OFF = "off";
    static volatile boolean on;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Voice v; private long follow; private boolean busy; private int fails;

    static void set(Context c, boolean start) {
        Intent i = new Intent(c, WakeService.class);
        if (start) c.startForegroundService(i); else c.stopService(i);
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (i != null && OFF.equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("wake", "이름 부르기", NotificationManager.IMPORTANCE_LOW));
        PendingIntent off = PendingIntent.getService(this, 1, new Intent(this, WakeService.class).setAction(OFF), PendingIntent.FLAG_IMMUTABLE);
        String n = new Store(this).name();
        Notification note = new Notification.Builder(this, "wake").setSmallIcon(R.drawable.ic_mic).setContentTitle("\"" + n + (Say.batchim(n) ? "아" : "야") + "\" 하고 불러 주세요")
            .setContentText("마이크를 켜 두고 있어요").setOngoing(true).addAction(new Notification.Action.Builder(null, "끄기", off).build()).build();
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE); else startForeground(1, note);
        } catch (RuntimeException e) { stopSelf(); return START_NOT_STICKY; }
        if (!on) { on = true; v = new Voice(this, this); loop(300); }
        return START_NOT_STICKY;
    }
    @Override public void onDestroy() { on = false; h.removeCallbacksAndMessages(null); if (v != null) v.close(); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }

    /** 다른 화면을 멋대로 열지 않고, 누르면 열리는 알림을 띄운다 */
    private void ask(Brain.Reply r) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("open", "눌러서 열기", NotificationManager.IMPORTANCE_HIGH));
        nm.notify(2, new Notification.Builder(this, "open").setSmallIcon(R.drawable.ic_mic).setContentTitle(r.text).setContentText("누르면 열려요").setAutoCancel(true).setTimeoutAfter(60000)
            .setContentIntent(PendingIntent.getActivity(this, 4, r.go, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
    }

    private void loop(long wait) {
        h.removeCallbacksAndMessages(null); busy = false;
        h.postDelayed(() -> { if (!on) return; if (TalkActivity.showing) loop(1500); else v.listen(); }, wait);
    }
    @Override public void partial(String t) { }
    @Override public void loud(float db) { }
    @Override public void nothing(int e) {
        if (busy) return;
        if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { stopSelf(); return; }
        boolean silent = e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
        fails = silent ? 0 : Math.min(fails + 1, 6);
        loop(silent ? 250 : 1000L << fails);
    }
    @Override public void heard(String t) {
        fails = 0;
        String cmd = Say.after(t, new Store(this).name());
        if (cmd == null && System.currentTimeMillis() < follow) cmd = t;
        if (cmd == null) { loop(200); return; }
        busy = true; follow = System.currentTimeMillis() + 12000;
        if (cmd.isEmpty()) { v.say("네.", () -> { follow = System.currentTimeMillis() + 9000; loop(50); }); return; }
        Brain.run(this, cmd, r -> {
            if (!on) return;
            if (r.stop) { follow = 0; loop(200); return; }
            if (r.go != null) ask(r);
            v.say(r.go == null ? r.text : r.text + " 알림을 눌러 주세요.", () -> {
                follow = System.currentTimeMillis() + 12000; loop(200);
            });
        });
    }
}
