package kr.biseo.app;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.time.LocalDate;
import java.util.List;

/** 설정과 할 일 */
public final class MainActivity extends Activity {
    private Store s; private LinearLayout box, list; private Switch wake; private float d; private boolean wantWake;
    private final String[] keys = {"name", "call", "school", "region", "grade", "cls"};
    private final EditText[] fields = new EditText[keys.length];

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        s = new Store(this); d = getResources().getDisplayMetrics().density;
        ScrollView sc = new ScrollView(this); sc.setFitsSystemWindows(true); sc.setBackgroundColor(0xFFFFFFFF);
        box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); int p = (int) (20 * d); box.setPadding(p, p, p, p * 2); sc.addView(box); setContentView(sc);
        text("비서", 30, true); text("앱을 열지 않고 불러서 바로 시켜요.", 16, false);
        button("처음 설정 이어서 하기", () -> { s.put("step", "0"); setup(); });
        button("지금 말해 보기", () -> startActivity(new Intent(this, TalkActivity.class)));
        text("앱 밖에서 부르기", 20, true);
        text("기본 비서로 정하면 홈 버튼이나 측면 버튼을 길게 눌러 부를 수 있어요. 휴대폰마다 누르는 버튼이 달라요.", 15, false);
        button("기본 비서로 정하기", this::assistant);
        button("홈 화면에 마이크 버튼 놓기", this::pin);
        wake = new Switch(this); wake.setText("이름 부르면 듣기 (시험 기능)"); wake.setTextSize(17); wake.setTextColor(0xFF17171A); wake.setPadding(0, (int) (14 * d), 0, (int) (6 * d)); box.addView(wake);
        wake.setOnClickListener(x -> wake(wake.isChecked()));
        text("켜 두면 마이크를 계속 써서 배터리가 빨리 닳고, 휴대폰에 따라 듣기 시작하는 소리가 되풀이될 수 있어요. 휴대폰을 껐다 켜면 다시 켜야 해요.", 14, false);
        button("다른 앱 위에 표시 허용하기", () -> open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())), new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)));
        text("이름을 불러서 다른 앱을 열게 할 때만 필요해요.", 14, false);
        text("나와 학교", 20, true);
        String[] hint = {"비서 이름 (예: 하루)", "나를 부를 말 (예: 대장님)", "학교 이름 (예: 한빛중학교)", "지역 (예: 서울 강남구)", "학년", "반"};
        for (int i = 0; i < keys.length; i++) fields[i] = field(hint[i], s.get(keys[i]), i == 4 ? InputType.TYPE_CLASS_NUMBER : InputType.TYPE_CLASS_TEXT);
        text("급식과 시간표를 나이스 교육정보 개방 포털에서 가져와요.", 14, false);
        button("저장", () -> { store(); toast("저장했어요."); });
        text("Claude에게 물어보기", 20, true);
        text("키가 없으면 어려운 질문은 Claude 앱으로 넘겨요. API 키를 넣으면 여기서 바로 답하지만, 쓴 만큼 요금이 나오고 질문과 남은 할 일이 Anthropic으로 전송돼요.", 15, false);
        EditText k = field(s.apiKey().isEmpty() ? "Claude API 키 (선택)" : "키가 저장돼 있어요. 바꾸려면 새로 넣으세요.", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        button("키 저장 (비우면 지움)", () -> { boolean ok = s.apiKey(k.getText().toString()); toast(!ok ? "저장하지 못했어요." : k.getText().length() == 0 ? "키를 지웠어요." : "휴대폰에 암호화해 저장했어요."); k.setText(""); });
        text("할 일", 20, true);
        list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); box.addView(list);
        text("이렇게 말해 보세요", 20, true);
        text("금요일까지 영어 단어 외우기 추가해줘\n오늘 급식 뭐야\n내일 시간표 알려줘\n25분 타이머\n내일 아침 7시에 깨워줘\n유튜브 열어줘\n손전등 켜줘\n상태 보고", 16, false);
    }

    @Override protected void onResume() { super.onResume(); wake.setChecked(WakeService.on); tasks(); setup(); }
    @Override protected void onPause() { super.onPause(); store(); }

    private void pin() {
        AppWidgetManager m = getSystemService(AppWidgetManager.class);
        if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(new ComponentName(this, TalkWidget.class), null, null)) toast("홈 화면을 길게 눌러 위젯에서 비서를 골라 주세요.");
    }
    private void assistant() { open(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); }

    /** 처음 열면 마이크, 기본 비서, 홈 화면 버튼을 차례로 띄운다. 돌아올 때마다 다음 단계로 간다. */
    private void setup() {
        switch (s.get("step")) {
            case "", "0" -> { s.put("step", "1"); if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) ask(); else setup(); }
            case "1" -> { s.put("step", "2"); toast("디지털 어시스턴트 앱에서 비서를 고른 뒤 뒤로 가기를 눌러 주세요."); assistant(); }
            case "2" -> { s.put("step", "3"); box.postDelayed(() -> { try { pin(); } catch (IllegalStateException ignored) { } }, 700); }
            case "3" -> { s.put("step", "4"); if (s.get("school").isEmpty()) toast("이제 아래에서 이름과 학교를 써 주세요."); }
            default -> { }
        }
    }

    private void ask() {
        requestPermissions(Build.VERSION.SDK_INT >= 33 ? new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS} : new String[]{Manifest.permission.RECORD_AUDIO}, 1);
    }
    @Override public void onRequestPermissionsResult(int q, String[] p, int[] g) {
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (!mic) { wake.setChecked(false); toast("마이크를 허용해야 말을 들을 수 있어요."); } else if (wantWake) wake(true);
        wantWake = false;
    }
    private void wake(boolean on) {
        if (on && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { wantWake = true; ask(); return; }
        store(); WakeService.set(this, on);
        if (on) toast("\"" + s.name() + (Say.batchim(s.name()) ? "아" : "야") + "\" 하고 불러 보세요.");
    }
    private void store() { for (int i = 0; i < keys.length; i++) s.put(keys[i], fields[i].getText().toString()); }

    private void tasks() {
        list.removeAllViews();
        List<Store.Task> l = s.open();
        if (l.isEmpty()) { list.addView(view("남은 할 일이 없어요.", 16, false)); return; }
        for (Store.Task t : l) {
            Button x = make(Store.line(t, LocalDate.now()) + "   완료");
            x.setOnClickListener(y -> { List<Store.Task> a = s.tasks(); for (Store.Task z : a) if (!z.done && z.title.equals(t.title) && z.due.equals(t.due)) { z.done = true; break; } s.tasks(a); tasks(); });
            list.addView(x);
        }
    }

    private void open(Intent a, Intent b) { try { startActivity(a); } catch (ActivityNotFoundException e) { try { startActivity(b); } catch (ActivityNotFoundException f) { toast("휴대폰 설정에서 직접 찾아 주세요."); } } }
    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }
    private TextView view(String t, int sp, boolean head) {
        TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(sp < 16 ? 0xFF5D5D66 : 0xFF17171A); v.setLineSpacing(0, 1.2f);
        if (head) v.setTypeface(null, Typeface.BOLD);
        v.setPadding(0, (int) ((head ? 26 : 4) * d), 0, (int) (6 * d)); return v;
    }
    private void text(String t, int sp, boolean head) { box.addView(view(t, sp, head)); }
    private Button make(String t) { Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setTextSize(16); return b; }
    private void button(String t, Runnable r) { Button b = make(t); b.setOnClickListener(x -> r.run()); box.addView(b); }
    private EditText field(String hint, String v, int type) { EditText e = new EditText(this); e.setHint(hint); e.setText(v); e.setInputType(type); e.setSingleLine(); e.setTextColor(0xFF17171A); e.setHintTextColor(0xFF6D6D76); box.addView(e); return e; }
}
