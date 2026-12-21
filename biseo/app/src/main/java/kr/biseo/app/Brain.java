package kr.biseo.app;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.view.KeyEvent;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.json.JSONException;

/** 들은 말을 실제로 실행한다. */
final class Brain {
    static final class Reply {
        final String text; final Intent go; final boolean stop;
        Reply(String text, Intent go, boolean stop) { this.text = text; this.go = go; this.stop = stop; }
    }
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String CLAUDE = "com.anthropic.claude";

    private interface Work { String get() throws IOException, JSONException, Net.Fail; }

    static void run(Context c, String heard, Consumer<Reply> back) {
        Context app = c.getApplicationContext();
        Store s = new Store(app);
        String said = Say.after(heard, s.name());
        Say w = Say.parse(said == null || said.isEmpty() ? heard : said, LocalDate.now());
        switch (w.what) {
            case MEAL -> later(() -> Net.meal(s, w.date), back);
            case TIMETABLE -> later(() -> Net.timetable(s, w.date), back);
            case REPORT -> later(() -> report(s), back);
            case ASK -> {
                String key = s.apiKey();
                if (key.isEmpty()) back.accept(hand(app, w.text)); else later(() -> Net.claude(s, key, w.text), back);
            }
            default -> back.accept(now(app, s, w));
        }
    }

    private static void later(Work w, Consumer<Reply> back) {
        IO.execute(() -> {
            String t;
            try { t = w.get(); } catch (Net.Fail e) { t = e.getMessage(); } catch (IOException e) { t = "인터넷에 연결하지 못했어요."; } catch (JSONException e) { t = "받은 내용을 읽지 못했어요."; }
            String out = t;
            MAIN.post(() -> back.accept(say(out)));
        });
    }

