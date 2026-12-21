package kr.biseo.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;

/** 볼펜으로 그린 고리. 듣기, 생각, 말하기에 따라 움직임이 달라진다. */
final class CoreView extends View {
    static final int LISTEN = 0, THINK = 1, SPEAK = 2, IDLE = 3;
    private static final float[] AMP = {.13f, .24f, .17f, .1f}, SPEED = {.8f, 1.7f, 1f, .25f};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path path = new Path();
    private int mode = LISTEN; private float amp = .1f, jit, loud; private double t; private long last;
    CoreView(Context c) { super(c); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); }
    void mode(int m) { mode = m; invalidate(); }
    void loud(float db) { loud = Math.max(0, Math.min(1, (db + 2) / 12)); }

    @Override protected void onDraw(Canvas g) {
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(.1f, (now - last) / 1000f); last = now;
        float j = mode == LISTEN ? .03f + loud * .12f : mode == SPEAK ? .06f : 0;
        amp += (AMP[mode] - amp) * Math.min(1, dt * 5); jit += (j - jit) * Math.min(1, dt * 9); t += dt * SPEED[mode];
        float w = Math.min(getWidth(), getHeight()), cx = getWidth() / 2f, cy = getHeight() / 2f, r = w * .36f;
        for (int n = 0; n < 3; n++) {
            path.rewind();
            double o = n * 2.1;
            for (int i = 0; i <= 420; i++) {
                double q = i / 420.0 * Math.PI * 6, x = r * (.8 + amp * Math.sin(q * 5 / 3 + t * 2 + o) + amp * .6 * Math.sin(q * 7 / 3 - t * 1.3 + o) + jit * Math.sin(q * 9 + t * 14 + o)), an = q + t * (n % 2 == 1 ? -.4 : .5) + o;
                float px = cx + (float) (x * Math.cos(an)), py = cy + (float) (x * Math.sin(an));
                if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
            }
            p.setColor(n == 0 ? 0xFFFFFFFF : n == 1 ? 0xFFA9BCFF : mode == LISTEN ? 0xFFFF8A80 : 0x80FFFFFF);
            p.setStrokeWidth(w * (n == 0 ? .008f : .005f)); g.drawPath(path, p);
        }
        if (isShown()) postInvalidateDelayed(24);
    }
}
