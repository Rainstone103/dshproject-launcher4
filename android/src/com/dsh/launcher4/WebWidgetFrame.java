package com.dsh.launcher4;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

public class WebWidgetFrame extends BaseItemFrame {
    private static final long INITIAL_LOAD_DELAY_MS = 120L;
    private static final long OFF_PAGE_DELAY_MS = 250L;
    private final PluginInfo plugin;
    private final PluginInfo.WidgetDef widget;
    private final Config config;
    private final Activity activity;
    private final TextView enterBadge;
    private final TextView exitBadge;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView webView;
    private boolean interactive;
    private boolean editMode;
    private boolean suspended;
    private boolean initialized;
    private Runnable suspendTask;
    private Runnable loadTask;
    private float tapDownX;
    private float tapDownY;

    public WebWidgetFrame(Context context, WebView webView, PluginInfo plugin,
                          PluginInfo.WidgetDef widget, Config config, Config.Item item,
                          DesktopView desktop, FrameHost host) {
        super(context, item, desktop, host);
        this.webView = webView;
        this.plugin = plugin;
        this.widget = widget;
        this.config = config;
        this.activity = context instanceof Activity ? (Activity) context : null;
        if (webView != null) {
            bindWebView(webView);
            setContent(webView);
            suspended = false;
        } else {
            suspended = true;
            setContent(makePlaceholder(null));
        }

        enterBadge = makeBadge("点击进入交互");
        enterBadge.setOnClickListener(v -> setInteractive(true));
        exitBadge = makeBadge("退出交互");
        exitBadge.setOnClickListener(v -> setInteractive(false));

        FrameLayoutParams enterLp = badgeParams();
        addView(enterBadge, 1, enterLp);
        FrameLayoutParams exitLp = badgeParams();
        addView(exitBadge, 2, exitLp);

        initialized = true;
        setEditMode(desktop != null && desktop.isEditMode());
        updateInteractionUi();
        if (webView == null && config != null && config.webWidgetUnload) {
            scheduleLoad();
        }
    }

    private void bindWebView(WebView web) {
        web.setLongClickable(true);
        final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        web.setOnTouchListener((v, event) -> {
            if (editMode) return true;
            if (interactive) {
                return event.getActionMasked() == MotionEvent.ACTION_CANCEL;
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    tapDownX = event.getRawX();
                    tapDownY = event.getRawY();
                    return true;
                case MotionEvent.ACTION_UP: {
                    float dx = event.getRawX() - tapDownX;
                    float dy = event.getRawY() - tapDownY;
                    if (dx * dx + dy * dy <= slop * slop) openPluginApp();
                    return true;
                }
                case MotionEvent.ACTION_CANCEL:
                    return true;
                default:
                    return true;
            }
        });
    }

    /** Non-interactive click behaves like a normal widget: open the owning plugin app. */
    private void openPluginApp() {
        if (activity == null || plugin == null) return;
        try {
            Intent intent = new Intent(activity, PluginPanelActivity.class);
            intent.putExtra(PluginPanelActivity.EXTRA_PLUGIN_ID, plugin.id);
            if (!plugin.panel && widget != null) {
                intent.putExtra(PluginPanelActivity.EXTRA_ENTRY, widget.entry);
                intent.putExtra(PluginPanelActivity.EXTRA_TITLE, widget.name);
            }
            activity.startActivity(intent);
        } catch (Throwable e) {
            AppUtil.toast(activity, "无法打开该小组件应用");
        }
    }

    private void scheduleLoad() {
        if (loadTask != null) handler.removeCallbacks(loadTask);
        loadTask = () -> {
            loadTask = null;
            if (!initialized || webView != null || !isShown()) return;
            ensureWebView();
        };
        handler.postDelayed(loadTask, INITIAL_LOAD_DELAY_MS);
    }

    private void scheduleSuspend() {
        if (config == null || !config.webWidgetUnload || webView == null) return;
        if (suspendTask != null) handler.removeCallbacks(suspendTask);
        suspendTask = () -> {
            suspendTask = null;
            if (webView != null && getVisibility() != VISIBLE) suspendForMemory();
        };
        handler.postDelayed(suspendTask, OFF_PAGE_DELAY_MS);
    }

    private void cancelSuspend() {
        if (suspendTask != null) handler.removeCallbacks(suspendTask);
        suspendTask = null;
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (!initialized || changedView != this || config == null || !config.webWidgetUnload) return;
        if (visibility == VISIBLE) {
            cancelSuspend();
            if (webView == null) scheduleLoad();
            else {
                try {
                    webView.onResume();
                    webView.resumeTimers();
                } catch (Throwable ignored) {}
            }
        } else if (visibility == GONE && webView != null) {
            try {
                webView.onPause();
                webView.pauseTimers();
            } catch (Throwable ignored) {}
            scheduleSuspend();
        }
    }