    private static Reply say(String t) { return new Reply(t, null, false); }
    private static Reply go(String t, Intent i) { return new Reply(t, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), false); }

    /** API 키가 없으면 Claude 앱에 질문을 넘긴다 */
    private static Reply hand(Context c, String q) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, q).setPackage(CLAUDE);
        if (i.resolveActivity(c.getPackageManager()) != null) return go("Claude 앱에서 이어 갈게요.", i);
        return go("인터넷에서 찾아볼게요.", new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q));
    }

    private static String report(Store s) {
        LocalDate d = LocalDate.now();
        StringBuilder b = new StringBuilder(s.get("call").isEmpty() ? "" : s.get("call") + ", ").append("오늘은 ").append(Say.day(d)).append("이에요.");
        List<Store.Task> l = s.open();
        if (l.isEmpty()) b.append("\n남은 할 일은 없어요.");
        else { b.append("\n남은 할 일은 ").append(l.size()).append("개예요. "); for (int i = 0; i < Math.min(3, l.size()); i++) b.append(Store.line(l.get(i), d)).append(". "); }
        if (!s.get("school").isEmpty()) {
            if (!s.get("cls").isEmpty()) b.append("\n").append(quiet(() -> Net.timetable(s, d)));
            b.append("\n").append(quiet(() -> Net.meal(s, d)));
        }
        return b.toString().trim();
    }

    private static String quiet(Work w) { try { return w.get(); } catch (Exception e) { return ""; } }

    private static Reply now(Context c, Store s, Say w) {
        LocalDate d = LocalDate.now();
        AudioManager au = c.getSystemService(AudioManager.class);
        switch (w.what) {
            case STOP: return new Reply("네.", null, true);
            case HELP: return say("할 일 추가, 급식, 시간표, 알람, 타이머, 앱 열기, 손전등, 소리, 음악, 검색, 길 찾기를 바로 해요. 상태 보고라고 하면 오늘을 정리해 드려요.");
            case TIME: { LocalTime t = LocalTime.now(); return say("지금은 " + (t.getHour() < 12 ? "오전 " : "오후 ") + (t.getHour() % 12 == 0 ? 12 : t.getHour() % 12) + "시 " + t.getMinute() + "분이에요."); }
            case DATE: return say("오늘은 " + Say.day(d) + "이에요.");
            case BATTERY: return say("배터리는 " + c.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) + "퍼센트예요.");
            case TORCH: return say(torch(c, w.a == 1) ? (w.a == 1 ? "손전등을 켰어요." : "손전등을 껐어요.") : "손전등을 쓸 수 없어요.");
            case VOLUME:
                try {
                    if (w.a == 0) au.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
                    else for (int i = 0; i < 2; i++) au.adjustStreamVolume(AudioManager.STREAM_MUSIC, w.a > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                    return say(w.a == 0 ? "소리를 껐어요." : w.a > 0 ? "소리를 키웠어요." : "소리를 줄였어요.");
                } catch (SecurityException e) { return say("방해 금지 모드라서 소리를 바꿀 수 없어요."); }
            case MEDIA: {
                int k = new int[]{KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS}[w.a];
                au.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, k)); au.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, k));
                return new Reply(w.a == 0 ? "멈출게요." : "네.", null, true);
            }
            case TIMER: {
                int m = w.a / 60, sec = w.a % 60;
                return go((m > 0 ? m + "분 " : "") + (sec > 0 ? sec + "초 " : "") + "타이머를 시작할게요.", new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, w.a)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, w.b == 1 ? "공부" : s.name()).putExtra(AlarmClock.EXTRA_SKIP_UI, true));
            }
            case ALARM: {
                LocalDate next = LocalTime.of(w.a, w.b).isAfter(LocalTime.now()) ? d : d.plusDays(1);
                if (w.date != null && !w.date.equals(next)) return say("알람은 앞으로 24시간 안의 시간만 맞출 수 있어요. 그 뒤의 일은 할 일에 넣어 주세요.");
                return go((w.a < 12 ? "오전 " : "오후 ") + (w.a % 12 == 0 ? 12 : w.a % 12) + "시 " + (w.b > 0 ? w.b + "분 " : "") + "알람을 맞출게요.", new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, w.a).putExtra(AlarmClock.EXTRA_MINUTES, w.b).putExtra(AlarmClock.EXTRA_SKIP_UI, true));
            }
            case TASK_LIST: {
                List<Store.Task> l = s.open();
                if (l.isEmpty()) return say("남은 할 일이 없어요.");
                StringBuilder b = new StringBuilder("남은 할 일은 " + l.size() + "개예요.");
                for (int i = 0; i < Math.min(6, l.size()); i++) b.append("\n").append(Store.line(l.get(i), d)).append(".");
                return say(b.toString());
            }
            case TASK_ADD: {
                if (w.text.matches("할 ?일|일정|과제|숙제")) return say("무엇을 넣을지 함께 말해 주세요. 예를 들면, 내일까지 수학 숙제 추가해줘.");
                List<Store.Task> l = s.tasks();
                Store.Task t = new Store.Task(); t.title = w.text; t.due = w.date == null ? "" : w.date.toString();
                l.add(t); s.tasks(l);
                return say("할 일에 넣었어요. " + Store.line(t, d) + ".");
            }
            case TASK_DONE: case TASK_DEL: {
                List<Store.Task> l = s.tasks();
                int at = find(l, w.text);
                if (at < 0) return say(w.text + ", 할 일에서 찾지 못했어요.");
                String title = l.get(at).title;
                if (w.what == Say.Do.TASK_DEL) l.remove(at); else l.get(at).done = true;
                s.tasks(l);
                return say(title + (w.what == Say.Do.TASK_DEL ? ", 지웠어요." : ", 끝낸 것으로 바꿨어요."));
            }
            case NOTE_ADD: s.put("notes", (s.get("notes") + "\n" + w.text).trim()); return say("기억해 둘게요. " + w.text + ".");
            case NOTE_LIST: return say(s.get("notes").isEmpty() ? "적어 둔 메모가 없어요." : s.get("notes"));
            case SEARCH: return go(w.text + ", 검색할게요.", new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, w.text));
            case MAP: return go(w.text + ", 지도에서 찾을게요.", new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(w.text))));
            case DIAL: return go("번호를 띄울게요.", new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + w.text)));
            case OPEN: { Intent i = app(c, w.text); return i == null ? say(w.text + ", 그런 앱을 찾지 못했어요.") : go(w.text + ", 열게요.", i); }
            default: return say("다시 말해 주세요.");
        }
    }

    private static String flat(CharSequence s) { return s.toString().replaceAll("\\s+", "").toLowerCase(); }

    private static int find(List<Store.Task> l, String q) {
        String f = flat(q);
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < l.size(); i++) {
            String t = flat(l.get(i).title);
            if (!l.get(i).done && !f.isEmpty() && (pass == 0 ? t.equals(f) : t.contains(f) || f.contains(t))) return i;
        }
        return -1;
    }

    private static Intent app(Context c, String name) {
        PackageManager pm = c.getPackageManager();
        String f = flat(name);
        ResolveInfo best = null;
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String t = flat(r.loadLabel(pm));
            if (t.equals(f)) { best = r; break; }
            if (best == null && f.length() > 1 && (t.contains(f) || t.length() > 1 && f.contains(t))) best = r;
        }
        return best == null ? null : pm.getLaunchIntentForPackage(best.activityInfo.packageName);
    }

    private static boolean torch(Context c, boolean on) {
        CameraManager m = c.getSystemService(CameraManager.class);
        try {
            for (String id : m.getCameraIdList()) if (Boolean.TRUE.equals(m.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) { m.setTorchMode(id, on); return true; }
        } catch (Exception ignored) { }
        return false;
    }
}
