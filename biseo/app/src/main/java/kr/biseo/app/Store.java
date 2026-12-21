package kr.biseo.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 할 일, 메모, 설정. 모두 이 휴대폰에만 있다. */
final class Store {
    private final SharedPreferences p;
    Store(Context c) { p = c.getApplicationContext().getSharedPreferences("biseo", Context.MODE_PRIVATE); }

    String get(String k) { return p.getString(k, ""); }
    void put(String k, String v) { p.edit().putString(k, v == null ? "" : v.trim()).apply(); }
    String name() { String n = get("name"); return n.isEmpty() ? "비서" : n; }

    static final class Task { String title = "", due = ""; boolean done; }

    synchronized List<Task> tasks() {
        List<Task> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString("tasks", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); Task t = new Task(); t.title = o.optString("t"); t.due = o.optString("d"); t.done = o.optBoolean("x"); l.add(t); }
        } catch (JSONException ignored) { }
        return l;
    }

    synchronized void tasks(List<Task> l) {
        JSONArray a = new JSONArray();
        try { for (Task t : l) a.put(new JSONObject().put("t", t.title).put("d", t.due).put("x", t.done)); } catch (JSONException ignored) { }
        p.edit().putString("tasks", a.toString()).apply();
    }

    List<Task> open() {
        List<Task> l = tasks();
        l.removeIf(t -> t.done);
        l.sort((x, y) -> (x.due.isEmpty() ? "9" : x.due).compareTo(y.due.isEmpty() ? "9" : y.due));
        return l;
    }

    static String line(Task t, LocalDate today) {
        if (t.due.isEmpty()) return t.title;
        LocalDate d = LocalDate.parse(t.due);
        return t.title + (d.isBefore(today) ? ", 마감이 지났어요" : d.equals(today) ? ", 오늘까지" : d.equals(today.plusDays(1)) ? ", 내일까지" : ", " + Say.day(d) + "까지");
    }

    // API 키는 안드로이드 키 저장소로 암호화해서 둔다
    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias("biseo")) return (SecretKey) ks.getKey("biseo", null);
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder("biseo", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    boolean apiKey(String v) {
        if (v.trim().isEmpty()) { p.edit().remove("key").apply(); return true; }
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV(), e = c.doFinal(v.trim().getBytes(StandardCharsets.UTF_8));
            p.edit().putString("key", Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(e, Base64.NO_WRAP)).apply();
            return true;
        } catch (Exception e) { return false; }
    }

    String apiKey() {
        String[] s = p.getString("key", "").split(":");
        if (s.length != 2) return "";
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(s[0], Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(s[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) { return ""; }
    }
}
