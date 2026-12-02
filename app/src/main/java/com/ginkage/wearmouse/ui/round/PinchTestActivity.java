package com.ginkage.wearmouse.ui.round;

import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.BG;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.DIM;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.PURPLE;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.PURPLE_LIGHT;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.SURFACE;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.ginkage.wearmouse.input.FlickClickDetector;

/**
 * Pinch test that logs our mistakes. The current detector runs; on each detection the watch buzzes
 * and asks "was it a pinch?" (✓ / ✗). If the wearer pinched and nothing happened, they tap
 * "Пропуск". Everything is recorded with the raw sensors (DETECT, OK, FALSE, MISS markers) so the
 * errors can be used for training.
 */
public class PinchTestActivity extends Activity {

    static final String PREFIX = "pinchtest";
    private static final long ASK_MS = 3000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SensorLog log;
    private FlickClickDetector detector;
    private Vibrator vibrator;
    private TextView status;
    private TextView counts;
    private LinearLayout ask;
    private int detected;
    private int ok;
    private int falses;
    private int missed;
    private boolean asking;

    private final Runnable askTimeout = () -> showAsk(false);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        vibrator = getSystemService(Vibrator.class);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setBackgroundColor(BG);
        int w = getResources().getDisplayMetrics().widthPixels;
        col.setPadding(w / 9, w / 12, w / 9, w / 12);

        status = text("Щипайте как обычно", 15, Color.WHITE, true);
        col.addView(status);
        counts = text("", 12, PURPLE_LIGHT, false);
        counts.setPadding(0, dp(4), 0, dp(8));
        col.addView(counts);

        ask = new LinearLayout(this);
        ask.setGravity(Gravity.CENTER);
        ask.addView(button("✓ Да", PURPLE, v -> answer(true)), btnLp(dp(70)));
        ask.addView(button("✗ Нет", SURFACE, v -> answer(false)), btnLp(dp(70)));
        ask.setVisibility(View.INVISIBLE);
        col.addView(ask);

        TextView miss = button("Пропуск", SURFACE, v -> onMiss());
        LinearLayout.LayoutParams lp = btnLp(dp(150));
        lp.topMargin = dp(8);
        col.addView(miss, lp);
        TextView end = button("Завершить", DIM, v -> finish());
        LinearLayout.LayoutParams lp2 = btnLp(dp(120));
        lp2.topMargin = dp(6);
        col.addView(end, lp2);
        setContentView(col);

        log = new SensorLog(this);
        if (!log.start(this, PREFIX)) {
            status.setText("Ошибка записи");
            return;
        }
        detector = new FlickClickDetector(this, start -> handler.post(this::onDetect));
        detector.start();
        updateCounts();
    }

    private void onDetect() {
        if (asking) {
            return; // still waiting for an answer to the previous one
        }
        detected++;
        log.mark("DETECT", detected);
        vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE));
        status.setText("Это был щипок?");
        showAsk(true);
    }

    private void showAsk(boolean show) {
        asking = show;
        ask.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
        handler.removeCallbacks(askTimeout);
        if (show) {
            handler.postDelayed(askTimeout, ASK_MS);
        } else {
            status.setText("Щипайте как обычно");
        }
    }

    private void answer(boolean wasPinch) {
        if (wasPinch) {
            ok++;
            log.mark("OK", detected);
        } else {
            falses++;
            log.mark("FALSE", detected);
        }
        showAsk(false);
        updateCounts();
    }

    private void onMiss() {
        missed++;
        log.mark("MISS", missed);
        vibrator.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE));
        updateCounts();
    }

    private void updateCounts() {
        counts.setText("Верно " + ok + " · Ложно " + falses + " · Пропуск " + missed);
    }

    private LinearLayout.LayoutParams btnLp(int width) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, dp(44));
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        return lp;
    }

    private TextView button(String label, int color, View.OnClickListener l) {
        TextView v = text(label, 14, Color.WHITE, true);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(22));
        d.setColor(color);
        v.setBackground(d);
        v.setOnClickListener(l);
        return v;
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        if (bold) {
            v.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return v;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (detector != null) {
            detector.stop();
        }
        if (log != null) {
            log.mark("END", 0);
            log.stop();
        }
        super.onDestroy();
    }
}
