package com.ginkage.wearmouse.ui.round;

import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.BG;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.PURPLE_LIGHT;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.SURFACE;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** The recording checklist: pinch test (logs our errors) plus every scenario with its count. */
public class DataCollectActivity extends Activity {

    private LinearLayout col;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        int w = getResources().getDisplayMetrics().widthPixels;
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(w / 10, w / 7, w / 10, w / 4);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.addView(col);
        scroll.setFocusable(true);
        scroll.setFocusableInTouchMode(true);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        scroll.requestFocus();
    }

    private void render() {
        col.removeAllViews();
        TextView t = text("Запись данных", 18, Color.rgb(237, 233, 254), true);
        col.addView(t);
        caption("Наши ошибки");
        row("🧪  Тест щипка", "записей: " + SensorLog.count(this, PinchTestActivity.PREFIX),
                () -> startActivity(new Intent(this, PinchTestActivity.class)));
        caption("Щипки по сигналу");
        for (int i = 0; i < PinchRecordActivity.SCENARIOS.length; i++) {
            PinchRecordActivity.Scenario s = PinchRecordActivity.SCENARIOS[i];
            if (i > 0 && !s.isPinch() && PinchRecordActivity.SCENARIOS[i - 1].isPinch()) {
                caption("Без щипков");
            }
            int n = SensorLog.count(this, s.id);
            final int idx = i;
            row(s.title, n == 0 ? "не записано" : "✓ записей: " + n,
                    () -> startActivity(new Intent(this, PinchRecordActivity.class)
                            .putExtra(PinchRecordActivity.EXTRA_SCENARIO, idx)));
        }
    }

    private void caption(String s) {
        TextView v = text(s, 13, PURPLE_LIGHT, false);
        v.setPadding(0, dp(10), 0, dp(2));
        col.addView(v);
    }

    private void row(String title, String sub, Runnable onClick) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(16), dp(9), dp(14), dp(9));
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(26));
        d.setColor(SURFACE);
        r.setBackground(d);
        TextView a = text(title, 14, Color.WHITE, true);
        a.setGravity(Gravity.START);
        TextView c = text(sub, 12, PURPLE_LIGHT, false);
        c.setGravity(Gravity.START);
        r.addView(a);
        r.addView(c);
        r.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(5);
        col.addView(r, lp);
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
}
