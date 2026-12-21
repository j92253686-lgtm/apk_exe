package kr.biseo.app;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 들은 말을 할 일로 바꾼다. 안드로이드에 기대지 않아 따로 시험할 수 있다. */
final class Say {
    enum Do { STOP, HELP, TIME, DATE, BATTERY, TORCH, VOLUME, MEDIA, TIMER, ALARM, MEAL, TIMETABLE, REPORT,
        TASK_LIST, TASK_ADD, TASK_DONE, TASK_DEL, NOTE_ADD, NOTE_LIST, OPEN, SEARCH, MAP, DIAL, ASK }

    final Do what; final String text; final int a, b; final LocalDate date;

    private Say(Do what, String text, int a, int b, LocalDate date) { this.what = what; this.text = text; this.a = a; this.b = b; this.date = date; }
    private static Say of(Do d) { return new Say(d, "", 0, 0, null); }
    private static Say of(Do d, String t) { return new Say(d, t.trim(), 0, 0, null); }
    private static Say of(Do d, int a, int b) { return new Say(d, "", a, b, null); }

    private static final String END = "\\s*(해|하여|좀)?\\s*(줘|줘요|주세요|줄래|봐|라)?$";
    private static final String DAYS = "월화수목금토일";
    private static final Pattern WHEN = Pattern.compile("(오늘|내일|모레|글피|(다음\\s*주\\s*)?([월화수목금토일])요일|(?:(\\d{1,2})월\\s*)?(\\d{1,2})일)(까지|에|날)?(?=\\s|$)");
    private static final String[] HOURS = {"열두", "열한", "열", "아홉", "여덟", "일곱", "여섯", "다섯", "네", "세", "두", "한"};
    private static final int[] HOUR_N = {12, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1};

    /** 말 속의 날짜. 없으면 null */
    static LocalDate date(String s, LocalDate today) {
        Matcher m = WHEN.matcher(s);
        if (!m.find()) return null;
        String w = m.group(1);
        if (w.equals("오늘")) return today;
        if (w.equals("내일")) return today.plusDays(1);
        if (w.equals("모레")) return today.plusDays(2);
        if (w.equals("글피")) return today.plusDays(3);
        if (m.group(3) != null) {
            DayOfWeek d = DayOfWeek.of(DAYS.indexOf(m.group(3)) + 1);
            if (m.group(2) != null) return today.minusDays(today.getDayOfWeek().getValue() - 1).plusWeeks(1).plusDays(d.getValue() - 1);
            return today.plusDays((d.getValue() - today.getDayOfWeek().getValue() + 7) % 7);
        }
        try {
            int day = Integer.parseInt(m.group(5));
            LocalDate d = m.group(4) != null ? LocalDate.of(today.getYear(), Integer.parseInt(m.group(4)), day) : today.withDayOfMonth(day);
            if (d.isBefore(today)) d = m.group(4) != null ? d.plusYears(1) : d.plusMonths(1);
            return d;
        } catch (RuntimeException e) { return null; }
    }

    private static String cut(String s) { return WHEN.matcher(s).replaceFirst("").replaceAll("\\s+", " ").trim(); }

    static boolean batchim(String s) {
        if (s.isEmpty()) return false;
        int c = s.charAt(s.length() - 1) - 0xAC00;
        return c >= 0 && c < 11172 && c % 28 > 0;
    }

    /** 끝에 붙은 을·를을 뗀다. "가을"의 을은 그대로 둔다. */
    static String object(String s) {
        s = s.trim();
        if (s.length() < 2) return s;
        String head = s.substring(0, s.length() - 1);
        if (s.endsWith("를") && !batchim(head) || s.endsWith("을") && batchim(head)) return head.trim();
        return s;
    }

    private static String words(String s) {
        for (int i = 0; i < HOURS.length; i++) s = s.replaceAll("(^|\\s)" + HOURS[i] + "\\s*시(?!작)", "$1" + HOUR_N[i] + "시");
        return s.replaceAll("시\\s*반", "시 30분").replaceAll("시간\\s*반", "시간 30분");
    }

