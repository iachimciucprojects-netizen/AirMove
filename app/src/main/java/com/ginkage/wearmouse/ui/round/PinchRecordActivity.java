package com.ginkage.wearmouse.ui.round;

import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.BG;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.PURPLE;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.PURPLE_LIGHT;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Records one scenario from {@link #SCENARIOS}: either guided pinches (the watch buzzes, the wearer
 * pinches) or free movement without pinches. Saved to files/&lt;scenario id&gt;_N.csv via
 * {@link SensorLog}; each buzz is a CUE marker.
 */
public class PinchRecordActivity extends Activity {

    static final String EXTRA_SCENARIO = "scenario";

    /** A recording task in the list. */
    static final class Scenario {
        final String id;
        final String title;
        final String hint;
        /** Number of cues; 0 means free movement for {@link #seconds}. */
        final int cues;
        /** Pinches per cue (2 = double pinch). */
        final int perCue;
        final long gapMs;
        final int seconds;

        Scenario(String id, String title, String hint, int cues, int perCue, long gapMs,
                int seconds) {
            this.id = id;
            this.title = title;
            this.hint = hint;
            this.cues = cues;
            this.perCue = perCue;
            this.gapMs = gapMs;
            this.seconds = seconds;
        }

        boolean isPinch() {
            return cues > 0;
        }
    }

    static final Scenario[] SCENARIOS = {
        new Scenario("pinch_table", "Щипки: локоть на столе",
                "Рука как с мышкой, локоть на столе", 25, 1, 2500, 0),
        new Scenario("pinch_air", "Щипки: рука в воздухе",
                "Рука вытянута, как указка", 25, 1, 2500, 0),
        new Scenario("pinch_stand", "Щипки: стоя",
                "Стоя, рука свободно", 25, 1, 2500, 0),
        new Scenario("pinch_slow", "Медленные щипки",
                "Плавно, до чёткого касания", 20, 1, 3000, 0),
        new Scenario("pinch_fast", "Быстрые щипки",
                "Коротко и легко", 20, 1, 2000, 0),
        new Scenario("pinch_move", "Щипки в движении",
                "Водите рукой и щипайте на ходу", 25, 1, 2500, 0),
        new Scenario("pinch_double", "Двойной щипок",
                "Два щипка подряд", 15, 2, 3000, 0),
        new Scenario("none_point", "Без щипков: курсор",
                "Водите рукой, как мышкой", 0, 0, 0, 45),
        new Scenario("none_type", "Без щипков: клавиатура",
                "Печатайте на клавиатуре", 0, 0, 0, 45),
        new Scenario("none_talk", "Без щипков: жесты",
                "Разговаривайте руками", 0, 0, 0, 45),
        new Scenario("none_daily", "Без щипков: быт",
                "Возьмите чашку, почешитесь, поправьте волосы", 0, 0, 0, 45),
        new Scenario("none_walk", "Без щипков: ходьба",
                "Походите по комнате", 0, 0, 0, 45),
        new Scenario("none_fingers", "Без щипков: пальцы",
                "Шевелите пальцами, сжимайте кулак, не касаясь большим", 0, 0, 0, 45),
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SensorLog log;
    private Scenario sc;
    private TextView big;
    private TextView small;
    private int cue;
    private boolean done;
    private Vibrator vibrator;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        sc = SCENARIOS[getIntent().getIntExtra(EXTRA_SCENARIO, 0)];
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setBackgroundColor(BG);
        int pad = getResources().getDisplayMetrics().widthPixels / 8;
        col.setPadding(pad, pad, pad, pad);
        big = new TextView(this);
        big.setTextSize(26);
        big.setTextColor(Color.WHITE);
        big.setGravity(Gravity.CENTER);
        small = new TextView(this);
        small.setTextSize(14);
        small.setTextColor(PURPLE_LIGHT);
        small.setGravity(Gravity.CENTER);
        col.addView(big);
        col.addView(small);
        setContentView(col);

        vibrator = getSystemService(Vibrator.class);
        log = new SensorLog(this);
        if (!log.start(this, sc.id)) {
            big.setText("Ошибка записи");
            return;
        }
        big.setText("Приготовьтесь");
        small.setText(sc.title + "\n" + sc.hint
                + (sc.isPinch() ? "\nПо вибрации: щипок" : "\nНе касайтесь пальцами"));
        handler.postDelayed(sc.isPinch() ? this::nextCue : this::startFree, 4000);
    }

    private void nextCue() {
        if (cue >= sc.cues) {
            finishRecording();
            return;
        }
        cue++;
        log.mark("CUE", cue);
        big.setText(sc.perCue == 2 ? "Двойной" : "Щипок");
        big.setTextColor(PURPLE);
        small.setText(cue + " из " + sc.cues);
        vibrator.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
        handler.postDelayed(() -> big.setTextColor(Color.WHITE), 600);
        handler.postDelayed(this::nextCue, sc.gapMs);
    }

    private void startFree() {
        log.mark("FREE", sc.seconds);
        big.setText("Без щипков");
        vibrator.vibrate(VibrationEffect.createWaveform(new long[] {0, 80, 120, 80}, -1));
        tick(sc.seconds);
    }

    private void tick(int left) {
        if (left <= 0) {
            finishRecording();
            return;
        }
        small.setText(sc.hint + "\n" + left + " с");
        handler.postDelayed(() -> tick(left - 1), 1000);
    }

    private void finishRecording() {
        log.mark("END", 0);
        log.stop();
        done = true;
        big.setText("Готово");
        big.setTextColor(Color.WHITE);
        small.setText("Запись сохранена");
        vibrator.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE));
        handler.postDelayed(this::finish, 1500);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (log != null && !done) {
            log.discard(); // left early: don't keep a half recording
        }
        super.onDestroy();
    }
}
