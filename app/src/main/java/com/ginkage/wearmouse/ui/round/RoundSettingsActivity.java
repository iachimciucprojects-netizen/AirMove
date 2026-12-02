package com.ginkage.wearmouse.ui.round;

import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.BG;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.DIM;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.PURPLE;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.PURPLE_LIGHT;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.SURFACE;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.ginkage.wearmouse.input.MouseAction;
import com.ginkage.wearmouse.input.MouseSensorListener.HandMode;
import com.ginkage.wearmouse.input.SettingsUtil;
import com.ginkage.wearmouse.input.SettingsUtil.SettingKey;
import com.ginkage.wearmouse.ui.devices.WelcomeActivity;

/** Settings in pill-shaped rows, with sub-pages for gestures and action choices. */
public class RoundSettingsActivity extends Activity {

    private static final String EXTRA_PAGE = "page";
    private static final String EXTRA_KEY = "key";
    private static final String EXTRA_TITLE = "title";
    private static final int PAGE_MAIN = 0;
    private static final int PAGE_GESTURES = 1;
    private static final int PAGE_CHOOSE = 2;

    private SettingsUtil settings;
    private LinearLayout col;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        settings = new SettingsUtil(this);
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
        int page = getIntent().getIntExtra(EXTRA_PAGE, PAGE_MAIN);
        if (page == PAGE_GESTURES) {
            gestures();
        } else if (page == PAGE_CHOOSE) {
            choose(getIntent().getStringExtra(EXTRA_KEY), getIntent().getStringExtra(EXTRA_TITLE));
        } else {
            main();
        }
    }

    // ---------------- pages ----------------

    private void main() {
        title("Настройки");
        caption("Рука");
        int hand = settings.getMouseHand();
        LinearLayout hands = new LinearLayout(this);
        hands.setGravity(Gravity.CENTER);
        hands.addView(radioChip("Левая", hand != HandMode.RIGHT, () -> setHand(HandMode.LEFT)));
        hands.addView(radioChip("Правая", hand == HandMode.RIGHT, () -> setHand(HandMode.RIGHT)));
        col.addView(hands);

        row("✋  Жесты", null, () -> open(PAGE_GESTURES, null, null));
        toggle("Курсор мыши", SettingKey.CURSOR_ON);
        caption(withDefault("Чувствительность", settings.getInt(SettingsUtil.SENSITIVITY) == 0));
        levelBar(SettingsUtil.SENSITIVITY, -2, 2);
        caption(withDefault("Сглаживание", settings.getInt(SettingsUtil.SMOOTHING) == 0));
        levelBar(SettingsUtil.SMOOTHING, 0, 4);
        toggle("Жесты ладонью", SettingKey.PALM_SLIDES);
        toggle("Щипок (тест)", SettingKey.FLICK_CLICK);
        row("🤏  Запись данных", null,
                () -> startActivity(new Intent(this, DataCollectActivity.class)));
        row("💻  Устройства", null, () -> startActivity(new Intent(this, WelcomeActivity.class)));
        row("▶  Обучение", null, () -> startActivity(new Intent(this, IntroActivity.class)));
        row("✕  Выход", null, this::finishAffinity);
        TextView name = text("Имя часов:\n" + deviceName(), 14, Color.WHITE, false);
        name.setPadding(0, dp(12), 0, 0);
        col.addView(name);
    }

    private static String withDefault(String label, boolean isDefault) {
        return isDefault ? label + "  (обычно)" : label;
    }

    private String deviceName() {
        String n = android.provider.Settings.Global.getString(getContentResolver(),
                android.provider.Settings.Global.DEVICE_NAME);
        if (n == null) {
            n = android.os.Build.MODEL;
        }
        return n;
    }

    private void gestures() {
        title("Жесты");
        caption("Экран часов");
        action("Касание", SettingsUtil.TAP_ACTION);
        action("Двойное касание", SettingsUtil.DOUBLE_TAP_ACTION);
        caption("Удержание мышки: выкл / вкл");
        caption("Ладонь вверх");
        action("Повернуть и вернуть", SettingsUtil.PALM_FLIP_ACTION);
        action("Подержать ~1 с", SettingsUtil.PALM_HOLD_ACTION);
        caption("Щипок пальцев (тест)");
        action("Щипок", SettingsUtil.PINCH_ACTION);
        action("Щипок ладонью вверх", SettingsUtil.PALM_PINCH_ACTION);
    }

    private void choose(String key, String name) {
        title(name);
        int cur = settings.getInt(key);
        for (int a : MouseAction.ALL) {
            row(MouseAction.label(a), a == cur, () -> {
                settings.putInt(key, a);
                finish();
            });
        }
    }

    // ---------------- widgets ----------------

    private void open(int page, String key, String name) {
        startActivity(new Intent(this, RoundSettingsActivity.class)
                .putExtra(EXTRA_PAGE, page).putExtra(EXTRA_KEY, key).putExtra(EXTRA_TITLE, name));
    }

    private void setHand(int hand) {
        settings.putMouseHand(hand);
        render();
    }

    private void title(String t) {
        TextView v = text(t, 20, Color.rgb(237, 233, 254), true);
        v.setPadding(0, 0, 0, dp(6));
        col.addView(v);
    }

    private void caption(String t) {
        TextView v = text(t, 14, PURPLE_LIGHT, false);
        v.setPadding(0, dp(10), 0, dp(4));
        col.addView(v);
    }

    private TextView text(String t, float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        if (bold) {
            v.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return v;
    }

    private GradientDrawable pill(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(30));
        d.setColor(color);
        return d;
    }

    /** A full-width pill row; {@code checked} null = plain, else shows a radio dot. */
    private void row(String label, Boolean checked, Runnable onClick) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(12), dp(14), dp(12));
        r.setBackground(pill(SURFACE));
        TextView t = text(label, 15, Color.WHITE, true);
        t.setGravity(Gravity.START);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (checked != null) {
            r.addView(dot(checked));
        }
        r.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        col.addView(r, lp);
    }

    private View dot(boolean on) {
        View d = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setStroke(dp(2), on ? PURPLE_LIGHT : Color.WHITE);
        g.setColor(on ? PURPLE_LIGHT : Color.TRANSPARENT);
        d.setBackground(g);
        d.setLayoutParams(new LinearLayout.LayoutParams(dp(18), dp(18)));
        return d;
    }

    private View radioChip(String label, boolean on, Runnable onClick) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(8), dp(6), dp(8), dp(6));
        r.addView(dot(on));
        TextView t = text(label, 15, Color.WHITE, false);
        t.setPadding(dp(6), 0, 0, 0);
        r.addView(t);
        r.setOnClickListener(v -> onClick.run());
        return r;
    }

    private void action(String label, String key) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(16), dp(10), dp(14), dp(10));
        r.setBackground(pill(SURFACE));
        TextView t = text(label, 15, Color.WHITE, true);
        t.setGravity(Gravity.START);
        TextView v = text(MouseAction.label(settings.getInt(key)), 13, PURPLE_LIGHT, false);
        v.setGravity(Gravity.START);
        r.addView(t);
        r.addView(v);
        r.setOnClickListener(x -> open(PAGE_CHOOSE, key, label));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        col.addView(r, lp);
    }

    private void toggle(String label, @SettingKey String key) {
        boolean on = settings.getBoolean(key);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(12), dp(14), dp(12));
        r.setBackground(pill(SURFACE));
        TextView t = text(label, 15, Color.WHITE, true);
        t.setGravity(Gravity.START);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        View sw = new View(this);
        GradientDrawable track = pill(on ? PURPLE : DIM);
        sw.setBackground(track);
        r.addView(sw, new LinearLayout.LayoutParams(dp(34), dp(18)));
        r.setOnClickListener(v -> {
            settings.setBoolean(key, !settings.getBoolean(key));
            render();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        col.addView(r, lp);
    }

    /** [−] ■■■□□ [+] — a segmented level from min to max. */
    private void levelBar(String key, int min, int max) {
        int val = Math.max(min, Math.min(max, settings.getInt(key)));
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(6), dp(6), dp(6), dp(6));
        r.setBackground(pill(SURFACE));
        TextView minus = text("−", 22, val > min ? Color.WHITE : DIM, true);
        TextView plus = text("+", 22, val < max ? Color.WHITE : DIM, true);
        LinearLayout segs = new LinearLayout(this);
        segs.setGravity(Gravity.CENTER);
        for (int i = min + 1; i <= max + (min == 0 ? 0 : 1); i++) {
            View seg = new View(this);
            boolean on = min == 0 ? i <= val : i - 1 <= val;
            seg.setBackground(pillRadius(on ? PURPLE_LIGHT : DIM, dp(3)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(6), 1);
            lp.leftMargin = dp(2);
            lp.rightMargin = dp(2);
            segs.addView(seg, lp);
        }
        minus.setOnClickListener(x -> {
            settings.putInt(key, Math.max(min, val - 1));
            render();
        });
        plus.setOnClickListener(x -> {
            settings.putInt(key, Math.min(max, val + 1));
            render();
        });
        r.addView(minus, new LinearLayout.LayoutParams(dp(40), dp(40)));
        r.addView(segs, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(plus, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(4);
        col.addView(r, lp);
    }

    private GradientDrawable pillRadius(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(radius);
        d.setColor(color);
        return d;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
