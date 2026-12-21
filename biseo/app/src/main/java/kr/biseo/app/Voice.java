package kr.biseo.app;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.ArrayList;
import java.util.Locale;

/** 듣기와 말하기. 메인 스레드에서만 쓴다. */
final class Voice implements RecognitionListener {
    interface Ear { void partial(String t); void heard(String t); void nothing(int error); void loud(float db); }
    private final Context c; private final Ear ear; private final Handler h = new Handler(Looper.getMainLooper());
    private final TextToSpeech tts; private SpeechRecognizer sr; private boolean known, ready, closed; private Runnable wait, done;

    Voice(Context c, Ear ear) {
        this.c = c; this.ear = ear;
        tts = new TextToSpeech(c.getApplicationContext(), st -> h.post(() -> init(st == TextToSpeech.SUCCESS)));
        h.postDelayed(() -> init(false), 3000);
    }

    private void init(boolean ok) {
        if (closed || known && !ok) return;
        known = true;
        ready = ok && tts.setLanguage(Locale.KOREAN) >= TextToSpeech.LANG_AVAILABLE;
        if (ready) tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { end(); }
            @Override public void onError(String id) { end(); }
        });
        Runnable r = wait; wait = null;
        if (r != null) r.run();
    }

    static boolean can(Context c) { return SpeechRecognizer.isRecognitionAvailable(c); }

    void listen() {
        if (closed) return;
        wait = done = null;
        if (ready) tts.stop();
        stopListening();
        sr = SpeechRecognizer.createSpeechRecognizer(c);
        sr.setRecognitionListener(this);
        sr.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR").putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3).putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, c.getPackageName()));
    }

    void stopListening() { if (sr != null) { sr.destroy(); sr = null; } }

    /** 다 읽으면 then을 한 번 부른다. 읽을 수 없으면 잠시 보여 준 뒤에 부른다. */
    void say(String text, Runnable then) {
        stopListening();
        if (known) speak(text, then); else wait = () -> speak(text, then);
    }

    private void speak(String text, Runnable then) {
        if (closed) return;
        done = then;
        if (!ready || tts.speak(text.replace("\n", ". ").replace("..", "."), TextToSpeech.QUEUE_FLUSH, null, "b" + System.nanoTime()) != TextToSpeech.SUCCESS) h.postDelayed(this::end, 1800);
    }

    private void end() { h.post(() -> { Runnable r = done; done = null; if (r != null && !closed) r.run(); }); }

    void close() { closed = true; h.removeCallbacksAndMessages(null); stopListening(); tts.stop(); tts.shutdown(); }

    private static String first(Bundle b) {
        ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return l == null || l.isEmpty() ? "" : l.get(0).trim();
    }
    @Override public void onResults(Bundle b) { String t = first(b); if (t.isEmpty()) ear.nothing(SpeechRecognizer.ERROR_NO_MATCH); else ear.heard(t); }
    @Override public void onPartialResults(Bundle b) { String t = first(b); if (!t.isEmpty()) ear.partial(t); }
    @Override public void onError(int e) { ear.nothing(e); }
    @Override public void onRmsChanged(float db) { ear.loud(db); }
    @Override public void onReadyForSpeech(Bundle b) { }
    @Override public void onBeginningOfSpeech() { }
    @Override public void onBufferReceived(byte[] b) { }
    @Override public void onEndOfSpeech() { }
    @Override public void onEvent(int t, Bundle b) { }
}
