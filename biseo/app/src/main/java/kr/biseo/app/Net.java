package kr.biseo.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 나이스 교육정보 개방 포털과 Claude API. 백그라운드에서만 부른다. */
final class Net {
    static final class Fail extends Exception { Fail(String m) { super(m); } }
    private static final String NEIS = "https://open.neis.go.kr/hub/";
    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;
    private static final JSONArray talk = new JSONArray();
    private static long talkAt;

    private static String read(HttpURLConnection c) throws IOException {
        InputStream in = c.getResponseCode() < 400 ? c.getInputStream() : c.getErrorStream();
        if (in == null) return "";
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int n; (n = in.read(b)) > 0 && o.size() < 2_000_000; ) o.write(b, 0, n);
        in.close();
        return o.toString("UTF-8");
    }

    private static JSONArray rows(Store s, String service, String query) throws IOException, JSONException {
        String key = s.get("neis");
        HttpURLConnection c = (HttpURLConnection) new URL(NEIS + service + "?Type=json&pIndex=1&pSize=" + (key.isEmpty() ? "5" : "100&KEY=" + enc(key)) + query).openConnection();
        c.setConnectTimeout(8000); c.setReadTimeout(10000);
        try {
            JSONArray a = new JSONObject(read(c)).optJSONArray(service);
            return a == null || a.length() < 2 ? new JSONArray() : a.getJSONObject(1).getJSONArray("row");
        } finally { c.disconnect(); }
    }

    private static String enc(String s) throws IOException { return URLEncoder.encode(s, "UTF-8"); }

    /** 학교 코드를 찾아 저장해 둔다 */
    private static JSONObject school(Store s) throws IOException, JSONException, Fail {
        String name = s.get("school"), region = s.get("region"), id = name + "|" + region;
        if (name.isEmpty()) throw new Fail("비서 앱에서 학교 이름을 먼저 정해 주세요.");
        if (s.get("codeFor").equals(id)) return new JSONObject(s.get("code"));
        JSONArray r = rows(s, "schoolInfo", "&SCHUL_NM=" + enc(name));
        List<JSONObject> hit = new ArrayList<>();
        for (int i = 0; i < r.length(); i++) {
            JSONObject o = r.getJSONObject(i);
            String where = o.optString("LCTN_SC_NM") + " " + o.optString("ORG_RDNMA");
            boolean ok = true;
            for (String w : region.split("\\s+")) if (!where.contains(w)) ok = false;
            if (ok) hit.add(o);
        }
        if (hit.isEmpty()) throw new Fail(name + ", 학교를 찾지 못했어요. 이름과 지역을 확인해 주세요.");
        JSONObject best = hit.get(0);
        int same = 0;
        for (JSONObject o : hit) if (o.optString("SCHUL_NM").equals(name)) { if (same++ == 0) best = o; }
        if (same > 1 || same == 0 && hit.size() > 1) throw new Fail("비슷한 학교가 여럿이에요. 비서 앱에서 정확한 이름과 지역을 적어 주세요.");
        s.put("code", best.toString()); s.put("codeFor", id);
        return best;
    }

    private static String at(JSONObject o) { return "&ATPT_OFCDC_SC_CODE=" + o.optString("ATPT_OFCDC_SC_CODE") + "&SD_SCHUL_CODE=" + o.optString("SD_SCHUL_CODE"); }

    static String meal(Store s, LocalDate d) throws IOException, JSONException, Fail {
        JSONArray r = rows(s, "mealServiceDietInfo", at(school(s)) + "&MLSV_YMD=" + d.format(YMD));
        if (r.length() == 0) return Say.day(d) + "에는 올라온 급식이 없어요.";
        StringBuilder b = new StringBuilder(Say.day(d)).append(" 급식이에요.");
        for (int i = 0; i < r.length(); i++) {
            JSONObject o = r.getJSONObject(i);
            String dish = o.optString("DDISH_NM").replaceAll("<br\\s*/?>", ", ").replaceAll("\\s*\\([\\d.\\s]+\\)", "").replaceAll("\\s+", " ").trim();
            b.append("\n").append(r.length() > 1 ? o.optString("MMEAL_SC_NM") + ": " : "").append(dish);
        }
        return b.toString();
    }

    /** 그날의 교시별 수업. 나이스는 날짜마다 시간표가 따로 있어서 바뀐 수업도 들어 있다. */
    private static Map<Integer, String> lessons(Store s, LocalDate d) throws IOException, JSONException, Fail {
        JSONObject c = school(s);
        String grade = s.get("grade").replaceAll("\\D", ""), cls = s.get("cls").replaceAll("반$", "").trim(), dept = s.get("dept");
        if (grade.isEmpty() || cls.isEmpty()) throw new Fail("비서 앱에서 학년과 반을 정해 주세요.");
        String kind = c.optString("SCHUL_KND_SC_NM"), service = kind.startsWith("초") ? "elsTimetable" : kind.startsWith("중") ? "misTimetable" : "hisTimetable";
        JSONArray r = rows(s, service, at(c) + "&ALL_TI_YMD=" + d.format(YMD) + "&GRADE=" + grade + "&CLASS_NM=" + enc(cls) + (dept.isEmpty() ? "" : "&DDDEP_NM=" + enc(dept)));
        Map<Integer, String> m = new TreeMap<>();
        for (int i = 0; i < r.length(); i++) {
            JSONObject o = r.getJSONObject(i);
            int p = o.optInt("PERIO");
            String t = o.optString("ITRT_CNTNT").replaceAll("^[-*\\s]+", "").trim();
            if (dept.isEmpty() && m.containsKey(p) && !m.get(p).equals(t)) throw new Fail("같은 반 번호가 여러 학과에 있어요. 비서 앱에서 학과를 적어 주세요.");
            if (p > 0 && !t.isEmpty()) m.put(p, t);
        }
        return m;
    }

    static String timetable(Store s, LocalDate d) throws IOException, JSONException, Fail {
        Map<Integer, String> now = lessons(s, d);
        if (now.isEmpty()) return Say.day(d) + "에는 올라온 시간표가 없어요.";
        StringBuilder b = new StringBuilder(Say.day(d)).append(" 시간표예요.\n");
        for (Map.Entry<Integer, String> e : now.entrySet()) b.append(e.getKey() > now.keySet().iterator().next() ? ", " : "").append(e.getKey()).append("교시 ").append(e.getValue());
        Map<Integer, String> was = lessons(s, d.minusWeeks(1));
        List<String> diff = new ArrayList<>();
        for (Map.Entry<Integer, String> e : now.entrySet()) if (was.containsKey(e.getKey()) && !was.get(e.getKey()).equals(e.getValue())) diff.add(e.getKey() + "교시가 " + was.get(e.getKey()) + "에서 " + e.getValue());
        if (!diff.isEmpty()) b.append("\n지난주와 달라졌어요. ").append(diff.size() > 3 ? diff.size() + "개 교시가 바뀌었어요." : String.join(", ", diff) + "로 바뀌었어요.");
        if (s.get("neis").isEmpty() && now.size() == 5) b.append("\n6교시부터는 나이스 인증키를 넣어야 볼 수 있어요.");
        return b.toString();
    }

    static String claude(Store s, String key, String q) throws IOException, JSONException, Fail {
        synchronized (talk) {
            if (System.currentTimeMillis() - talkAt > 600_000) while (talk.length() > 0) talk.remove(0);
            while (talk.length() > 8) { talk.remove(0); talk.remove(0); }
            StringBuilder ctx = new StringBuilder();
            for (Store.Task t : s.open()) if (ctx.length() < 1500) ctx.append("- ").append(Store.line(t, LocalDate.now())).append("\n");
            JSONArray ms = new JSONArray(talk.toString()).put(new JSONObject().put("role", "user").put("content", q));
            String call = s.get("call");
            JSONObject body = new JSONObject().put("model", "claude-haiku-5-5").put("max_tokens", 500)
                .put("system", "너는 휴대폰 음성 비서 \"" + s.name() + "\"이다. 소리로 읽히므로 한국어 존댓말로 두세 문장 안에 답하고 기호나 목록을 쓰지 않는다."
                    + (call.isEmpty() ? "" : " 사용자를 가끔 \"" + call + "\"(이)라고 부른다.") + " 과제 답은 대신 써 주지 말고 푸는 방법을 알려 준다. 최신 정보는 모를 수 있다고 밝힌다. 오늘은 "
                    + LocalDate.now() + "이다.\n남은 할 일(참고용):\n" + (ctx.length() == 0 ? "없음" : ctx)).put("messages", ms);
            HttpURLConnection c = (HttpURLConnection) new URL("https://api.anthropic.com/v1/messages").openConnection();
            try {
                c.setConnectTimeout(10000); c.setReadTimeout(40000); c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setRequestProperty("content-type", "application/json"); c.setRequestProperty("x-api-key", key); c.setRequestProperty("anthropic-version", "2023-06-01");
                try (OutputStream o = c.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                int code = c.getResponseCode();
                String r = read(c);
                if (code == 401 || code == 403) throw new Fail("API 키가 맞지 않아요. 비서 앱에서 다시 넣어 주세요.");
                if (code == 429) throw new Fail("요청이 많거나 한도에 닿았어요. 잠시 뒤에 다시 물어봐 주세요.");
                if (code >= 400) throw new Fail("답을 받지 못했어요. 오류 번호는 " + code + "이에요.");
                JSONArray a = new JSONObject(r).getJSONArray("content");
                StringBuilder t = new StringBuilder();
                for (int i = 0; i < a.length(); i++) t.append(a.getJSONObject(i).optString("text"));
                String out = t.toString().replaceAll("[*#`]", "").trim();
                if (out.isEmpty()) throw new Fail("답이 비어 있어요. 다시 물어봐 주세요.");
                talk.put(new JSONObject().put("role", "user").put("content", q)).put(new JSONObject().put("role", "assistant").put("content", out));
                talkAt = System.currentTimeMillis();
                return out;
            } finally { c.disconnect(); }
        }
    }
}
