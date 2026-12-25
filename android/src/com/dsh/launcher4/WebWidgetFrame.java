package com.dsh.launcher4;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.TextView;

public class WebWidgetFrame extends BaseItemFrame {
    private final WebView webView;
    private final PluginInfo plugin;
    private final PluginInfo.WidgetDef widget;
    private final TextView enterBadge;
    private final TextView exitBadge;
    private boolean interactive;
    private boolean editMode;

    public WebWidgetFrame(Context context, WebView webView, PluginInfo plugin,
                          PluginInfo.WidgetDef widget, Config.Item item,
                          DesktopView desktop, FrameHost host) {
        super(context, item, desktop, host);
        this.webView = webView;
        this.plugin = plugin;
        this.widget = widget;
        setContent(webView);
        webView.setLongClickable(true);
        webView.setOnTouchListener((v, event) ->
                editMode || !interactive || event.getActionMasked() == MotionEvent.ACTION_CANCEL);

        enterBadge = makeBadge("点击进入交互");
        enterBadge.setOnClickListener(v -> setInteractive(true));
        exitBadge = makeBadge("退出交互");
        exitBadge.setOnClickListener(v -> setInteractive(false));

        FrameLayoutParams enterLp = badgeParams();
        addView(enterBadge, 1, enterLp);
        FrameLayoutParams exitLp = badgeParams();
        addView(exitBadge, 2, exitLp);

        setEditMode(desktop != null && desktop.isEditMode());
        updateInteractionUi();
    }

    private static class FrameLayoutParams extends android.widget.FrameLayout.LayoutParams {
        FrameLayoutParams(int width, int height, int gravity) {
            super(width, height, gravity);
        }
    }

    private FrameLayoutParams badgeParams() {
        FrameLayoutParams lp = new FrameLayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        lp.topMargin = Ui.dp(getContext(), 6);
        lp.rightMargin = Ui.dp(getContext(), 6);
        return lp;
    }

    private TextView makeBadge(String text) {
        TextView tv = new TextView(getContext());
        tv.setText(text);
        tv.setTextSize(10);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(Ui.dp(getContext(), 8), Ui.dp(getContext(), 4),
                Ui.dp(getContext(), 8), Ui.dp(getContext(), 4));
        tv.setBackground(Ui.shape(0xCC000000, Ui.dp(getContext(), 999)));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setElevation(Ui.dp(getContext(), 6));
        return tv;
    }

    private void updateInteractionUi() {
        enterBadge.setVisibility(editMode || interactive ? View.GONE : View.VISIBLE);
        exitBadge.setVisibility(editMode || !interactive ? View.GONE : View.VISIBLE);
    }

    public void setInteractive(boolean value) {
        if (editMode && value) return;
        interactive = value;
        updateInteractionUi();
        if (interactive) {
            webView.requestFocus();
        }
    }

    @Override
    protected boolean allowLongPressDrag() {
        return !interactive;
    }

    public boolean isInteractive() {
        return interactive;
    }

    @Override
    public void setEditMode(boolean editMode) {
        this.editMode = editMode;
        super.setEditMode(editMode);
        if (editMode) interactive = false;
        updateInteractionUi();
    }

    public WebView getWebView() {
        return webView;
    }

    public PluginInfo getPlugin() {
        return plugin;
    }

    public PluginInfo.WidgetDef getWidget() {
        return widget;
    }
}