    static Say parse(String raw, LocalDate today) {
        String t = words(raw.trim().replaceAll("[.!?~]+$", "").replaceAll("\\s+", " "));
        Matcher m;
        if (t.matches("(그만|됐어|닫아|취소|아니야|고마워|끝|종료)(\\s?(줘|해|해줘|요))?")) return of(Do.STOP);
        if (t.matches(".*(뭐 ?할 수 있어|할 수 있는 (일|거|것)|도움말|사용법).*")) return of(Do.HELP);
        if (t.matches("(지금 )?(몇 ?시|시간)( ?(야|이야|알려 ?줘|이에요|예요))?")) return of(Do.TIME);
        if (t.matches("(오늘 )?(며칠|날짜|무슨 ?요일).{0,8}")) return of(Do.DATE);
        if (t.matches(".*배터리.*")) return of(Do.BATTERY);
        if (t.matches(".*(손전등|플래시|후레쉬).*")) return of(Do.TORCH, t.matches(".*(꺼|끄).*") ? 0 : 1, 0);
        if (t.contains("알람") || t.contains("깨워")) {
            m = Pattern.compile("(오전|오후|아침|저녁|밤|새벽)?\\s*(\\d{1,2})\\s*시\\s*(?:(\\d{1,2})\\s*분)?").matcher(t);
            if (m.find()) {
                int h = Integer.parseInt(m.group(2)), n = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
                String p = m.group(1) == null ? "" : m.group(1);
                if (p.matches("오후|저녁|밤") && h < 12 && !(p.equals("밤") && h < 5)) h += 12;
                if (p.matches("오전|새벽|아침|밤") && h == 12) h = 0;
                if (h < 24 && n < 60) return new Say(Do.ALARM, "", h, n, date(t, today));
            }
        }
        m = Pattern.compile("(?:(\\d+)\\s*시간)?\\s*(?:(\\d+)\\s*분)?\\s*(?:(\\d+)\\s*초)?").matcher(t);
        if (t.matches(".*(타이머|집중).*") || t.matches(".*\\d\\s*(분|초|시간).*(재 ?줘|세 ?줘|맞춰|뒤에 알려).*")) {
            int sec = 0;
            while (m.find()) {
                int v = num(m.group(1)) * 3600 + num(m.group(2)) * 60 + num(m.group(3));
                if (v > 0) { sec = v; break; }
            }
            if (sec > 0 || t.matches(".*(타이머).*(시작|켜|맞춰).*")) return of(Do.TIMER, Math.min(sec > 0 ? sec : 1500, 86400), 0);
        }
        if (t.matches("(자 )?공부 ?(시작|하자)(해|할게)?.{0,3}")) return of(Do.TIMER, 1500, 1);
        if (t.matches(".*(급식|점심 ?메뉴|식단).*") && !t.matches(".*(추가|검색).*")) return new Say(Do.MEAL, "", 0, 0, or(date(t, today), today));
        if (t.matches(".*시간표.*") && !t.matches(".*(추가|검색).*")) return new Say(Do.TIMETABLE, "", 0, 0, or(date(t, today), today));
        if (t.matches("(오늘 )?(상태 ?|현황 ?|오늘 ?)?(보고|브리핑)" + END)) return of(Do.REPORT);
        if (t.matches(".*(소리|볼륨|음량).*")) {
            if (t.matches(".*(올려|높여|크게|키워).*")) return of(Do.VOLUME, 1, 0);
            if (t.matches(".*(내려|낮춰|작게|줄여).*")) return of(Do.VOLUME, -1, 0);
            if (t.matches(".*(꺼|끄|없애|음소거).*")) return of(Do.VOLUME, 0, 0);
        }
        if (t.matches("(음악|노래|곡|다음 ?곡|다음 ?노래|이전 ?곡|이전 ?노래)(을|를)?\\s*(으로|로)?\\s*(틀어|재생|켜|멈춰|꺼|정지|넘겨|일시 ?정지)?" + END)) {
            if (t.startsWith("다음") || t.contains("넘겨")) return of(Do.MEDIA, 2, 0);
            if (t.startsWith("이전")) return of(Do.MEDIA, 3, 0);
            return of(Do.MEDIA, t.matches(".*(멈춰|꺼|정지).*") ? 0 : 1, 0);
        }
        if (t.matches("(오늘 |남은 |내 )?(할 ?일|일정|과제|숙제)(이|은|는|을|를| 목록)?\\s*(뭐|머|알려|보여|있|말해|읽어).*")) return of(Do.TASK_LIST);
        if (t.matches("(메모|노트|기억한 ?(거|것))(을|를|이|은)?\\s*(뭐|알려|보여|읽어|말해).*")) return of(Do.NOTE_LIST);
        m = Pattern.compile("^(.+?)(?:이라고|라고|고|을|를)?\\s*(기억|메모)\\s*(해|해 ?둬|해 ?줘)?" + END).matcher(t);
        if (m.find()) return of(Do.NOTE_ADD, m.group(1));
        m = Pattern.compile("^(.+?)(?:\\s*(?:할 ?일|일정|목록)(?:에|로|에다)?)?\\s*(추가|넣어|등록|적어)\\s*(놔|둬)?" + END).matcher(t);
        if (m.find()) { String s = object(cut(m.group(1))); if (!s.isEmpty()) return new Say(Do.TASK_ADD, s, 0, 0, date(m.group(1), today)); }
        m = Pattern.compile("^(.+?)\\s*(다 ?했어|끝냈어|끝났어|완료|완료했어)(요)?" + END).matcher(t);
        if (m.find()) return of(Do.TASK_DONE, object(m.group(1)));
        m = Pattern.compile("^(.+?)\\s*(지워|삭제|빼)" + END).matcher(t);
        if (m.find()) return of(Do.TASK_DEL, object(m.group(1).replaceAll("\\s*할 ?일(에서)?$", "")));
        m = Pattern.compile("(\\d[\\d\\s-]{2,14}\\d)\\s*(번)?\\s*(으로|로|에)?\\s*전화").matcher(t);
        if (m.find()) return of(Do.DIAL, m.group(1).replaceAll("[^0-9]", ""));
        m = Pattern.compile("^(.+?)(?:까지)?\\s*(?:가는 ?길|길 ?찾기|길 ?안내|어떻게 ?가)").matcher(t);
        if (m.find()) return of(Do.MAP, m.group(1));
        m = Pattern.compile("^(.+?)\\s*(검색|찾아)" + END).matcher(t);
        if (m.find()) return of(Do.SEARCH, object(m.group(1)));
        m = Pattern.compile("^(.+?)\\s*(열어|켜|실행|틀어)" + END).matcher(t);
        if (m.find()) return of(Do.OPEN, object(m.group(1)).replaceAll("\\s*(앱|어플)$", ""));
        return of(Do.ASK, raw);
    }

    private static int num(String s) { return s == null ? 0 : Integer.parseInt(s.length() > 5 ? "0" : s); }
    private static LocalDate or(LocalDate a, LocalDate b) { return a == null ? b : a; }

    /** 이름을 부른 뒤의 말. 이름이 없으면 null, 이름만 불렀으면 빈 문자열 */
    static String after(String heard, String name) {
        StringBuilder p = new StringBuilder();
        for (char c : name.replaceAll("\\s", "").toCharArray()) { if (p.length() > 0) p.append("\\s*"); p.append(Pattern.quote(String.valueOf(c))); }
        Matcher m = Pattern.compile(p + "\\s*(아|야|이야)?[\\s,.!?]*").matcher(heard);
        return m.find() ? heard.substring(m.end()).trim() : null;
    }

    static String day(LocalDate d) { return d.getMonthValue() + "월 " + d.getDayOfMonth() + "일 " + DAYS.charAt(d.getDayOfWeek().getValue() - 1) + "요일"; }
}
