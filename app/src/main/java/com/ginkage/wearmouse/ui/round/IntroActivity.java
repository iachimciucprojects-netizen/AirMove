package com.ginkage.wearmouse.ui.round;

import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.BG;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.DIM;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.PURPLE;
import static com.ginkage.wearmouse.ui.round.RoundMouseActivity.PURPLE_LIGHT;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.ginkage.wearmouse.input.SettingsUtil;

/** Short how-to: connecting, clicking, slides. Shown once on first launch and from settings. */
public class IntroActivity extends Activity {

    private static final String[][] PAGES = {
        {"Как подключить",
            "1. Включите Bluetooth на компьютере\n"
                + "2. Значок компьютера сверху → выберите компьютер\n"
                + "3. Водите рукой: курсор движется"},
        {"Клик",
            "Касание мышки: клик\n"
                + "Два касания: двойной клик\n"
                + "Подержать палец: правый клик"},
        {"Слайды",
            "Ладонь вверх и обратно: следующий слайд\n"
                + "Подержать ладонь ~1 с: предыдущий\n"
                + "Колёсико часов: прокрутка"},
    };

    private int page;
    private LinearLayout col;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        int w = getResources().getDisplayMetrics().widthPixels;
        // Keep the page vertically centered so the button stays in the same place.
        col.setMinimumHeight(getResources().getDisplayMetrics().heightPixels);
        col.setPadding(w / 9, w / 12, w / 9, w / 10);
        scroll.addView(col);
        setContentView(scroll);
        render();
    }

    private void render() {
        col.removeAllViews();
        String[] p = PAGES[page];
        col.addView(text(p[0], 16, Color.rgb(237, 233, 254), true));
        TextView body = text(p[1], 12, Color.WHITE, false);
        body.setLineSpacing(dp(1), 1f);
        body.setPadding(0, dp(8), 0, dp(10));
        col.addView(body);

        LinearLayout dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        for (int i = 0; i < PAGES.length; i++) {
            View d = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(i == page ? PURPLE_LIGHT : DIM);
            d.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(7), dp(7));
            lp.leftMargin = dp(4);
            lp.rightMargin = dp(4);
            dots.addView(d, lp);
        }
        col.addView(dots);

        boolean last = page == PAGES.length - 1;
        TextView next = text(last ? "Готово" : "›", last ? 16 : 28, Color.WHITE, true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(30));
        bg.setColor(PURPLE);
        next.setBackground(bg);
        next.setOnClickListener(v -> {
            if (last) {
                new SettingsUtil(this).putInt(SettingsUtil.INTRO_SHOWN, 1);
                finish();
            } else {
                page++;
                render();
                scroll.scrollTo(0, 0);
            }
        });
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(last ? dp(110) : dp(46), dp(46));
        lp.topMargin = dp(8);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(next, lp);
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

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
