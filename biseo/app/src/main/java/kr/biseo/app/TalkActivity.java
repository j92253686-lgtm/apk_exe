package kr.biseo.app;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 지금 보던 화면 위에 뜨는 말하기 창. 열리면 바로 듣고, 답한 뒤 한 번 더 듣다가 조용하면 닫힌다. */
public final class TalkActivity extends Activity implements Voice.Ear {
    static volatile boolean showing;
    private Voice v; private CoreView core; private TextView said, reply; private boolean again, busy, asking;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        float d = getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x66000000);
        root.setOnClickListener(x -> finish());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL); box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = (int) (22 * d); box.setPadding(pad, (int) (10 * d), pad, (int) (34 * d));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(0xFF1F45C4); float r = 26 * d; bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0}); box.setBackground(bg);
        core = new CoreView(this); core.setContentDescription("다시 말하기"); core.setOnClickListener(x -> { again = false; begin(); });
        box.addView(core, new LinearLayout.LayoutParams((int) (170 * d), (int) (170 * d)));
        said = text(20); said.setTypeface(null, Typeface.BOLD); reply = text(18); reply.setPadding(0, (int) (8 * d), 0, 0);
        ScrollView sc = new ScrollView(this) {
            @Override protected void onMeasure(int w, int hh) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec((int) (260 * d), View.MeasureSpec.AT_MOST)); }
        };
        LinearLayout in = new LinearLayout(this); in.setOrientation(LinearLayout.VERTICAL); in.addView(said); in.addView(reply); sc.addView(in);
        box.addView(sc, new LinearLayout.LayoutParams(-1, -2));
        box.setOnClickListener(x -> { });
        root.addView(box, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
        v = new Voice(this, this);
        begin();
    }

    private TextView text(int sp) {
        TextView t = new TextView(this); t.setTextColor(0xFFFFFFFF); t.setTextSize(sp); t.setGravity(Gravity.CENTER); t.setLayoutParams(new LinearLayout.LayoutParams(-1, -2)); return t;
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); again = false; begin(); }
    @Override protected void onResume() { super.onResume(); showing = true; }
    @Override protected void onStop() { super.onStop(); showing = false; if (!isChangingConfigurations() && !asking) finish(); }
    @Override protected void onDestroy() { super.onDestroy(); showing = false; h.removeCallbacksAndMessages(null); if (v != null) v.close(); }

    private void begin() {
        if (!Voice.can(this)) { show("음성 인식을 쓸 수 없어요", "Google 앱이나 음성 인식 서비스를 켜 주세요."); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { if (!asking) { asking = true; requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); } return; }
        listen();
    }
    @Override public void onRequestPermissionsResult(int q, String[] p, int[] g) {
        asking = false;
        if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) listen(); else show("마이크를 허용해야 들을 수 있어요", "휴대폰 설정의 앱 권한에서 켜 주세요.");
    }

    private void listen() { showing = true; busy = false; h.removeCallbacksAndMessages(null); core.mode(CoreView.LISTEN); said.setText(again ? "더 시킬 일이 있나요?" : "말씀하세요"); if (!again) reply.setText(""); v.listen(); }
    private void show(String a, String b) { core.mode(CoreView.IDLE); said.setText(a); reply.setText(b); }

    @Override public void partial(String t) { if (!busy) said.setText(t); }
    @Override public void loud(float db) { core.loud(db); }
    @Override public void nothing(int e) {
        if (busy || isFinishing()) return;
        if (again) { finish(); return; }
        if (e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) show("인터넷에 연결하지 못했어요", "연결을 확인하고 고리를 눌러 다시 말해 주세요.");
        else show("잘 듣지 못했어요", "고리를 누르고 다시 말해 주세요.");
        h.postDelayed(this::finish, 8000);
    }
    @Override public void heard(String t) {
        busy = true; said.setText(t); reply.setText(""); core.mode(CoreView.THINK);
        Brain.run(this, t, r -> {
            if (isFinishing() || isDestroyed()) return;
            if (r.stop) { finish(); return; }
            reply.setText(r.text); core.mode(CoreView.SPEAK);
            v.say(r.text, () -> { if (r.go != null) open(r.go); else { again = true; listen(); } });
        });
    }
    private void open(Intent i) {
        try { startActivity(i); finish(); } catch (ActivityNotFoundException | SecurityException e) { show("열 수 있는 앱이 없어요", "필요한 앱이 깔려 있는지 확인해 주세요."); h.postDelayed(this::finish, 5000); }
    }
}
