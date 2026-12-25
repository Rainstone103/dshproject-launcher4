package com.dsh.launcher4;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public abstract class BaseActivity extends Activity {
    protected Config config;
    protected Ui.Palette palette;
    protected Typeface typeface;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        config = Config.load(this);
        palette = isSettingsUi() ? Ui.settingsPalette(this, config) : Ui.palette(this, config);
        typeface = Ui.typeface(this, config);
        Ui.edgeToEdge(this);
    }

    protected boolean isSettingsUi() {
        return true;
    }

    protected void reloadTheme() {
        config = Config.load(this);
        palette = isSettingsUi() ? Ui.settingsPalette(this, config) : Ui.palette(this, config);
        typeface = Ui.typeface(this, config);
        getWindow().getDecorView().setBackgroundColor(palette.bg);
        Ui.setBarIcons(getWindow(), !palette.dark);
    }

    /** Optional max-width content wrapper used by settings-like screens. */
    protected View contentRoot(int background, boolean includeIme) {
        View root = getLayoutInflater().inflate(android.R.layout.simple_list_item_1, null);
        return root;
    }

    protected LinearLayout vertical(int background) {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        if (background != 0) ll.setBackgroundColor(background);
        return ll;
    }

    protected LinearLayout horizontal(int background) {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.HORIZONTAL);
        ll.setGravity(Gravity.CENTER_VERTICAL);
        if (background != 0) ll.setBackgroundColor(background);
        return ll;
    }

    protected View spacer(int heightPx) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, heightPx));
        return v;
    }

    protected TextView text(String value, float sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setTypeface(typeface);
        tv.setLineSpacing(0f, 1.15f);
        return tv;
    }


    protected LinearLayout card() {
        LinearLayout card = vertical(0);
        card.setBackground(Ui.shape(palette.surface, Ui.dp(this, 22)));
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 10);
        card.setLayoutParams(lp);
        return card;
    }

    protected LinearLayout settingRow(String title, String subtitle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(title, 15, palette.onSurface);
        texts.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = text(subtitle, 12, palette.onSurfaceVariant);
            s.setPadding(0, Ui.dp(this, 2), 0, 0);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    protected TextView sectionLabel(String value) {
        TextView tv = text(value, 13, palette.primary);
        tv.setTypeface(typeface, Typeface.BOLD);
        tv.setPadding(Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 6));
        return tv;
    }

    protected TextView button(String value, boolean filled, int paddingH, int paddingV) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextSize(14);
        tv.setGravity(Gravity.CENTER);
        tv.setTypeface(typeface, Typeface.BOLD);
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setPadding(Ui.dp(this, paddingH), Ui.dp(this, paddingV),
                Ui.dp(this, paddingH), Ui.dp(this, paddingV));
        if (filled) {
            tv.setTextColor(palette.onPrimary);
            tv.setBackground(Ui.clickable(this, palette.primary, Ui.dp(this, 999), 0x33FFFFFF));
        } else {
            tv.setTextColor(palette.onSurface);
            tv.setBackground(Ui.clickable(this, palette.surfaceVariant, Ui.dp(this, 999), 0x33FFFFFF));
        }
        return tv;
    }

    protected ImageView iconButton(int drawableRes, int tint, String contentDescription) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(drawableRes);
        iv.setColorFilter(tint);
        iv.setContentDescription(contentDescription);
        iv.setClickable(true);
        iv.setFocusable(true);
        iv.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        iv.setBackground(Ui.clickableTransparent(this, Ui.dp(this, 999), 0x33FFFFFF));
        return iv;
    }

    protected LinearLayout toolbar(String title, boolean showBack) {
        LinearLayout row = horizontal(0);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        if (showBack) {
            ImageView back = iconButton(R.drawable.ic_back, palette.onSurface, "返回");
            back.setOnClickListener(v -> finish());
            row.addView(back);
        }
        TextView tv = text(title, 22, palette.onSurface);
        tv.setTypeface(typeface, Typeface.BOLD);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(this, 4);
        row.addView(tv, lp);
        return row;
    }

    /** A scroll container whose content is capped in width on tablets. */
    protected android.widget.ScrollView scrollWithMaxWidth(LinearLayout content, int maxDp) {
        return scrollWithMaxWidth(content, maxDp, false);
    }

    protected android.widget.ScrollView scrollWithMaxWidth(LinearLayout content, int maxDp, boolean includeIme) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(palette.bg);
        android.widget.FrameLayout outer = new android.widget.FrameLayout(this);
        outer.setBackgroundColor(palette.bg);
        int maxPx = Ui.dp(this, maxDp);
        content.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        outer.addView(content);
        outer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets insets) {
                int l;
                int t;
                int r;
                int b;
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets bars = insets.getInsets(
                            android.view.WindowInsets.Type.systemBars()
                                    | android.view.WindowInsets.Type.displayCutout());
                    l = bars.left; t = bars.top; r = bars.right; b = bars.bottom;
                    if (includeIme) {
                        android.graphics.Insets ime = insets.getInsets(android.view.WindowInsets.Type.ime());
                        if (ime.bottom > b) b = ime.bottom;
                    }
                } else {
                    l = insets.getSystemWindowInsetLeft();
                    t = insets.getSystemWindowInsetTop();
                    r = insets.getSystemWindowInsetRight();
                    b = insets.getSystemWindowInsetBottom();
                }
                int width = v.getWidth();
                int extra = width > maxPx ? (width - maxPx) / 2 : 0;
                int roundPad = Device.roundPaddingPx(BaseActivity.this);
                content.setPadding(extra + Ui.dp(BaseActivity.this, 14) + roundPad, roundPad,
                        extra + Ui.dp(BaseActivity.this, 14) + roundPad, roundPad);
                v.setPadding(0, t, 0, b);
                return insets;
            }
        });
        scroll.addView(outer);
        return scroll;
    }
}