    /** Destroys the WebView and keeps a snapshot (or a text card) as placeholder. */
    public void suspendForMemory() {
        if (!initialized || webView == null) return;
        cancelSuspend();
        Bitmap shot = captureSnapshot();
        WebView old = webView;
        webView = null;
        suspended = true;
        interactive = false;
        replaceContent(makePlaceholder(shot));
        updateInteractionUi();
        try {
            old.stopLoading();
            old.loadUrl("about:blank");
            old.onPause();
            old.destroy();
        } catch (Throwable ignored) {}
    }

    /** Rebuilds the WebView after returning to the page / home. */
    public void ensureWebView() {
        if (webView != null || !initialized) return;
        if (activity == null || plugin == null || widget == null) return;
        try {
            File entry = plugin.widgetEntryFile(widget);
            if (entry == null) return;
            WebView web = WebHostView.create(activity, plugin, entry, true, null);
            webView = web;
            suspended = false;
            bindWebView(web);
            replaceContent(web);
            interactive = false;
            updateInteractionUi();
            try {
                web.onResume();
                web.resumeTimers();
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {
            webView = null;
            suspended = true;
        }
    }

    private Bitmap captureSnapshot() {
        try {
            WebView web = webView;
            if (web == null || web.getWidth() <= 0 || web.getHeight() <= 0) return null;
            Bitmap bmp = Bitmap.createBitmap(web.getWidth(), web.getHeight(),
                    Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            web.draw(canvas);
            return bmp;
        } catch (Throwable e) {
            return null;
        }
    }

    private View makePlaceholder(Bitmap screenshot) {
        if (screenshot != null) {
            ImageView image = new ImageView(getContext());
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImageBitmap(screenshot);
            image.setClickable(true);
            image.setOnClickListener(v -> ensureWebView());
            image.setContentDescription("网页小组件已休眠，点击恢复");
            return image;
        }
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(Ui.dp(getContext(), 10), Ui.dp(getContext(), 8),
                Ui.dp(getContext(), 10), Ui.dp(getContext(), 8));
        box.setBackground(Ui.shape(0x66101014, Ui.dp(getContext(), 16)));
        box.setClickable(true);
        box.setOnClickListener(v -> ensureWebView());
        TextView title = new TextView(getContext());
        title.setText("网页小组件已休眠");
        title.setTextSize(13);
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        box.addView(title);
        TextView sub = new TextView(getContext());
        sub.setText((plugin == null ? "" : plugin.name + " · ")
                + (widget == null ? "" : widget.name) + "\n点击恢复");
        sub.setTextSize(10);
        sub.setTextColor(0xCCFFFFFF);
        sub.setGravity(Gravity.CENTER);
        box.addView(sub);
        return box;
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
        enterBadge.setVisibility(editMode || interactive || suspended ? View.GONE : View.VISIBLE);
        exitBadge.setVisibility(editMode || !interactive || suspended ? View.GONE : View.VISIBLE);
    }

    public void setInteractive(boolean value) {
        if (editMode && value) return;
        if (webView == null && value) return;
        interactive = value;
        updateInteractionUi();
        if (interactive && webView != null) {
            webView.requestFocus();
        }
    }

    @Override
    protected boolean allowLongPressDrag() {
        return !interactive;
    }

    @Override
    protected void onLongPressWithoutMove() {
        if (host != null) host.onMenuForItem(item, this);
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

    public boolean isSuspended() {
        return suspended;
    }

    /** Called when the launcher comes back; rebuild only if this widget is on the current page. */
    public void onHomeResumed() {
        if (config == null) return;
        boolean currentPage = desktop == null || item.page == desktop.getCurrentPage();
        if (!config.webWidgetUnload) {
            if (webView != null) {
                try {
                    webView.resumeTimers();
                    webView.onResume();
                } catch (Throwable ignored) {}
            }
            return;
        }
        if (!currentPage) return;
        if (webView == null) ensureWebView();
        else {
            try {
                webView.resumeTimers();
                webView.onResume();
            } catch (Throwable ignored) {}
        }
    }

    public void destroyWebView() {
        cancelSuspend();
        if (loadTask != null) handler.removeCallbacks(loadTask);
        loadTask = null;
        WebView web = webView;
        webView = null;
        if (web != null) {
            try {
                web.loadUrl("about:blank");
                web.destroy();
            } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null);
        destroyWebView();
        super.onDetachedFromWindow();
    }
}
