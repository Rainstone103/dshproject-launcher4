package com.dsh.launcher4;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class AppIconView extends LinearLayout implements CellIconView {
    public AppInfo app;
    private final Config config;
    private final boolean onHome;
    private final FrameLayout iconWrap;
    private final ImageView iconView;
    private final TextView cloneBadge;
    private final TextView labelView;
    private int iconSize;
    private boolean deferIconLoad;

    public AppIconView(Context context, AppInfo app, Config config, boolean onHome, Ui.Palette palette) {
        super(context);
        this.app = app;
        this.config = config;
        this.onHome = onHome;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setClipChildren(false);
        setClipToPadding(false);
        setClickable(false);
        setFocusable(false);

        int initial = Ui.dp(context, 56);
        iconWrap = new FrameLayout(context);
        iconWrap.setClipChildren(false);
        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        iconWrap.addView(iconView, new FrameLayout.LayoutParams(initial, initial));
        cloneBadge = new TextView(context);
        cloneBadge.setText("分");
        cloneBadge.setTextSize(9);
        cloneBadge.setTextColor(0xFFFFFFFF);
        cloneBadge.setTypeface(Typeface.DEFAULT_BOLD);
        cloneBadge.setGravity(Gravity.CENTER);
        cloneBadge.setIncludeFontPadding(false);
        cloneBadge.setPadding(Ui.dp(context, 4), 0, Ui.dp(context, 4), 0);
        cloneBadge.setBackground(Ui.shape(0xE6000000, Ui.dp(context, 999)));
        cloneBadge.setElevation(Ui.dp(context, 4));
        cloneBadge.setClickable(false);
        cloneBadge.setFocusable(false);
        cloneBadge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        blp.rightMargin = Ui.dp(context, 2);
        blp.bottomMargin = Ui.dp(context, 2);
        iconWrap.addView(cloneBadge, blp);
        addView(iconWrap, new LinearLayout.LayoutParams(initial, initial));

        labelView = new TextView(context);
        labelView.setText(app.label);
        labelView.setGravity(Gravity.CENTER_HORIZONTAL);
        labelView.setSingleLine(true);
        labelView.setEllipsize(TextUtils.TruncateAt.END);
        labelView.setIncludeFontPadding(false);
        labelView.setMaxLines(1);
        float sp = Device.labelSizeSp(context) + (onHome ? 1 : 0);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (onHome) {
            labelView.setTextColor(0xFFFFFFFF);
            labelView.setShadowLayer(Ui.dp(context, 2), 0, Ui.dp(context, 1), 0xB0000000);
        } else {
            labelView.setTextColor(palette.onSurface);
        }
        labelView.setTypeface(Ui.typeface(context, config));
        addView(labelView, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        setContentDescription(app.label);
        updateCloneBadge();
        applyIconSize(initial, false);
        if (onHome) {
            // Small press bounce used by home/dock icons. Drawer/folder GridView
            // items are not clickable views, so they are affected only when
            // the launcher explicitly makes them clickable.
            StateListAnimator sla = new StateListAnimator();
            ObjectAnimator downX = ObjectAnimator.ofFloat(this, View.SCALE_X, 0.93f);
            ObjectAnimator downY = ObjectAnimator.ofFloat(this, View.SCALE_Y, 0.93f);
            AnimatorSet down = new AnimatorSet();
            down.playTogether(downX, downY);
            down.setDuration(80);
            ObjectAnimator upX = ObjectAnimator.ofFloat(this, View.SCALE_X, 1f);
            ObjectAnimator upY = ObjectAnimator.ofFloat(this, View.SCALE_Y, 1f);
            AnimatorSet up = new AnimatorSet();
            up.playTogether(upX, upY);
            up.setDuration(150);
            up.setInterpolator(new DecelerateInterpolator());
            sla.addState(new int[]{android.R.attr.state_pressed}, down);
            sla.addState(new int[]{}, up);
            setStateListAnimator(sla);
        }
    }

    private void updateCloneBadge() {
        cloneBadge.setVisibility(app != null && app.userId != 0 ? VISIBLE : GONE);
    }

    /** Reuses the view/widgets while recycling the drawer/folder GridView. */
    public void bind(AppInfo app) {
        if (app == null) return;
        this.app = app;
        labelView.setText(app.label);
        setContentDescription(app.label);
        updateCloneBadge();
    }

    public void setIconSize(int sizePx) {
        if (sizePx <= 0) return;
        applyIconSize(sizePx, !deferIconLoad || isShown());
    }

    /** Off-page home icons keep their layout size but load their bitmap on demand. */
    public void setDeferIconLoad(boolean defer) {
        deferIconLoad = defer;
        if (!defer && iconSize > 0 && isShown()) loadIconNow();
    }

    private void applyIconSize(int sizePx, boolean load) {
        iconSize = sizePx;
        LinearLayout.LayoutParams wlp = (LinearLayout.LayoutParams) iconWrap.getLayoutParams();
        if (wlp == null) wlp = new LinearLayout.LayoutParams(sizePx, sizePx);
        wlp.width = sizePx;
        wlp.height = sizePx;
        iconWrap.setLayoutParams(wlp);
        FrameLayout.LayoutParams ilp = (FrameLayout.LayoutParams) iconView.getLayoutParams();
        if (ilp == null) ilp = new FrameLayout.LayoutParams(sizePx, sizePx);
        ilp.width = sizePx;
        ilp.height = sizePx;
        iconView.setLayoutParams(ilp);
        if (load) loadIconNow();
    }

    private void loadIconNow() {
        if (iconSize <= 0) return;
        android.graphics.Bitmap bmp = IconLoader.getAppIcon(getContext(), app, iconSize, config);
        if (bmp != null) iconView.setImageBitmap(bmp);
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (changedView == this && visibility == VISIBLE && deferIconLoad) {
            loadIconNow();
        }
    }

    public int getIconSize() {
        return iconSize;
    }

    public void setLabelTextSize(float sp) {
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    }

    public void setLabelWidth(int px) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) labelView.getLayoutParams();
        if (lp == null) return;
        lp.width = px;
        labelView.setLayoutParams(lp);
    }

    public TextView getLabelView() {
        return labelView;
    }

    public void setLabelColor(int color) {
        labelView.setTextColor(color);
    }

    public void setLabelShadow(boolean enabled, float radiusPx, float dyPx, int color) {
        if (enabled) labelView.setShadowLayer(radiusPx, 0, dyPx, color);
        else labelView.setShadowLayer(0, 0, 0, 0);
    }

    public void setLabelTypeface(Typeface tf) {
        labelView.setTypeface(tf);
    }

    public boolean isOnHome() {
        return onHome;
    }
}
