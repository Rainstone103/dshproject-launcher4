package com.dsh.launcher4;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.WallpaperManager;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.LauncherApps;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.UserHandle;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.widget.AdapterView;
import android.webkit.MimeTypeMap;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class LauncherActivity extends BaseActivity implements DesktopView.Host, FrameHost {
    @Override
    protected boolean isSettingsUi() {
        return false;
    }

    private static final int REQ_ICON = 1101;
    private static final int REQ_WALLPAPER = 1102;
    private static final int REQ_WIDGET_PICK = 1103;
    private static final int REQ_WIDGET_BIND = 1104;
    private static final int REQ_WIDGET_CONFIG = 1105;
    private static final int REQ_ADD_FILE = 1106;
    private static final int REQ_ADD_FOLDER = 1107;
    private static final String OPENER_LOCATE = "__locate__";
    private static final String OPENER_BUILTIN_MUSIC = "builtin:music";
    private static final String OPENER_BUILTIN_VIDEO = "builtin:video";
    private static final int APPWIDGET_HOST_ID = 0x4C34;
    private static final int BUBBLE_HOME = 0;
    private static final int BUBBLE_DRAWER = 1;
    private static final int BUBBLE_DOCK = 2;
    private static final int BUBBLE_FOLDER = 3;

    private static final class BubbleQuickAction {
        final String label;
        final int iconRes;
        final boolean destructive;
        final Runnable action;
        BubbleQuickAction(String label, int iconRes, boolean destructive, Runnable action) {
            this.label = label;
            this.iconRes = iconRes;
            this.destructive = destructive;
            this.action = action;
        }
    }

    private static final class BubbleRow {
        final String label;
        final int iconRes;
        final Drawable icon;
        final boolean destructive;
        final Runnable action;
        BubbleRow(String label, int iconRes, Drawable icon, boolean destructive, Runnable action) {
            this.label = label;
            this.iconRes = iconRes;
            this.icon = icon;
            this.destructive = destructive;
            this.action = action;
        }
    }

    private FrameLayout root;
    private ImageView customWallpaper;
    private LinearLayout content;
    private LinearLayout headerRow;
    private TextView dateView;
    private TextView doneButton;
    private TextView defaultBanner;
    private DesktopView workspace;
    private PageIndicatorView pageIndicator;
    private LinearLayout searchBar;
    private LinearLayout dock;
    private int dockContentW;
    private FrameLayout drawerRoot;
    private LinearLayout drawerContent;
    private EditText drawerSearch;
    private GridView drawerGrid;
    private TextView drawerEmpty;
    private AppAdapter drawerAdapter;

    private AppWidgetHost widgetHost;
    private Dialog folderDialog;
    private PopupWindow appBubble;
    private boolean drawerOpen;
    private boolean editMode;
    private boolean wasDefaultHome;
    private boolean appsDirty;
    private boolean desktopDirty;
    private long appliedRevision;
    private long appliedSaveToken;
    private int savedHomePage = 0;
    private boolean restoringHomePage = true;
    private Runnable resumeDeferred;
    private boolean homeInitialized;
    private boolean resumedBeforeInit;
    private boolean showingLastFrame;
    private ImageView snapshotInitialView;
    private ImageView pausedSnapshotView;
    private Bitmap pausedSnapshotBitmap;
    private boolean pausedSnapshotShowing;
    private boolean pausedSnapshotRestoreScheduled;
    private boolean homeBuildStarted;
    private boolean iconPrefetchStarted;
    private volatile boolean iconPrefetchCancelled;
    private final Handler webMemoryHandler = new Handler(Looper.getMainLooper());
    private Runnable backgroundWebUnload;
    private boolean homePaused;
    private boolean compact;
    private int dockIconSize;
    private int drawerIconSize;
    private int drawerCellWidth;
    private AppInfo drawerDragApp;
    private View drawerDownView;
    private View drawerDragGhost;
    private boolean drawerDragging;
    private boolean drawerLongPressed;
    private boolean drawerDragRevealed;
    private float drawerDownRawX;
    private float drawerDownRawY;
    private float drawerLastRawX;
    private float drawerLastRawY;
    private boolean drawerCloseSwipe;
    private AppInfo dockDragApp;
    private View dockDragGhost;
    private View dockDragSourceView;
    private boolean dockDragging;
    private boolean dockLongPressed;
    private boolean dockDragMoved;
    private float dockDownRawX;
    private float dockDownRawY;
    private float dockLastRawX;
    private float dockLastRawY;
    private Runnable dockLongPressRunnable;
    private int dockSwipeMode; // 0 none, 1 horizontal page flip, 2 swipe up for drawer
    private int drawerDownPosition = -1;
    private Runnable drawerLongPressRunnable;
    private Runnable drawerEdgeRunnable;
    private boolean drawerEdgeTriggered;
    private float drawerEdgeLastRawX;
    private float drawerEdgeLastRawY;

    private String pendingIconComponent;
    private int pendingWidgetId = -1;
    private ComponentName pendingWidgetProvider;

    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent == null ? null : intent.getAction();
            if (Intent.ACTION_DATE_CHANGED.equals(action)
                    || Intent.ACTION_TIME_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
                updateDate();
                return;
            }
            appsDirty = true;
            if (!drawerOpen && !isFinishing()) {
                handleAppsDirty();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        readSavedHomePage(savedInstanceState);
        if (showLastFrameSnapshot() && snapshotInitialView != null) {
            // Show the snapshot first, animate it in, then build the heavy view tree.
            afterNextDraw(snapshotInitialView, () -> animateSnapshotIn(snapshotInitialView,
                    () -> initializeHome(savedInstanceState)));
        } else {
            initializeHome(savedInstanceState);
        }
    }

    private void readSavedHomePage(Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            savedHomePage = savedInstanceState.getInt("home_page",
                    getSharedPreferences("launcher4_state", MODE_PRIVATE).getInt("home_page", 0));
        } else {
            savedHomePage = getSharedPreferences("launcher4_state", MODE_PRIVATE)
                    .getInt("home_page", 0);
        }
        int max = 0;
        if (config != null && config.items != null) {
            for (Config.Item item : config.items) {
                if (item != null && item.page > max) max = item.page;
            }
        }
        savedHomePage = Math.max(0, Math.min(savedHomePage, max));
    }

    private void initializeHome(Bundle savedInstanceState) {
        if (isFinishing() || homeBuildStarted) return;
        homeBuildStarted = true;
        appliedRevision = config.revision;
        appliedSaveToken = Config.saveToken();
        if (normalizeSingleAppFolders()) {
            config.save(this);
            appliedRevision = config.revision;
            appliedSaveToken = Config.saveToken();
        }
        wasDefaultHome = Config.isDefaultHome(this);
        SystemSettingsAlias.apply(this, config);
        compact = Device.isRound(this) || Device.widthDp(this) < 260;

        if ("single".equals(config.launcherMode)) {
            ModeManager.ensureSingleLayer(this, config);
            appliedRevision = config.revision;
            appliedSaveToken = Config.saveToken();
        }
        if (savedInstanceState != null) {
            pendingIconComponent = savedInstanceState.getString("pendingIcon");
            pendingWidgetId = savedInstanceState.getInt("pendingWidgetId", -1);
            String p = savedInstanceState.getString("pendingWidgetProvider");
            pendingWidgetProvider = p == null ? null : ComponentName.unflattenFromString(p);
        }

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        if (!showingLastFrame) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        if (hasWidgetItems()) initWidgetHost();
        buildUi();
        loadDesktopItems();
        ensureDockInitialized();
        rebuildDock();
        refreshDrawerApps();
        applyWallpaper();
        updateDate();
        updateDefaultBanner();
        updateBarAppearance();
        Ui.applyTypeface(root, typeface);
        if (root != null) root.post(this::checkFirstRunMode);
        if (workspace != null) {
            workspace.setInitialPage(savedHomePage);
            restoringHomePage = false;
            getSharedPreferences("launcher4_state", MODE_PRIVATE)
                    .edit().putInt("home_page", workspace.getCurrentPage()).apply();
        }

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addDataScheme("package");
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(packageReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(packageReceiver, filter);
            }
        } catch (Throwable ignored) {
        }
        homeInitialized = true;
        if (showingLastFrame) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            showingLastFrame = false;
        }
        snapshotInitialView = null;
        if (resumedBeforeInit && !homePaused) {
            resumedBeforeInit = false;
            doResumeWork();
        } else {
            resumedBeforeInit = false;
        }
    }

    private boolean hasWidgetItems() {
        for (Config.Item item : config.items) {
            if ("widget".equals(item.type)) return true;
        }
        return false;
    }

    private void pauseWebWidgets() {
        if (workspace == null) return;
        for (int i = 0; i < workspace.getChildCount(); i++) {
            View child = workspace.getChildAt(i);
            if (child instanceof WebWidgetFrame) {
                WebView web = ((WebWidgetFrame) child).getWebView();
                if (web != null) {
                    try {
                        web.onPause();
                        web.pauseTimers();
                    } catch (Throwable ignored) {}
                }
            }
        }
    }

    private void resumeWebWidgets() {
        if (workspace == null) return;
        for (int i = 0; i < workspace.getChildCount(); i++) {
            View child = workspace.getChildAt(i);
            if (child instanceof WebWidgetFrame) {
                ((WebWidgetFrame) child).onHomeResumed();
            }
        }
    }

    private boolean hasWebWidgets() {
        if (workspace == null) return false;
        for (int i = 0; i < workspace.getChildCount(); i++) {
            View child = workspace.getChildAt(i);
            if (child instanceof WebWidgetFrame
                    && ((WebWidgetFrame) child).getWebView() != null) {
                return true;
            }
        }
        return false;
    }

    private void suspendWebWidgetsForMemory() {
        if (workspace == null) return;
        for (int i = 0; i < workspace.getChildCount(); i++) {
            View child = workspace.getChildAt(i);
            if (child instanceof WebWidgetFrame) {
                ((WebWidgetFrame) child).suspendForMemory();
            }
        }
    }

    private void scheduleBackgroundWebUnload() {
        cancelBackgroundWebUnload();
        if (config == null || !config.webWidgetUnload || workspace == null) return;
        if (!hasWebWidgets()) return;
        if (shouldThrottleBackground()) {
            suspendWebWidgetsForMemory();
            return;
        }
        backgroundWebUnload = () -> {
            backgroundWebUnload = null;
            if (!homePaused || isFinishing() || workspace == null) return;
            suspendWebWidgetsForMemory();
        };
        webMemoryHandler.postDelayed(backgroundWebUnload, 30000L);
    }

    private void cancelBackgroundWebUnload() {
        if (backgroundWebUnload != null) {
            webMemoryHandler.removeCallbacks(backgroundWebUnload);
            backgroundWebUnload = null;
        }
    }

    private void initWidgetHost() {
        try {
            widgetHost = new AppWidgetHost(this, APPWIDGET_HOST_ID);
            widgetHost.startListening();
        } catch (Throwable e) {
            widgetHost = null;
        }
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.TRANSPARENT);

        customWallpaper = new ImageView(this);
        customWallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        customWallpaper.setVisibility(View.GONE);
        root.addView(customWallpaper, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(Color.TRANSPARENT);
        int roundPadding = Device.roundPaddingPx(this);
        content.setPadding(roundPadding, roundPadding, roundPadding, roundPadding);
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int side = Ui.dp(this, 16) + roundPadding;
        int contentW = Math.max(Ui.dp(this, 120), Math.min(Ui.dp(this, 560), screenW - 2 * side));
        dockContentW = contentW;

        defaultBanner = new TextView(this);
        defaultBanner.setText("设为默认桌面");
        defaultBanner.setTextSize(12);
        defaultBanner.setTextColor(palette.onPrimaryContainer);
        defaultBanner.setGravity(Gravity.CENTER);
        defaultBanner.setPadding(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        defaultBanner.setBackground(Ui.clickable(this, palette.primaryContainer, Ui.dp(this, 999), 0x33FFFFFF));
        defaultBanner.setTypeface(typeface, android.graphics.Typeface.BOLD);
        defaultBanner.setOnClickListener(v -> HomeRole.request(this));
        defaultBanner.setVisibility(View.GONE);
        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerLp.gravity = Gravity.CENTER_HORIZONTAL;
        bannerLp.topMargin = Ui.dp(this, 4);
        content.addView(defaultBanner, bannerLp);

        headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 4));
        dateView = new TextView(this);
        dateView.setTextColor(0xFFFFFFFF);
        dateView.setTextSize(16);
        dateView.setTypeface(typeface, android.graphics.Typeface.BOLD);
        dateView.setShadowLayer(Ui.dp(this, 3), 0, Ui.dp(this, 1), 0xCC000000);
        dateView.setSingleLine(true);
        dateView.setEllipsize(TextUtils.TruncateAt.END);
        dateView.setOnClickListener(v -> openCalendar());
        dateView.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        headerRow.addView(dateView, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        doneButton = button("完成", true, 16, 6);
        doneButton.setVisibility(View.GONE);
        doneButton.setOnClickListener(v -> setEditMode(false));
        headerRow.addView(doneButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(headerRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        workspace = new DesktopView(this, config, this);
        content.addView(workspace, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        pageIndicator = new PageIndicatorView(this);
        pageIndicator.setVisibility(View.GONE);
        pageIndicator.setOnClickListener(v -> {
            if (workspace != null) workspace.cyclePage();
        });
        LinearLayout.LayoutParams pageLp = new LinearLayout.LayoutParams(
                contentW, ViewGroup.LayoutParams.WRAP_CONTENT);
        pageLp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(pageIndicator, pageLp);

        searchBar = buildSearchBar();
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                contentW, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.gravity = Gravity.CENTER_HORIZONTAL;
        searchLp.topMargin = Ui.dp(this, 2);
        searchLp.bottomMargin = Ui.dp(this, 2);
        content.addView(searchBar, searchLp);
        if (compact || isSingleMode()) searchBar.setVisibility(View.GONE);

        dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams dockLp = new LinearLayout.LayoutParams(
                contentW, ViewGroup.LayoutParams.WRAP_CONTENT);
        dockLp.gravity = Gravity.CENTER_HORIZONTAL;
        dockLp.bottomMargin = Ui.dp(this, 2);
        content.addView(dock, dockLp);

        Ui.applyInsets(content, false);
        buildDrawer();
        setContentView(root);
    }

    private LinearLayout buildSearchBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        bar.setBackground(Ui.clickable(this, palette.homeChipBg, Ui.dp(this, 999), 0x33FFFFFF));
        bar.setClickable(true);
        bar.setFocusable(true);
        bar.setContentDescription("搜索应用或网址");
        bar.setMinimumHeight(Ui.dp(this, 48));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_search);
        icon.setColorFilter(palette.homeChipText);
        icon.setAlpha(0.8f);
        int iconPx = Ui.dp(this, 20);
        bar.addView(icon, new LinearLayout.LayoutParams(iconPx, iconPx));
        TextView tv = new TextView(this);
        tv.setText("搜索应用或网址");
        tv.setTextColor(palette.homeChipText);
        tv.setTextSize(15);
        tv.setTypeface(typeface);
        tv.setPadding(Ui.dp(this, 12), 0, 0, 0);
        bar.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.setOnClickListener(v -> openDrawer(true));
        return bar;
    }

    private void searchWeb(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim();
        if (q.isEmpty()) {
            hideKeyboard();
            return;
        }
        String target;
        String lower = q.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            target = q;
        } else if (lower.matches("^[a-z][a-z0-9+.-]*://.*")) {
            target = "https://www.bing.com/search?q=" + Uri.encode(q);
        } else if (!q.contains(" ") && !q.contains("\t") && !q.contains("\n")
                && (q.contains(".") || lower.startsWith("localhost"))) {
            boolean local = lower.startsWith("localhost")
                    || q.matches("^(\\d{1,3}\\.){3}\\d{1,3}(:.*)?$")
                    || lower.startsWith("10.") || lower.startsWith("192.168.")
                    || lower.startsWith("172.16.") || lower.startsWith("172.17.")
                    || lower.startsWith("172.18.") || lower.startsWith("172.19.")
                    || lower.startsWith("172.2") || lower.startsWith("172.30.")
                    || lower.startsWith("172.31.");
            target = (local ? "http://" : "https://") + q;
        } else {
            target = "https://www.bing.com/search?q=" + Uri.encode(q);
        }
        hideKeyboard();
        closeDrawerImmediate();
        try {
            Intent intent = new Intent(this, WebUrlActivity.class);
            intent.putExtra(WebUrlActivity.EXTRA_URL, target);
            startActivity(intent);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开内置网页");
        }
    }

    private void buildDrawer() {
        drawerRoot = new FrameLayout(this);
        drawerRoot.setBackgroundColor(palette.bg);
        drawerRoot.setVisibility(View.GONE);

        drawerContent = new LinearLayout(this);
        drawerContent.setOrientation(LinearLayout.VERTICAL);
        drawerContent.setBackgroundColor(palette.bg);
        int rp = Device.roundPaddingPx(this);
        drawerContent.setPadding(rp, rp, rp, rp);
        drawerRoot.addView(drawerContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 6));

        LinearLayout searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 10), 0);
        searchBox.setBackground(Ui.shape(palette.surfaceVariant, Ui.dp(this, 999)));
        searchBox.setMinimumHeight(Ui.dp(this, 48));
        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageResource(R.drawable.ic_search);
        searchIcon.setColorFilter(palette.onSurfaceVariant);
        int si = Ui.dp(this, 20);
        searchBox.addView(searchIcon, new LinearLayout.LayoutParams(si, si));
        drawerSearch = new EditText(this);
        drawerSearch.setBackground(null);
        drawerSearch.setHint("搜索应用或网址");
        drawerSearch.setHintTextColor(palette.onSurfaceVariant);
        drawerSearch.setTextColor(palette.onSurface);
        drawerSearch.setTextSize(16);
        drawerSearch.setSingleLine(true);
        drawerSearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        drawerSearch.setInputType(InputType.TYPE_CLASS_TEXT);
        drawerSearch.setPadding(Ui.dp(this, 10), 0, 0, 0);
        drawerSearch.setTypeface(typeface);
        searchBox.addView(drawerSearch, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        searchRow.addView(searchBox, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView sort = iconButton(R.drawable.ic_sort, palette.onSurface, "应用排序");
        sort.setOnClickListener(v -> showDrawerSortDialog());
        searchRow.addView(sort);
        ImageView gear = iconButton(R.drawable.ic_settings, palette.onSurface, "桌面设置");
        gear.setOnClickListener(v -> {
            closeDrawerImmediate();
            startActivity(new Intent(this, SettingsActivity.class));
        });
        searchRow.addView(gear);
        ImageView close = iconButton(R.drawable.ic_close, palette.onSurface, "关闭");
        close.setOnClickListener(v -> closeDrawer());
        searchRow.addView(close);
        drawerContent.addView(searchRow);

        FrameLayout gridWrap = new FrameLayout(this);
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        drawerContent.addView(gridWrap, gridLp);

        drawerGrid = new GridView(this);
        drawerGrid.setNumColumns(Device.drawerColumns(this));
        drawerGrid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        drawerGrid.setGravity(Gravity.CENTER_HORIZONTAL);
        drawerGrid.setVerticalSpacing(Ui.dp(this, 8));
        drawerGrid.setHorizontalSpacing(Ui.dp(this, 4));
        drawerGrid.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 10));
        drawerGrid.setClipToPadding(false);
        drawerGrid.setSelector(itemSelector());
        drawerGrid.setFocusable(false);
        drawerGrid.setBackgroundColor(Color.TRANSPARENT);
        drawerAdapter = new AppAdapter();
        drawerGrid.setAdapter(drawerAdapter);
        drawerGrid.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < drawerAdapter.getCount()) {
                AppInfo app = drawerAdapter.getItem(position);
                openAppFromDrawer(app);
            }
        });
        drawerGrid.setOnTouchListener((v, event) -> handleDrawerGridTouch(event));
        gridWrap.addView(drawerGrid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        drawerEmpty = new TextView(this);
        drawerEmpty.setText("没有匹配的应用");
        drawerEmpty.setTextColor(palette.onSurfaceVariant);
        drawerEmpty.setTextSize(15);
        drawerEmpty.setGravity(Gravity.CENTER);
        drawerEmpty.setVisibility(View.GONE);
        gridWrap.addView(drawerEmpty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        drawerSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                applyDrawerFilter(s == null ? "" : s.toString());
            }
        });
        drawerSearch.setOnEditorActionListener((v, actionId, event) -> {
            boolean submit = actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN);
            if (submit) {
                searchWeb(drawerSearch.getText() == null ? "" : drawerSearch.getText().toString());
                return true;
            }
            return false;
        });
        Ui.applyInsets(drawerContent, true);
        root.addView(drawerRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cols = Device.drawerColumns(this);
        int round = Device.roundPaddingPx(this);
        int outer = Ui.dp(this, 16) + 2 * round;
        int cell = Math.max(Ui.dp(this, 48), (screenW - outer - Ui.dp(this, 4) * (cols - 1)) / cols);
        drawerCellWidth = cell;
        drawerIconSize = Math.min(Ui.dp(this, 64), Device.iconSizePx(this, cell));
    }

    private class AppAdapter extends BaseAdapter {
        private final List<AppInfo> shown = new ArrayList<>();
        private int cellWidthOverride = 0;
        private int iconSizeOverride = 0;
        private float labelSpOverride = -1f;

        void setMetrics(int cellWidth, int iconSize, float labelSp) {
            cellWidthOverride = cellWidth;
            iconSizeOverride = iconSize;
            labelSpOverride = labelSp;
        }

        void setApps(List<AppInfo> apps) {
            shown.clear();
            if (apps != null) shown.addAll(apps);
            notifyDataSetChanged();
        }

        @Override public int getCount() { return shown.size(); }
        @Override public AppInfo getItem(int position) { return shown.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            AppInfo app = getItem(position);
            AppIconView view;
            if (convertView instanceof AppIconView) {
                view = (AppIconView) convertView;
                view.bind(app);
            } else {
                view = new AppIconView(LauncherActivity.this, app, config, false, palette);
            }
            view.setIconSize(iconSizeOverride > 0 ? iconSizeOverride : drawerIconSize);
            view.setLabelWidth(cellWidthOverride > 0 ? cellWidthOverride : drawerCellWidth);
            view.setLabelTextSize(labelSpOverride > 0 ? labelSpOverride
                    : Device.labelSizeSp(LauncherActivity.this));
            return view;
        }
    }

    private void startBackgroundIconPrefetch() {
        if (iconPrefetchStarted || iconPrefetchCancelled || isFinishing()) return;
        if (shouldThrottleBackground()) return;
        iconPrefetchStarted = true;
        final Context appContext = getApplicationContext();
        final Config cfg = config;
        final int drawerSize = drawerIconSize > 0 ? drawerIconSize : Ui.dp(appContext, 48);
        final int homeSize = workspace != null && workspace.getIconSizePx() > 0
                ? workspace.getIconSizePx() : Ui.dp(appContext, 56);
        final int currentPage = workspace == null ? 0 : workspace.getCurrentPage();
        final List<AppInfo> list = AppRepository.get().getApps(appContext);
        final Map<String, AppInfo> byKey = new LinkedHashMap<>();
        for (AppInfo app : list) if (app != null) byKey.put(app.key(), app);
        int maxPage = currentPage;
        for (Config.Item item : config.items) {
            if (item != null && item.page > maxPage) maxPage = item.page;
        }
        final int lastPage = maxPage;
        final List<Integer> pageOrder = new ArrayList<>();
        for (int d = 1; d <= lastPage + 1; d++) {
            int prev = currentPage - d;
            int next = currentPage + d;
            boolean any = false;
            if (prev >= 0 && prev <= lastPage) { pageOrder.add(prev); any = true; }
            if (next >= 0 && next <= lastPage) { pageOrder.add(next); any = true; }
            if (!any && prev < 0 && next > lastPage) break;
        }
        final List<String> pageAppKeys = new ArrayList<>();
        for (Integer page : pageOrder) {
            for (Config.Item item : config.items) {
                if (item == null || item.page != page) continue;
                if ("app".equals(item.type)) {
                    if (item.component != null) pageAppKeys.add(item.component);
                } else if ("folder".equals(item.type) && item.children != null) {
                    pageAppKeys.addAll(item.children);
                }
            }
        }
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            if (shouldThrottleBackground()) return;
            // 1) Other home pages nearest-first: previous, next, previous-1, next+1...
            for (String key : pageAppKeys) {
                if (iconPrefetchCancelled) return;
                AppInfo app = byKey.get(key);
                if (app != null) prefetchHomeIcon(appContext, app, homeSize, cfg);
            }
            if (shouldThrottleBackground()) return;
            // 2) App drawer icons, then raw icons for the rest.
            for (AppInfo app : list) {
                if (iconPrefetchCancelled) return;
                try {
                    if (app.icon == null && app.component != null) {
                        app.icon = appContext.getPackageManager().getActivityIcon(app.component);
                    }
                } catch (Throwable ignored) {
                }
                if (iconPrefetchCancelled) return;
                try {
                    IconLoader.getAppIcon(appContext, app, drawerSize, cfg);
                } catch (Throwable ignored) {
                }
            }
        }, "launcher4-icon-prefetch").start();
    }

    private void prefetchHomeIcon(Context context, AppInfo app, int size, Config cfg) {
        if (iconPrefetchCancelled || app == null) return;
        try {
            if (app.icon == null && app.component != null) {
                app.icon = context.getPackageManager().getActivityIcon(app.component);
            }
        } catch (Throwable ignored) {
        }
        if (iconPrefetchCancelled) return;
        try {
            IconLoader.getAppIcon(context, app, size, cfg);
        } catch (Throwable ignored) {
        }
    }

    private void ensureAppIcon(AppInfo app) {
        if (app == null || app.icon != null || app.component == null) return;
        try {
            app.icon = getPackageManager().getActivityIcon(app.component);
        } catch (Throwable ignored) {
        }
    }

    private AppInfo appInfoForItem(Config.Item item) {
        ComponentName cn = ComponentName.unflattenFromString(item.component);
        AppInfo main = AppRepository.get().find(this, cn);
        if (main == null) return null;
        if (item.userId == 0) return main;
        AppInfo clone = new AppInfo(main.label + (item.userId == 999 ? " · 分身" : " · 分身" + item.userId),
                main.packageName, main.component, main.icon);
        clone.firstInstallTime = main.firstInstallTime;
        clone.lastUpdateTime = main.lastUpdateTime;
        clone.timesLoaded = main.timesLoaded;
        clone.userId = item.userId;
        return clone;
    }

    private AppIconView createHomeIcon(AppInfo app, final Config.Item item) {
        AppIconView view = new AppIconView(this, app, config, true, palette);
        int iconSize = Device.iconSizePx(this, Ui.dp(this, 64));
        // Only the page that will be visible first loads its icons synchronously.
        // Off-page icons are looked up when that page becomes visible.
        view.setDeferIconLoad(item.page != savedHomePage);
        view.setIconSize(iconSize);
        view.setOnClickListener(v -> {
            if (editMode) showItemMenu(item, v);
            else launchApp(app);
        });
        return view;
    }

    private void loadDesktopItems() {
        workspace.clearItemViews();
        boolean changed = false;
        List<Config.Item> removed = new ArrayList<>();
        for (Config.Item item : config.items) {
            View view = createItemView(item);
            if (view == null) {
                if ("widget".equals(item.type)) removed.add(item);
                continue;
            }
            workspace.addItemView(view, item);
        }
        if (!removed.isEmpty()) {
            config.items.removeAll(removed);
            changed = true;
        }
        if (changed) persistConfig();
    }

    private View createItemView(final Config.Item item) {
        if ("app".equals(item.type)) {
            AppInfo app = appInfoForItem(item);
            return app == null ? null : createHomeIcon(app, item);
        }
        if ("file".equals(item.type)) {
            FileIconView view = new FileIconView(this, item, config, palette);
            view.setOnClickListener(v -> {
                if (editMode) showItemMenu(item, v);
                else openFileItem(item);
            });
            return view;
        }
        if ("folder".equals(item.type)) {
            FolderContentView folder = new FolderContentView(this, item, workspace, this, config);
            return new FolderFrame(this, folder, item, workspace, this);
        }
        if ("webwidget".equals(item.type)) {
            PluginInfo plugin = PluginManager.find(this, item.pluginId);
            if (plugin == null || !config.isPluginEnabled(plugin.id)) return null;
            PluginInfo.WidgetDef def = plugin.findWidget(item.widgetId);
            if (def == null) return null;
            if (item.w <= 0) item.w = def.widthDp;
            if (item.h <= 0) item.h = def.heightDp;
            File entry = plugin.widgetEntryFile(def);
            if (entry == null) return null;
            WebView webView = config.webWidgetUnload ? null
                    : WebHostView.create(this, plugin, entry, true, null);
            return new WebWidgetFrame(this, webView, plugin, def, config, item, workspace, this);
        }
        return null;
    }

    private void ensureDockInitialized() {
        if (config.dockInitialized) return;
        int slots = Device.dockAppSlots(this);
        List<AppInfo> defaults = defaultDockApps(slots);
        config.dock.clear();
        for (AppInfo app : defaults) config.dock.add(app.key());
        config.dockInitialized = true;
        persistConfig();
    }

    private List<AppInfo> defaultDockApps(int max) {
        List<AppInfo> result = new ArrayList<>();
        List<Intent> intents = new ArrayList<>();
        intents.add(new Intent(Intent.ACTION_DIAL));
        Intent messaging = new Intent(Intent.ACTION_MAIN);
        messaging.addCategory(Intent.CATEGORY_APP_MESSAGING);
        intents.add(messaging);
        intents.add(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")));
        intents.add(new Intent(MediaStore.ACTION_IMAGE_CAPTURE));
        for (Intent intent : intents) {
            if (result.size() >= max) break;
            ComponentName cn = AppUtil.resolveLauncherComponent(this, intent);
            if (cn == null) continue;
            AppInfo app = AppRepository.get().find(this, cn);
            if (app == null) app = AppRepository.get().findByPackage(this, cn.getPackageName());
            if (app != null && !containsApp(result, app)) result.add(app);
        }
        String[] pkgs = {"com.android.contacts", "com.android.mms", "com.android.chrome",
                "com.heytap.browser", "com.android.camera", "com.oplus.camera"};
        for (String pkg : pkgs) {
            if (result.size() >= max) break;
            AppInfo app = AppRepository.get().findByPackage(this, pkg);
            if (app != null && !containsApp(result, app)) result.add(app);
        }
        if (result.size() < max) {
            for (AppInfo app : AppRepository.get().getApps(this)) {
                if (result.size() >= max) break;
                if (getPackageName().equals(app.packageName)) continue;
                if (!containsApp(result, app)) result.add(app);
            }
        }
        return result;
    }

    private boolean containsApp(List<AppInfo> list, AppInfo app) {
        for (AppInfo a : list) if (a.key().equals(app.key())) return true;
        return false;
    }


    private boolean handleDockIconTouch(View source, MotionEvent ev, AppInfo app) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            cancelDockLongPress();
            dockDownRawX = ev.getRawX();
            dockDownRawY = ev.getRawY();
            dockLastRawX = dockDownRawX;
            dockLastRawY = dockDownRawY;
            dockDragApp = app;
            dockDragSourceView = source;
            dockDragging = false;
            dockLongPressed = false;
            dockDragMoved = false;
            dockSwipeMode = 0;
            dockLongPressRunnable = () -> {
                dockLongPressRunnable = null;
                if (dockDragApp == null || dockDragSourceView == null) return;
                dockLongPressed = true;
                dockDragging = true;
                dockDragGhost = createDrawerDragGhost(dockDragApp);
                root.addView(dockDragGhost, new FrameLayout.LayoutParams(Ui.dp(this, 88), Ui.dp(this, 98)));
                updateFloatingGhost(dockDragGhost, dockLastRawX, dockLastRawY);
                dockDragSourceView.setAlpha(0.25f);
                source.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            };
            source.postDelayed(dockLongPressRunnable, ViewConfiguration.getLongPressTimeout() + 55L);
            return false;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            dockLastRawX = ev.getRawX();
            dockLastRawY = ev.getRawY();
            if (dockSwipeMode != 0) return true;
            if (dockDragging) {
                updateFloatingGhost(dockDragGhost, dockLastRawX, dockLastRawY);
                float dx = dockLastRawX - dockDownRawX;
                float dy = dockLastRawY - dockDownRawY;
                if (dx * dx + dy * dy > Ui.dp(this, 5) * Ui.dp(this, 5)) dockDragMoved = true;
                return true;
            }
            if (dockLongPressRunnable != null) {
                float dx = ev.getRawX() - dockDownRawX;
                float dy = ev.getRawY() - dockDownRawY;
                int slop = ViewConfiguration.get(this).getScaledTouchSlop();
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.35f) {
                    cancelDockLongPress();
                    dockSwipeMode = 1;
                    return true;
                }
                if (dy < -slop && Math.abs(dy) > Math.abs(dx) * 1.35f) {
                    cancelDockLongPress();
                    dockSwipeMode = 2;
                    return true;
                }
                if (dx * dx + dy * dy > slop * slop) cancelDockLongPress();
            }
            return false;
        }
        if (action == MotionEvent.ACTION_UP) {
            cancelDockLongPress();
            if (!dockDragging && dockSwipeMode != 0) {
                int mode = dockSwipeMode;
                dockSwipeMode = 0;
                if (mode == 1 && workspace != null) {
                    float dx = ev.getRawX() - dockDownRawX;
                    if (dx < 0) workspace.flipPage(1);
                    else if (dx > 0) workspace.flipPage(-1);
                } else if (mode == 2 && config.swipeUpDrawer) {
                    openDrawer(false);
                }
                dockDragApp = null;
                dockDragSourceView = null;
                return true;
            }
            if (dockDragging) {
                AppInfo dragged = dockDragApp;
                View sourceView = dockDragSourceView;
                boolean moved = dockDragMoved;
                removeFloatingGhost(dockDragGhost);
                dockDragGhost = null;
                if (sourceView != null) sourceView.setAlpha(1f);
                dockDragging = false;
                dockLongPressed = false;
                dockDragApp = null;
                dockDragSourceView = null;
                dockDragMoved = false;
                if (dragged != null && workspace != null
                        && workspace.containsRaw(ev.getRawX(), ev.getRawY())) {
                    dropDockApp(dragged, ev.getRawX(), ev.getRawY());
                } else if (dragged != null && !moved) {
                    showDockMenu(dragged, sourceView);
                }
                return true;
            }
            dockDragApp = null;
            dockDragSourceView = null;
            return false;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            cancelDockLongPress();
            dockSwipeMode = 0;
            if (dockDragging) {
                removeFloatingGhost(dockDragGhost);
                dockDragGhost = null;
                if (dockDragSourceView != null) dockDragSourceView.setAlpha(1f);
                dockDragging = false;
                dockLongPressed = false;
                dockDragApp = null;
                dockDragSourceView = null;
                dockDragMoved = false;
                return true;
            }
            dockDragApp = null;
            dockDragSourceView = null;
            return false;
        }
        return false;
    }

    private void cancelDockLongPress() {
        if (dockLongPressRunnable != null) {
            if (dockDragSourceView != null) dockDragSourceView.removeCallbacks(dockLongPressRunnable);
            dockLongPressRunnable = null;
        }
    }

    private void updateFloatingGhost(View ghost, float rawX, float rawY) {
        if (ghost == null) return;
        int[] loc = new int[2];
        root.getLocationOnScreen(loc);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) ghost.getLayoutParams();
        if (lp == null) lp = new FrameLayout.LayoutParams(Ui.dp(this, 88), Ui.dp(this, 98));
        lp.leftMargin = Math.round(rawX - loc[0] - Ui.dp(this, 44));
        lp.topMargin = Math.round(rawY - loc[1] - Ui.dp(this, 49));
        ghost.setLayoutParams(lp);
    }

    private void removeFloatingGhost(View ghost) {
        if (ghost == null) return;
        if (ghost.getParent() == root) root.removeView(ghost);
    }

    private void removeFromDock(String key) {
        if (key == null) return;
        while (config.dock.remove(key)) { }
    }

    private void dropDockApp(AppInfo app, float rawX, float rawY) {
        if (app == null || workspace == null) return;
        Config.Item target = workspace.findItemAtRaw(rawX, rawY);
        if (target != null && "folder".equals(target.type)) {
            removeFromDock(app.key());
            String key = app.key();
            removeAppFromFolders(key);
            removeHomeAppItem(key);
            if (!target.children.contains(key)) target.children.add(key);
            if (workspace != null) workspace.clearExtraPages();
            persistConfig();
            recreate();
            AppUtil.toast(this, "已放入文件夹");
            return;
        }
        if (target != null && "app".equals(target.type) && target.userId == 0
                && !target.component.equals(app.key())) {
            removeFromDock(app.key());
            String sourceKey = app.key();
            String targetKey = target.component;
            removeAppFromFolders(sourceKey);
            removeAppFromFolders(targetKey);
            removeHomeAppItem(sourceKey);
            Config.Item folder = makeFolder(nextFolderName(), null, target);
            folder.children.clear();
            folder.children.add(targetKey);
            folder.children.add(sourceKey);
            config.items.remove(target);
            config.items.add(folder);
            if (workspace != null) workspace.clearExtraPages();
            persistConfig();
            recreate();
            AppUtil.toast(this, "已合并成文件夹");
            return;
        }
        removeFromDock(app.key());
        Config.Item item = new Config.Item();
        item.type = "app";
        item.component = app.key();
        item.page = workspace.getCurrentPage();
        item.x = -1f;
        item.y = -1f;
        config.items.add(item);
        AppIconView view = createHomeIcon(app, item);
        workspace.addItemView(view, item);
        workspace.placeNewItemAtDrop(item, rawX, rawY);
        persistConfig();
        rebuildDock();
        AppUtil.toast(this, "已从 Dock 移到桌面");
    }

    private boolean showDockDrawerButton() {
        return !isSingleMode() && config.drawerButtonDrawer;
    }

    private int dockAppCapacity() {
        return Math.max(1, Device.dockSlots(this) - (showDockDrawerButton() ? 1 : 0));
    }

    private void rebuildDock() {
        if (dock == null) return;
        dock.removeAllViews();
        int totalSlots = Device.dockSlots(this);
        boolean showDrawer = showDockDrawerButton();
        int maxApps = Math.max(1, totalSlots - (showDrawer ? 1 : 0));
        int iconSize = Ui.dp(this, compact ? 26 : 46);
        dockIconSize = iconSize;
        java.util.List<AppInfo> apps = new java.util.ArrayList<>();
        for (String key : config.dock) {
            if (apps.size() >= maxApps) break;
            ComponentName cn = ComponentName.unflattenFromString(key);
            if (cn == null) continue;
            AppInfo app = AppRepository.get().find(this, cn);
            if (app != null) apps.add(app);
        }
        int cellW = totalSlots > 0 && dockContentW > 0 ? dockContentW / totalSlots : 0;
        int actual = apps.size() + (showDrawer ? 1 : 0);
        int extra = Math.max(0, totalSlots - actual);
        LinearLayout.LayoutParams spacerLp = new LinearLayout.LayoutParams(0, 1, 1f);
        if (extra > 0) dock.addView(new View(this), spacerLp);
        for (AppInfo app : apps) {
            final AppInfo dockApp = app;
            AppIconView view = new AppIconView(this, app, config, true, palette);
            view.setIconSize(iconSize);
            view.setLabelTextSize(Math.max(9, Device.labelSizeSp(this)));
            if (cellW > 0) view.setLabelWidth(cellW);
            view.setOnClickListener(v -> {
                if (!dockDragging) launchApp(dockApp);
            });
            view.setOnTouchListener((v, event) -> handleDockIconTouch(v, event, dockApp));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    cellW > 0 ? cellW : 0, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (cellW <= 0) lp.weight = 1f;
            dock.addView(view, lp);
        }
        if (showDrawer) {
            View drawerButton = createDrawerButton(iconSize);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    cellW > 0 ? cellW : 0, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (cellW <= 0) lp.weight = 1f;
            dock.addView(drawerButton, lp);
        }
        if (extra > 0) dock.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        dock.setVisibility(View.VISIBLE);
    }

    private View createDrawerButton(int iconSize) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setClickable(true);
        container.setFocusable(true);
        container.setContentDescription("所有应用");
        container.setBackground(Ui.clickableTransparent(this, Ui.dp(this, 12), 0x33FFFFFF));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_apps);
        icon.setColorFilter(0xFFFFFFFF);
        icon.setPadding(Math.round(iconSize * 0.25f), Math.round(iconSize * 0.25f),
                Math.round(iconSize * 0.25f), Math.round(iconSize * 0.25f));
        float radius = "circle".equals(config.iconShape) ? iconSize / 2f : iconSize * 0.24f;
        icon.setBackground(Ui.shape(0x33FFFFFF, radius));
        container.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
        TextView label = new TextView(this);
        label.setText("应用");
        label.setTextColor(0xFFFFFFFF);
        label.setTextSize(Math.max(9, Device.labelSizeSp(this)));
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setIncludeFontPadding(false);
        label.setPadding(0, Ui.dp(this, 2), 0, 0);
        label.setShadowLayer(Ui.dp(this, 2), 0, Ui.dp(this, 1), 0xB0000000);
        label.setTypeface(typeface);
        container.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        container.setOnClickListener(v -> openDrawer(false));
        return container;
    }

    private void refreshDrawerApps() {
        if (drawerAdapter == null) return;
        List<AppInfo> apps = AppRepository.get().getApps(this);
        applyDrawerFilter(drawerSearch == null ? "" : drawerSearch.getText().toString());
        if (drawerEmpty != null) {
            drawerEmpty.setVisibility(drawerAdapter.getCount() == 0 ? View.VISIBLE : View.GONE);
        }
    }

    private void applyDrawerFilter(String query) {
        if (drawerAdapter == null) return;
        String q = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
        List<AppInfo> all = AppRepository.get().getApps(this);
        List<AppInfo> filtered = new ArrayList<>();
        if (q.isEmpty()) {
            filtered.addAll(all);
        } else {
            for (AppInfo app : all) {
                if ((app.label != null && app.label.toLowerCase(Locale.getDefault()).contains(q))
                        || (app.packageName != null && app.packageName.toLowerCase(Locale.getDefault()).contains(q))) {
                    filtered.add(app);
                }
            }
        }
        sortDrawerApps(filtered);
        drawerAdapter.setApps(filtered);
        if (drawerEmpty != null) {
            drawerEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void sortDrawerApps(List<AppInfo> apps) {
        final boolean byInstall = "install".equals(config.appSortMode);
        if (byInstall) AppRepository.get().hydrateTimes(this, apps);
        final boolean desc = config.appSortDescending;
        final Collator collator = Collator.getInstance(Locale.getDefault());
        Collections.sort(apps, (a, b) -> {
            int c;
            if (byInstall) {
                c = Long.compare(a.firstInstallTime, b.firstInstallTime);
            } else {
                c = collator.compare(a.label, b.label);
            }
            if (c == 0) c = a.key().compareTo(b.key());
            return desc ? -c : c;
        });
    }

    private void setDrawerSort(String mode, boolean descending) {
        config.appSortMode = mode;
        config.appSortDescending = descending;
        persistConfig();
        applyDrawerFilter(drawerSearch == null ? "" : drawerSearch.getText().toString());
    }

    private void showDrawerSortDialog() {
        String[] labels = {"名称 A→Z", "名称 Z→A", "安装日期 新→旧", "安装日期 旧→新"};
        int current = 0;
        if ("name".equals(config.appSortMode)) {
            current = config.appSortDescending ? 1 : 0;
        } else {
            current = config.appSortDescending ? 2 : 3;
        }
        final List<String> shown = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            shown.add((i == current ? "✓ " : "　 ") + labels[i]);
        }
        final List<Runnable> actions = new ArrayList<>();
        actions.add(() -> setDrawerSort("name", false));
        actions.add(() -> setDrawerSort("name", true));
        actions.add(() -> setDrawerSort("install", true));
        actions.add(() -> setDrawerSort("install", false));
        showLauncherMenu("应用抽屉排序", null, shown, actions);
    }


    private boolean handleDrawerGridTouch(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            cancelDrawerLongPress();
            cancelDrawerEdgeTimer();
            drawerEdgeTriggered = false;
            drawerDownRawX = ev.getRawX();
            drawerDownRawY = ev.getRawY();
            drawerLastRawX = drawerDownRawX;
            drawerLastRawY = drawerDownRawY;
            drawerDragging = false;
            drawerLongPressed = false;
            drawerDragRevealed = false;
            drawerCloseSwipe = false;
            drawerDownPosition = drawerGrid.pointToPosition((int) ev.getX(), (int) ev.getY());
            drawerDownView = drawerDownPosition >= 0
                    ? drawerGrid.getChildAt(drawerDownPosition - drawerGrid.getFirstVisiblePosition())
                    : null;
            drawerDragApp = drawerDownPosition >= 0 && drawerDownPosition < drawerAdapter.getCount()
                    ? drawerAdapter.getItem(drawerDownPosition) : null;
            if (drawerDragApp != null) {
                drawerLongPressRunnable = () -> {
                    drawerLongPressRunnable = null;
                    if (drawerDragApp == null) return;
                    drawerLongPressed = true;
                    drawerDragging = true;
                    setRootGestureExclusion(true);
                    hideKeyboard();
                    drawerRoot.animate().cancel();
                    drawerDragGhost = createDrawerDragGhost(drawerDragApp);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                            Ui.dp(this, 88), Ui.dp(this, 98));
                    root.addView(drawerDragGhost, lp);
                    updateDrawerGhost(drawerLastRawX, drawerLastRawY);
                    drawerGrid.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                };
                drawerGrid.postDelayed(drawerLongPressRunnable, ViewConfiguration.getLongPressTimeout() + 55L);
            }
            return false;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            drawerLastRawX = ev.getRawX();
            drawerLastRawY = ev.getRawY();
            if (drawerCloseSwipe) return true;
            if (drawerDragging) {
                updateDrawerGhost(drawerLastRawX, drawerLastRawY);
                if (!drawerDragRevealed) {
                    // The drag has started: immediately reveal home so the app can be
                    // dropped on the desktop, dock, folder or a new page.
                    drawerDragRevealed = true;
                    content.setVisibility(View.VISIBLE);
                    drawerRoot.setAlpha(0f);
                    updateBarAppearance();
                }
                updateDrawerEdgeTimer(drawerLastRawX, drawerLastRawY);
                return true;
            }
            if (!drawerGrid.canScrollVertically(-1)) {
                float dx = ev.getRawX() - drawerDownRawX;
                float dy = ev.getRawY() - drawerDownRawY;
                int slop = ViewConfiguration.get(this).getScaledTouchSlop();
                if (dy > slop && Math.abs(dy) > Math.abs(dx) * 1.35f) {
                    cancelDrawerLongPress();
                    drawerCloseSwipe = true;
                    return true;
                }
            }
            if (drawerLongPressRunnable != null) {
                float dx = ev.getRawX() - drawerDownRawX;
                float dy = ev.getRawY() - drawerDownRawY;
                int slop = ViewConfiguration.get(this).getScaledTouchSlop();
                if (dx * dx + dy * dy > slop * slop) cancelDrawerLongPress();
            }
            return false;
        }
        if (action == MotionEvent.ACTION_UP) {
            cancelDrawerLongPress();
            if (drawerCloseSwipe) {
                drawerCloseSwipe = false;
                drawerDragApp = null;
                closeDrawer();
                return true;
            }
            if (drawerDragging) {
                cancelDrawerEdgeTimer();
                drawerEdgeTriggered = false;
                setRootGestureExclusion(false);
                boolean revealed = drawerDragRevealed;
                AppInfo app = drawerDragApp;
                boolean draggable = app != null;
                removeDrawerGhost();
                drawerDragging = false;
                drawerLongPressed = false;
                drawerDragRevealed = false;
                if (revealed && draggable && isOverDock(ev.getRawX(), ev.getRawY())) {
                    if (!dropDrawerAppOnDock(app)) restoreDrawerAfterDrag();
                } else if (revealed && draggable && workspace != null
                        && workspace.containsRaw(ev.getRawX(), ev.getRawY())) {
                    dropDrawerApp(app, ev.getRawX(), ev.getRawY());
                } else if (revealed) {
                    restoreDrawerAfterDrag();
                } else {
                    restoreDrawerAfterDrag();
                    if (draggable) showDrawerAppMenu(app, drawerDownView);
                }
                drawerDragApp = null;
                return true;
            }
            drawerDragApp = null;
            return false;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            cancelDrawerLongPress();
            cancelDrawerEdgeTimer();
            drawerEdgeTriggered = false;
            drawerCloseSwipe = false;
            if (drawerDragging) {
                setRootGestureExclusion(false);
                removeDrawerGhost();
                drawerDragging = false;
                drawerLongPressed = false;
                drawerDragRevealed = false;
                restoreDrawerAfterDrag();
                drawerDragApp = null;
                return true;
            }
            drawerDragApp = null;
            return false;
        }
        return false;
    }

    private void setRootGestureExclusion(boolean active) {
        if (Build.VERSION.SDK_INT < 29 || root == null) return;
        try {
            if (active) {
                int w = root.getWidth();
                int h = root.getHeight();
                int edge = Ui.dp(this, 64);
                List<Rect> rects = new ArrayList<>();
                rects.add(new Rect(0, 0, Math.min(w, edge), h));
                rects.add(new Rect(Math.max(0, w - edge), 0, w, h));
                root.setSystemGestureExclusionRects(rects);
            } else {
                root.setSystemGestureExclusionRects(new ArrayList<Rect>());
            }
        } catch (Throwable ignored) {
        }
    }

    private void cancelDrawerEdgeTimer() {
        if (drawerEdgeRunnable != null && root != null) {
            root.removeCallbacks(drawerEdgeRunnable);
        }
        drawerEdgeRunnable = null;
    }

    private void updateDrawerEdgeTimer(float rawX, float rawY) {
        drawerEdgeLastRawX = rawX;
        drawerEdgeLastRawY = rawY;
        if (!drawerDragging || !drawerDragRevealed || drawerEdgeTriggered || root == null) {
            cancelDrawerEdgeTimer();
            return;
        }
        float threshold = getResources().getDisplayMetrics().widthPixels
                - Ui.dp(this, 24);
        if (rawX >= threshold) {
            if (drawerEdgeRunnable == null) {
                drawerEdgeRunnable = new Runnable() {
                    @Override
                    public void run() {
                        drawerEdgeRunnable = null;
                        if (!drawerDragging || drawerDragApp == null || workspace == null) return;
                        drawerEdgeTriggered = true;
                        workspace.openPageBeyondCurrent();
                    }
                };
                root.postDelayed(drawerEdgeRunnable, 500L);
            }
        } else {
            cancelDrawerEdgeTimer();
        }
    }

    private void cancelDrawerLongPress() {
        if (drawerLongPressRunnable != null) {
            drawerGrid.removeCallbacks(drawerLongPressRunnable);
            drawerLongPressRunnable = null;
        }
    }

    private View createDrawerDragGhost(AppInfo app) {
        LinearLayout ghost = new LinearLayout(this);
        ghost.setOrientation(LinearLayout.VERTICAL);
        ghost.setGravity(Gravity.CENTER_HORIZONTAL);
        ghost.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 4));
        ghost.setBackground(Ui.shape(0x44101010, Ui.dp(this, 18)));
        int iconSize = Ui.dp(this, 64);
        ImageView icon = new ImageView(this);
        android.graphics.Bitmap bmp = IconLoader.getAppIcon(this, app, iconSize, config);
        if (bmp != null) icon.setImageBitmap(bmp);
        else icon.setImageResource(R.drawable.ic_file);
        ghost.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
        TextView label = new TextView(this);
        label.setText(app.label);
        label.setTextColor(0xFFFFFFFF);
        label.setTextSize(11);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setShadowLayer(Ui.dp(this, 2), 0, Ui.dp(this, 1), 0xCC000000);
        label.setTypeface(typeface);
        ghost.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ghost.setAlpha(0.96f);
        ghost.setElevation(Ui.dp(this, 14));
        return ghost;
    }

    private void updateDrawerGhost(float rawX, float rawY) {
        if (drawerDragGhost == null) return;
        int[] loc = new int[2];
        root.getLocationOnScreen(loc);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) drawerDragGhost.getLayoutParams();
        if (lp == null) lp = new FrameLayout.LayoutParams(Ui.dp(this, 88), Ui.dp(this, 98));
        lp.leftMargin = Math.round(rawX - loc[0] - Ui.dp(this, 44));
        lp.topMargin = Math.round(rawY - loc[1] - Ui.dp(this, 49));
        drawerDragGhost.setLayoutParams(lp);
    }

    private void removeDrawerGhost() {
        if (drawerDragGhost != null) {
            if (drawerDragGhost.getParent() == root) root.removeView(drawerDragGhost);
            drawerDragGhost = null;
        }
    }

    private void restoreDrawerAfterDrag() {
        if (workspace != null) workspace.clearExtraPages();
        if (drawerRoot != null) {
            drawerRoot.setAlpha(1f);
        }
        if (content != null) content.setVisibility(View.INVISIBLE);
        updateBarAppearance();
    }

    private boolean isOverDock(float rawX, float rawY) {
        if (dock == null || dock.getVisibility() != View.VISIBLE) return false;
        int[] loc = new int[2];
        dock.getLocationOnScreen(loc);
        return rawX >= loc[0] && rawX <= loc[0] + dock.getWidth()
                && rawY >= loc[1] && rawY <= loc[1] + dock.getHeight();
    }

    private boolean dropDrawerAppOnDock(AppInfo app) {
        if (app == null) return false;
        if (app.userId != 0) {
            AppUtil.toast(this, "分身应用暂不能固定到 Dock");
            return false;
        }
        String key = app.key();
        if (config.dock.contains(key)) {
            AppUtil.toast(this, "已在 Dock 中");
            return true;
        }
        if (config.dock.size() >= dockAppCapacity()) {
            AppUtil.toast(this, "Dock 已满");
            return false;
        }
        config.dock.add(key);
        if (workspace != null) workspace.clearExtraPages();
        persistConfig();
        rebuildDock();
        closeDrawerImmediate();
        AppUtil.toast(this, "已拖入 Dock");
        return true;
    }

    private void dropDrawerApp(AppInfo app, float rawX, float rawY) {
        if (app == null || workspace == null) {
            restoreDrawerAfterDrag();
            return;
        }
        Config.Item target = workspace.findItemAtRaw(rawX, rawY);
        if (target != null && "folder".equals(target.type)) {
            closeDrawerImmediate();
            String key = app.key();
            removeAppFromFolders(key);
            removeHomeAppItem(key);
            if (!target.children.contains(key)) target.children.add(key);
            persistConfig();
            recreate();
            AppUtil.toast(this, "已放入文件夹");
            return;
        }
        if (target != null && "app".equals(target.type) && target.userId == 0
                && !target.component.equals(app.key())) {
            closeDrawerImmediate();
            String sourceKey = app.key();
            String targetKey = target.component;
            removeAppFromFolders(sourceKey);
            removeAppFromFolders(targetKey);
            removeHomeAppItem(sourceKey);
            Config.Item folder = makeFolder(nextFolderName(), null, target);
            folder.children.clear();
            folder.children.add(targetKey);
            folder.children.add(sourceKey);
            config.items.remove(target);
            config.items.add(folder);
            persistConfig();
            recreate();
            AppUtil.toast(this, "已合并成文件夹");
            return;
        }
        closeDrawerImmediate();
        Config.Item item = new Config.Item();
        item.type = "app";
        item.component = app.key();
        item.page = workspace.getCurrentPage();
        item.x = -1f;
        item.y = -1f;
        config.items.add(item);
        AppIconView view = createHomeIcon(app, item);
        workspace.addItemView(view, item);
        workspace.placeNewItemAtDrop(item, rawX, rawY);
        workspace.clearExtraPages();
        persistConfig();
        AppUtil.toast(this, "已添加到桌面");
    }

    private void openDrawer(boolean focusSearch) {
        if (isSingleMode()) return;
        pauseWebWidgets();
        if (drawerOpen) {
            if (focusSearch) focusSearch();
            return;
        }
        drawerOpen = true;
        refreshDrawerApps();
        if (drawerSearch != null) {
            drawerSearch.setText("");
            applyDrawerFilter("");
        }
        content.setVisibility(View.INVISIBLE);
        drawerRoot.setAlpha(1f);
        drawerRoot.setVisibility(View.VISIBLE);
        drawerRoot.setTranslationY(root.getHeight() > 0 ? root.getHeight() : Ui.dp(this, 700));
        drawerRoot.animate().translationY(0f).setDuration(260)
                .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f)).start();
        Ui.setBarIcons(getWindow(), !palette.dark);
        if (focusSearch) {
            focusSearch();
        } else {
            hideKeyboard();
        }
    }

    private void focusSearch() {
        if (drawerSearch == null) return;
        drawerSearch.post(() -> {
            drawerSearch.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(drawerSearch, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void hideKeyboard() {
        if (drawerSearch == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(drawerSearch.getWindowToken(), 0);
        drawerSearch.clearFocus();
    }

    private void closeDrawer() {
        if (!drawerOpen) return;
        drawerOpen = false;
        hideKeyboard();
        drawerRoot.animate().translationY(root.getHeight() > 0 ? root.getHeight() : Ui.dp(this, 700))
                .setInterpolator(new PathInterpolator(0.4f, 0f, 1f, 1f))
                .setDuration(220).withEndAction(() -> {
                    drawerRoot.setVisibility(View.GONE);
                    drawerRoot.setTranslationY(0f);
                    if (content != null) content.setVisibility(View.VISIBLE);
                }).start();
        updateBarAppearance();
        resumeWebWidgets();
        if (desktopDirty) {
            desktopDirty = false;
            handleAppsDirty();
        }
    }

    private void closeDrawerImmediate() {
        if (!drawerOpen) return;
        drawerOpen = false;
        hideKeyboard();
        if (drawerRoot != null) {
            drawerRoot.animate().cancel();
            drawerRoot.setVisibility(View.GONE);
            drawerRoot.setTranslationY(0f);
            drawerRoot.setAlpha(1f);
        }
        if (content != null) content.setVisibility(View.VISIBLE);
        updateBarAppearance();
        resumeWebWidgets();
    }

    private void openAppFromDrawer(AppInfo app) {
        if (app == null) return;
        closeDrawerImmediate();
        launchApp(app);
    }

    private boolean isSystemSettingsPackage(AppInfo app) {
        if (app == null || app.packageName == null) return false;
        String p = app.packageName;
        return "com.android.settings".equals(p)
                || "com.oplus.settings".equals(p)
                || "com.coloros.settings".equals(p);
    }

    private boolean isLauncherSettingsEntry(AppInfo app) {
        if (app == null || !getPackageName().equals(app.packageName)) return false;
        String c = app.component == null ? null : app.component.flattenToString();
        return c != null && (c.endsWith("SystemSettingsActivity")
                || c.endsWith("SystemSettingsEntry"));
    }

    private void launchApp(AppInfo app) {
        if (app == null) return;
        if (app.userId != 0) {
            launchCloneApp(app);
            return;
        }
        boolean usesSystemSettings = isSystemSettingsPackage(app)
                || isLauncherSettingsEntry(app);
        if (usesSystemSettings && "default".equals(config.settingsStyle)) {
            // "不修改" must always land in the real system Settings. This also
            // catches an old home shortcut that still points at Launcher4's
            // activity-alias after the style was changed back.
            SystemSettingsAlias.apply(this, config);
            openSystemSettingsRespectingStyle();
            return;
        }
        if (usesSystemSettings) {
            startActivity(new Intent(this, SystemSettingsActivity.class));
            return;
        }
        AppUtil.openComponent(this, app.component);
    }

    private void launchCloneApp(final AppInfo app) {
        if (!ShizukuShell.hasPermission()) {
            AppUtil.toast(this, "需要 Shizuku 授权才能打开系统分身应用");
            return;
        }
        final String component = app.key();
        new Thread(() -> {
            ShellBackend backend = new ShizukuShell();
            ShellResult r = backend.run("am start -f 0x10200000 --user "
                    + app.userId + " -n " + component);
            final boolean ok = r.success() && r.output != null
                    && !r.output.toLowerCase(Locale.ROOT).contains("error")
                    && !r.output.toLowerCase(Locale.ROOT).contains("exception");
            if (!ok) {
                runOnUiThread(() -> AppUtil.toast(this, "无法打开分身应用："
                        + (r.output == null ? "" : r.output.trim())));
            }
        }, "launcher4-clone-launch").start();
    }

    private void openSystemSettingsRespectingStyle() {
        if (!"default".equals(config.settingsStyle)) {
            startActivity(new Intent(this, SystemSettingsActivity.class));
            return;
        }
        try {
            Intent intent = new Intent(Settings.ACTION_SETTINGS);
            intent.setPackage("com.android.settings");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(intent);
        } catch (Throwable e) {
            try {
                Intent fallback = new Intent(Settings.ACTION_SETTINGS);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                startActivity(fallback);
            } catch (Throwable ignored) {
                AppUtil.toast(this, "无法打开系统设置");
            }
        }
    }

    private void openCalendar() {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory("android.intent.category.APP_CALENDAR");
            ComponentName cn = AppUtil.resolveLauncherComponent(this, intent);
            if (cn != null) {
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.APP_CALENDAR")
                        .setComponent(cn));
            } else {
                AppUtil.toast(this, "没有找到日历应用");
            }
        } catch (Throwable e) {
            AppUtil.toast(this, "没有找到日历应用");
        }
    }

    private boolean isSingleMode() {
        return "single".equals(config.launcherMode);
    }

    private void checkFirstRunMode() {
        if (config.modeChosen) return;
        final String[] labels = {"抽屉模式（推荐）：应用在抽屉里，桌面放快捷方式",
                "单层桌面：所有应用直接铺在桌面"};
        final boolean drawerMode = config.swipeUpDrawer || config.drawerButtonDrawer;
        final int[] selected = { drawerMode ? 0 : 1 };
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle("选择桌面模式")
                .setSingleChoiceItems(labels, selected[0], (dialog, which) -> selected[0] = which)
                .setCancelable(false)
                .setPositiveButton("开始使用", (dialog, which) -> {
                    boolean useDrawer = selected[0] != 1;
                    config.launcherMode = useDrawer ? "drawer" : "single";
                    config.swipeUpDrawer = useDrawer;
                    config.drawerButtonDrawer = useDrawer;
                    config.modeChosen = true;
                    ModeManager.applyMode(this, config);
                    config.save(this);
                    recreate();
                }).show();
    }

    private void updateDate() {
        if (dateView == null) return;
        try {
            String pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdM");
            if (pattern == null || pattern.isEmpty()) pattern = "M月d日 EEEE";
            SimpleDateFormat sdf = new SimpleDateFormat(pattern, Locale.getDefault());
            dateView.setText(sdf.format(new Date()));
        } catch (Throwable e) {
            dateView.setText("");
        }
    }

    private void updateDefaultBanner() {
        if (defaultBanner == null) return;
        boolean shouldShow = !compact && !Config.isDefaultHome(this);
        defaultBanner.setVisibility(shouldShow ? View.VISIBLE : View.GONE);
    }

    private void applyWallpaper() {
        if (customWallpaper == null) return;
        if ("custom".equals(config.wallpaperMode) && config.wallpaperPath != null
                && !config.wallpaperPath.isEmpty()) {
            File file = new File(DataStore.root(this), config.wallpaperPath);
            if (file.isFile()) {
                Bitmap bmp = decodeWallpaper(file);
                if (bmp != null) {
                    customWallpaper.setImageBitmap(bmp);
                    customWallpaper.setVisibility(View.VISIBLE);
                    updateBarAppearance();
                    return;
                }
            }
        }
        customWallpaper.setVisibility(View.GONE);
        customWallpaper.setImageDrawable(null);
        updateBarAppearance();
    }

    private static final String HOME_SNAPSHOT_FILE = "home-last-frame.png";

    /** Shows the last home frame as the window background while the real view builds. */
    private boolean showLastFrameSnapshot() {
        try {
            File file = new File(DataStore.root(this), HOME_SNAPSHOT_FILE);
            if (!file.isFile()) return false;
            File pageFile = new File(DataStore.root(this), HOME_SNAPSHOT_FILE + ".page");
            String pageText = DataStore.readText(pageFile);
            if (pageText == null) return false;
            int snapshotPage;
            try {
                snapshotPage = Integer.parseInt(pageText.trim());
            } catch (Throwable e) {
                return false;
            }
            if (snapshotPage != savedHomePage) return false;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inScaled = false;
            Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            if (bmp == null) return false;
            int sw = getResources().getDisplayMetrics().widthPixels;
            int sh = getResources().getDisplayMetrics().heightPixels;
            if (bmp.getWidth() != sw || bmp.getHeight() != sh) {
                bmp.recycle();
                return false;
            }
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            ImageView snapshot = new ImageView(this);
            snapshot.setScaleType(ImageView.ScaleType.FIT_XY);
            snapshot.setImageBitmap(bmp);
            snapshot.setScaleX(0.94f);
            snapshot.setScaleY(0.94f);
            snapshot.setAlpha(0.85f);
            setContentView(snapshot, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            snapshotInitialView = snapshot;
            showingLastFrame = true;
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** Keeps a lightweight last-frame content view while paused and saves it for process restarts. */
    private void captureHomeSnapshot() {
        if (!homeInitialized || root == null || drawerOpen || editMode || pausedSnapshotShowing) return;
        final int w = root.getWidth();
        final int h = root.getHeight();
        if (w <= 0 || h <= 0) return;
        final Bitmap bmp;
        try {
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            root.draw(canvas);
        } catch (Throwable e) {
            return;
        }
        final int snapshotPage = workspace == null ? 0 : workspace.getCurrentPage();
        // Cover the heavy home view with the snapshot while paused, but keep the
        // real view attached so WebViews keep their state. The root is hidden
        // (not detached) so the first frame only needs to draw this ImageView.
        try {
            ViewParent rootParent = root.getParent();
            if (rootParent instanceof ViewGroup) {
                ImageView snapshot = new ImageView(this);
                snapshot.setScaleType(ImageView.ScaleType.FIT_XY);
                snapshot.setImageBitmap(bmp);
                snapshot.setScaleX(0.94f);
                snapshot.setScaleY(0.94f);
                snapshot.setAlpha(0.85f);
                snapshot.setClickable(true);
                ((ViewGroup) rootParent).addView(snapshot, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                root.setVisibility(View.INVISIBLE);
                pausedSnapshotView = snapshot;
                pausedSnapshotBitmap = bmp;
                pausedSnapshotShowing = true;
            }
        } catch (Throwable ignored) {
        }
        if (shouldThrottleBackground()) return;
        final File file = new File(DataStore.root(this), HOME_SNAPSHOT_FILE);
        final File tmp = new File(file.getAbsolutePath() + ".tmp");
        new Thread(() -> {
            boolean ok = false;
            try {
                DataStore.ensure(file.getParentFile());
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    ok = bmp.compress(Bitmap.CompressFormat.PNG, 90, out);
                    out.flush();
                }
                if (ok) {
                    if (file.exists()) file.delete();
                    ok = tmp.renameTo(file);
                    if (ok) {
                        DataStore.writeText(new File(file.getAbsolutePath() + ".page"),
                                String.valueOf(snapshotPage));
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (!ok) tmp.delete();
            }
        }, "launcher4-home-snapshot").start();
    }

    /** Runs an action after the given view has actually been drawn once. */
    private void afterNextDraw(final View view, final Runnable action) {
        if (view == null) {
            action.run();
            return;
        }
        final boolean[] done = new boolean[1];
        final ViewTreeObserver.OnDrawListener listener = new ViewTreeObserver.OnDrawListener() {
            @Override
            public void onDraw() {
                if (done[0]) return;
                done[0] = true;
                view.post(() -> {
                    try {
                        ViewTreeObserver vto = view.getViewTreeObserver();
                        if (vto.isAlive()) vto.removeOnDrawListener(this);
                    } catch (Throwable ignored) {
                    }
                    action.run();
                });
            }
        };
        view.getViewTreeObserver().addOnDrawListener(listener);
        view.postDelayed(() -> {
            if (done[0]) return;
            done[0] = true;
            try {
                ViewTreeObserver vto = view.getViewTreeObserver();
                if (vto.isAlive()) vto.removeOnDrawListener(listener);
            } catch (Throwable ignored) {
            }
            action.run();
        }, 600L);
    }

    private void animateSnapshotIn(final ImageView snapshot, final Runnable after) {
        if (snapshot == null) {
            after.run();
            return;
        }
        snapshot.animate().cancel();
        snapshot.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(180L)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .withEndAction(after)
                .start();
    }

    private boolean shouldThrottleBackground() {
        if (config != null && config.powerSave) return true;
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && pm.isPowerSaveMode()) return true;
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am == null) return false;
            if (am.isLowRamDevice()) return true;
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            return info.lowMemory;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void restoreHomeAfterPausedSnapshot() {
        pausedSnapshotRestoreScheduled = false;
        if (isFinishing() || !pausedSnapshotShowing) return;
        if (homePaused) return;
        pausedSnapshotShowing = false;
        ImageView snapshot = pausedSnapshotView;
        pausedSnapshotView = null;
        pausedSnapshotBitmap = null;
        boolean restored = false;
        if (root != null) {
            try {
                ViewParent parent = root.getParent();
                if (parent instanceof ViewGroup) {
                    if (snapshot != null) ((ViewGroup) parent).removeView(snapshot);
                    root.setVisibility(View.VISIBLE);
                    getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                    restored = true;
                }
            } catch (Throwable ignored) {
            }
        }
        if (snapshot != null) snapshot.setImageDrawable(null);
        if (!restored) {
            recreate();
            return;
        }
        if (homeInitialized && !homePaused) doResumeWork();
    }

    private Bitmap decodeWallpaper(File file) {
        try {
            BitmapFactory.Options b = new BitmapFactory.Options();
            b.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), b);
            int target = Math.max(getResources().getDisplayMetrics().widthPixels,
                    getResources().getDisplayMetrics().heightPixels);
            int sample = 1;
            int max = Math.max(b.outWidth, b.outHeight);
            while (max / sample > target) sample *= 2;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), o);
        } catch (Throwable e) {
            return null;
        }
    }

    private Boolean systemWallpaperLight() {
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                WallpaperManager wm = WallpaperManager.getInstance(this);
                android.app.WallpaperColors colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                if (colors != null && colors.getPrimaryColor() != null) {
                    return Ui.isLightColor(colors.getPrimaryColor().toArgb());
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private boolean customWallpaperLight() {
        if (customWallpaper == null || customWallpaper.getDrawable() == null) return !palette.dark;
        try {
            View view = customWallpaper;
            if (view.getWidth() <= 0) return !palette.dark;
            int[] pixels = new int[16];
            Bitmap bmp = Bitmap.createScaledBitmap(((android.graphics.drawable.BitmapDrawable)
                    customWallpaper.getDrawable()).getBitmap(), 4, 4, true);
            bmp.getPixels(pixels, 0, 4, 0, 0, 4, 4);
            int r = 0, g = 0, b = 0;
            for (int p : pixels) {
                r += Color.red(p); g += Color.green(p); b += Color.blue(p);
            }
            return Ui.isLightColor(Color.rgb(r / 16, g / 16, b / 16));
        } catch (Throwable e) {
            return !palette.dark;
        }
    }

    private void updateBarAppearance() {
        if (palette == null) return;
        if (drawerOpen) {
            Ui.setBarIcons(getWindow(), !palette.dark);
            return;
        }
        boolean light = !palette.dark;
        try {
            if ("custom".equals(config.wallpaperMode)) light = customWallpaperLight();
            else {
                Boolean sys = systemWallpaperLight();
                if (sys != null) light = sys;
            }
        } catch (Throwable ignored) {
        }
        Ui.setBarIcons(getWindow(), light);
    }

    private void handleAppsDirty() {
        if (drawerOpen) {
            desktopDirty = true;
            AppRepository.get().invalidate();
            IconLoader.clearCache();
            refreshDrawerApps();
            rebuildDock();
            return;
        }
        AppRepository.get().invalidate();
        AppRepository.get().refresh(this);
        IconLoader.clearCache();
        appsDirty = false;
        if (normalizeSingleAppFolders()) {
            config.save(this);
            appliedRevision = config.revision;
            appliedSaveToken = Config.saveToken();
        }
        if (isSingleMode()) {
            ModeManager.ensureSingleLayer(this, config);
            appliedRevision = config.revision;
            appliedSaveToken = Config.saveToken();
        }
        loadDesktopItems();
        rebuildDock();
        refreshDrawerApps();
        updateDate();
    }

    private void setEditMode(boolean enabled) {
        editMode = enabled;
        if (workspace != null) workspace.setEditMode(enabled);
        if (doneButton != null) doneButton.setVisibility(enabled ? View.VISIBLE : View.GONE);
        if (enabled && drawerOpen) closeDrawerImmediate();
    }

    private void requestDefaultHome() {
        HomeRole.request(this);
    }

    // ---- DesktopView.Host ----

    @Override
    public void onItemMenu(Config.Item item, View anchor) {
        showItemMenu(item, anchor);
    }

    @Override
    public void onDesktopMenu() {
        final List<String> labels = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        labels.add(editMode ? "完成编辑" : "编辑桌面");
        actions.add(() -> setEditMode(!editMode));
        labels.add("新建文件夹");
        actions.add(this::newEmptyFolder);
        labels.add("添加文件到桌面…");
        actions.add(this::startAddFile);
        labels.add("添加文件夹到桌面…");
        actions.add(this::startAddFolder);
        labels.add("添加系统分身应用…");
        actions.add(() -> startActivity(new Intent(this, CloneAppsActivity.class)));
        if (Build.VERSION.SDK_INT >= 34) {
            labels.add("Shizuku 浏览 Android/data…");
            actions.add(() -> {
                Intent intent = new Intent(this, ShizukuFilesActivity.class);
                intent.putExtra(ShizukuFilesActivity.EXTRA_PAGE,
                        workspace == null ? 0 : workspace.getCurrentPage());
                startActivity(intent);
            });
        }
        labels.add("添加应用小组件");
        actions.add(() -> startActivityForResult(new Intent(this, WidgetPickerActivity.class), REQ_WIDGET_PICK));
        labels.add("添加自制小组件");
        actions.add(() -> startActivity(new Intent(this, WidgetWorkshopActivity.class)));
        labels.add("更换壁纸");
        actions.add(this::showWallpaperQuickMenu);
        labels.add("插件管理");
        actions.add(() -> startActivity(new Intent(this, PluginActivity.class)));
        labels.add("桌面设置");
        actions.add(() -> startActivity(new Intent(this, SettingsActivity.class)));
        labels.add("系统设置");
        actions.add(this::openSystemSettingsRespectingStyle);
        if (!Config.isDefaultHome(this)) {
            labels.add("设为默认桌面");
            actions.add(this::requestDefaultHome);
        }
        showLauncherMenu("桌面", null, labels, actions);
    }

    @Override
    public void onDesktopTap(float rawX, float rawY) {
        if (!config.wallpaperTap || !"system".equals(config.wallpaperMode)) return;
        try {
            WallpaperManager wm = WallpaperManager.getInstance(this);
            if (wm.getWallpaperInfo() == null) return; // static wallpaper does not receive taps
            IBinder token = getWindow().getDecorView().getWindowToken();
            if (token != null) {
                wm.sendWallpaperCommand(token, WallpaperManager.COMMAND_TAP,
                        (int) rawX, (int) rawY, 0, null);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onSwipeUp() {
        if (!isSingleMode() && config.swipeUpDrawer) openDrawer(false);
    }

    @Override
    public void onPageChanged(int page, int count) {
        if (!restoringHomePage) {
            getSharedPreferences("launcher4_state", MODE_PRIVATE)
                    .edit().putInt("home_page", page).apply();
        }
        if (pageIndicator == null) return;
        if (count <= 1) {
            pageIndicator.setVisibility(View.GONE);
            return;
        }
        pageIndicator.setVisibility(View.VISIBLE);
        pageIndicator.setPage(page, count);
    }

    @Override
    public void persistConfig() {
        config.save(this);
        appliedRevision = config.revision;
        appliedSaveToken = Config.saveToken();
    }

    @Override
    public boolean onDropIntoFolder(Config.Item source, Config.Item folder) {
        if (source == null || folder == null || !"app".equals(source.type)) return false;
        if (source.userId != 0) return false;
        String key = source.component;
        removeAppFromFolders(key);
        if (!folder.children.contains(key)) folder.children.add(key);
        config.items.remove(source);
        persistConfig();
        recreate();
        return true;
    }

    @Override
    public boolean onDropToDock(Config.Item source, float rawX, float rawY) {
        if (source == null || dock == null || !"app".equals(source.type)) return false;
        if (source.userId != 0) return false;
        int[] loc = new int[2];
        dock.getLocationOnScreen(loc);
        if (rawX < loc[0] || rawX > loc[0] + dock.getWidth()
                || rawY < loc[1] || rawY > loc[1] + dock.getHeight()) return false;
        String key = source.component;
        if (config.dock.contains(key)) {
            config.items.remove(source);
            persistConfig();
            recreate();
            AppUtil.toast(this, "已在 Dock");
            return true;
        }
        if (config.dock.size() >= dockAppCapacity()) {
            AppUtil.toast(this, "Dock 已满");
            return false;
        }
        config.dock.add(key);
        config.items.remove(source);
        persistConfig();
        recreate();
        AppUtil.toast(this, "已移到 Dock");
        return true;
    }

    @Override
    public boolean onDropMergeApps(Config.Item source, Config.Item target) {
        if (source == null || target == null) return false;
        if (!"app".equals(source.type) || !"app".equals(target.type)) return false;
        if (source.userId != 0 || target.userId != 0) return false;
        if (source.component.equals(target.component)) return false;
        String sourceKey = source.component;
        String targetKey = target.component;
        removeAppFromFolders(sourceKey);
        removeAppFromFolders(targetKey);
        Config.Item folder = makeFolder(nextFolderName(), null, target);
        folder.children.clear();
        folder.children.add(targetKey);
        folder.children.add(sourceKey);
        config.items.remove(source);
        config.items.remove(target);
        config.items.add(folder);
        persistConfig();
        recreate();
        return true;
    }

    // ---- FrameHost ----

    @Override
    public void onRemoveItem(Config.Item item) {
        removeItem(item);
    }

    @Override
    public void onResizeItem(Config.Item item, int widthDp, int heightDp) {
        if (workspace == null) return;
        workspace.resizeItem(item, widthDp, heightDp);
        if ("widget".equals(item.type)) {
            View view = workspace.getViewFor(item);
            if (view instanceof WidgetFrame) {
                ((WidgetFrame) view).updateWidgetSize(item.w, item.h);
            }
        }
    }

    @Override
    public void onMenuForItem(Config.Item item, View anchor) {
        showItemMenu(item, anchor);
    }

    @Override
    public void onOpenFolder(Config.Item item) {
        showFolderPopup(item);
    }

    @Override
    public void onOpenFolderApp(Config.Item folder, ComponentName component) {
        AppInfo app = AppRepository.get().find(this, component);
        if (app != null) launchApp(app);
        else AppUtil.openComponent(this, component);
    }

    private void removeItem(Config.Item item) {
        if (item == null) return;
        if ("widget".equals(item.type) && item.appWidgetId >= 0 && widgetHost != null) {
            try { widgetHost.deleteAppWidgetId(item.appWidgetId); } catch (Throwable ignored) {}
        }
        View view = workspace == null ? null : workspace.getViewFor(item);
        destroyItemView(view);
        if (workspace != null) workspace.removeItemView(item);
        config.items.remove(item);
        persistConfig();
    }

    private void destroyItemView(View view) {
        if (view instanceof WebWidgetFrame) {
            ((WebWidgetFrame) view).destroyWebView();
        }
    }

    private void showItemMenu(Config.Item item, View anchor) {
        if (item == null) return;
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if ("app".equals(item.type)) {
            final AppInfo app = appInfoForItem(item);
            String title = app == null ? "应用" : app.label;
            if (app == null) {
                labels.add("打开应用");
                actions.add(() -> AppUtil.openComponent(this,
                        ComponentName.unflattenFromString(item.component)));
                labels.add("从桌面移除");
                actions.add(() -> removeItem(item));
                showLauncherMenu(title, null, labels, actions);
                return;
            }
            showAppBubble(app, item, null, BUBBLE_HOME, anchor);
            return;
        }
        if ("file".equals(item.type)) {
            labels.add(item.fileIsDirectory ? "打开文件夹" : "打开文件");
            actions.add(() -> openFileItem(item));
            if (!item.fileIsDirectory) {
                labels.add("设置默认打开方式…");
                actions.add(() -> showOpenWith(item, true, false));
            }
            labels.add("用 MT管理器 / 文件定位");
            actions.add(() -> locateFile(item));
            labels.add("属性");
            actions.add(() -> showFileInfo(item));
            labels.add("从桌面移除");
            actions.add(() -> removeItem(item));
            showLauncherMenu(item.fileName, null, labels, actions);
            return;
        }
        if ("folder".equals(item.type)) {
            if (isLargeFolder(item)) {
                showFolderPopup(item);
                return;
            }
            labels.add("打开文件夹");
            actions.add(() -> showFolderPopup(item));
            labels.add("文件夹设置");
            actions.add(() -> showFolderSettings(item));
            labels.add("重命名");
            actions.add(() -> showRenameFolder(item));
            labels.add("从桌面移除");
            actions.add(() -> removeItem(item));
            showLauncherMenu(item.folderName, null, labels, actions);
            return;
        }
        if ("widget".equals(item.type)) {
            labels.add("移除小组件");
            actions.add(() -> removeItem(item));
            labels.add("进入桌面编辑");
            actions.add(() -> setEditMode(true));
            showLauncherMenu("小组件", null, labels, actions);
            return;
        }
        if ("webwidget".equals(item.type)) {
            PluginInfo plugin = PluginManager.find(this, item.pluginId);
            if (plugin != null && plugin.panel) {
                labels.add("打开面板");
                actions.add(() -> openPluginPanel(plugin, null));
            }
            labels.add("刷新");
            actions.add(() -> {
                View v = workspace.getViewFor(item);
                if (v instanceof WebWidgetFrame) {
                    WebView web = ((WebWidgetFrame) v).getWebView();
                    if (web != null) web.reload();
                }
            });
            if (plugin != null && plugin.isWidgetKind()) {
                labels.add("编辑小组件");
                actions.add(() -> {
                    Intent intent = new Intent(this, WidgetEditorActivity.class);
                    intent.putExtra(WidgetEditorActivity.EXTRA_PLUGIN_ID, item.pluginId);
                    intent.putExtra(WidgetEditorActivity.EXTRA_WIDGET_ID, item.widgetId);
                    startActivity(intent);
                });
            }
            labels.add("移除小组件");
            actions.add(() -> removeItem(item));
            showLauncherMenu(plugin == null ? "自制小组件" : plugin.name, null, labels, actions);
        }
    }

    private static final String[] DANGEROUS_SHORTCUT_WORDS = {
            "删除", "移除", "卸载", "清空", "清除", "重置", "格式化", "擦除",
            "恢复出厂", "注销", "退出登录", "退出账号", "强制停止", "结束运行", "停止应用",
            "delete", "uninstall", "remove", "clear data", "wipe", "reset", "erase", "format",
            "log out", "logout", "sign out"
    };

    private int menuRowIcon(String label) {
        if (label == null) return R.drawable.ic_chevron_right;
        if (label.contains("卸载")) return R.drawable.ic_delete;
        if (label.contains("文件夹设置")) return R.drawable.ic_settings;
        if (label.contains("重命名") || label.contains("编辑")) return R.drawable.ic_edit;
        if (label.contains("更换图标")) return R.drawable.ic_palette;
        if (label.contains("固定到 Dock")) return R.drawable.ic_pin;
        if (label.contains("文件夹")) return R.drawable.ic_folder;
        if (label.contains("文件")) return R.drawable.ic_file;
        if (label.contains("应用信息") || label.contains("属性")) return R.drawable.ic_info;
        if (label.contains("移除") || label.startsWith("关闭")) return R.drawable.ic_close;
        if (label.contains("刷新") || label.contains("排序")
                || label.contains("名称") || label.contains("安装日期")) return R.drawable.ic_sort;
        if (label.contains("壁纸")) return R.drawable.ic_palette;
        if (label.contains("小组件")) return R.drawable.ic_apps;
        if (label.contains("插件") || label.contains("面板")) return R.drawable.ic_apps;
        if (label.contains("设置")) return R.drawable.ic_settings;
        if (label.contains("移到桌面")) return R.drawable.ic_add;
        if (label.contains("添加") || label.contains("新建")) return R.drawable.ic_add;
        if (label.contains("设置默认打开方式")) return R.drawable.ic_settings;
        if (label.contains("定位")) return R.drawable.ic_folder;
        if (label.contains("打开面板")) return R.drawable.ic_apps;
        if (label.contains("打开")) return R.drawable.ic_chevron_right;
        return R.drawable.ic_chevron_right;
    }

    private boolean isDestructiveMenuLabel(String label) {
        if (label == null) return false;
        String l = label.toLowerCase(Locale.ROOT);
        return l.contains("卸载") || l.contains("删除") || l.contains("清空")
                || l.contains("重置") || l.contains("uninstall") || l.contains("delete");
    }

    private int navigationBarBottomInsetPx() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                return getWindowManager().getCurrentWindowMetrics().getWindowInsets()
                        .getInsets(WindowInsets.Type.navigationBars()).bottom;
            }
            int id = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
            return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
        } catch (Throwable e) {
            return 0;
        }
    }

    private void dismissAppBubble() {
        final PopupWindow popup = appBubble;
        appBubble = null;
        if (popup != null) {
            try { popup.dismiss(); } catch (Throwable ignored) {}
        }
    }

    private void shareApp(AppInfo app) {
        if (app == null) return;
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, app.label);
            send.putExtra(Intent.EXTRA_TEXT, app.label + "\n" + app.packageName);
            Intent chooser = Intent.createChooser(send, "分享应用");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(chooser);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法分享应用");
        }
    }

    private void addShortcutRows(List<BubbleRow> rows, final ComponentName cn,
                                 List<ShortcutInfo> shortcuts, final View anchor) {
        if (rows == null || cn == null || shortcuts == null || shortcuts.isEmpty()) return;
        LauncherApps la = null;
        try { la = getSystemService(LauncherApps.class); } catch (Throwable ignored) {}
        int density = getResources().getDisplayMetrics().densityDpi;
        for (final ShortcutInfo sc : shortcuts) {
            Drawable icon = null;
            if (la != null) {
                try {
                    icon = la.getShortcutBadgedIconDrawable(sc, density);
                } catch (Throwable ignored) {}
            }
            rows.add(new BubbleRow(shortcutLabel(sc), 0, icon, false,
                    () -> startShortcut(cn, sc, anchor)));
        }
    }

    private void activateBubble(final PopupWindow popup, final Runnable closeParent,
                                final Runnable action) {
        if (popup != null) {
            if (appBubble == popup) appBubble = null;
            try { popup.dismiss(); } catch (Throwable ignored) {}
        }
        if (closeParent != null) {
            try { closeParent.run(); } catch (Throwable ignored) {}
        }
        if (action != null) {
            if (root != null) root.post(action); else action.run();
        }
    }

    private void showShortcutBubble(String title, final ComponentName cn,
                                    List<ShortcutInfo> shortcuts, final View anchor) {
        List<BubbleRow> rows = new ArrayList<>();
        addShortcutRows(rows, cn, shortcuts, anchor);
        if (rows.isEmpty()) return;
        showBubble(new ArrayList<BubbleQuickAction>(), rows, anchor, null);
    }

    private void showAppBubble(final AppInfo app, final Config.Item item,
                               final Config.Item folder, final int context,
                               final View anchor) {
        if (app == null) return;
        ensureAppIcon(app);
        final ComponentName cn = ComponentName.unflattenFromString(app.key());
        if (cn == null) return;
        final boolean clone = app.userId != 0;
        final Runnable closeParent = context == BUBBLE_FOLDER
                ? () -> dismissFolderDialog() : null;
        final List<BubbleQuickAction> quick = new ArrayList<>();
        final List<BubbleRow> rows = new ArrayList<>();

        quick.add(new BubbleQuickAction("应用详情", R.drawable.ic_info, false,
                () -> openAppInfo(cn)));
        quick.add(new BubbleQuickAction("分享", R.drawable.ic_share, false,
                () -> shareApp(app)));
        quick.add(new BubbleQuickAction("编辑", R.drawable.ic_edit, false,
                () -> openIconEdit(app.key())));
        if (context == BUBBLE_HOME) {
            quick.add(new BubbleQuickAction("移除", R.drawable.ic_close, false,
                    () -> { if (item != null) removeItem(item); }));
        } else if (context == BUBBLE_DOCK) {
            quick.add(new BubbleQuickAction("移出", R.drawable.ic_close, false, () -> {
                config.dock.remove(app.key());
                persistConfig();
                rebuildDock();
            }));
        } else if (context == BUBBLE_DRAWER) {
            quick.add(new BubbleQuickAction("添加", R.drawable.ic_add, false,
                    () -> addAppToDesktop(app)));
        } else if (context == BUBBLE_FOLDER) {
            quick.add(new BubbleQuickAction("移出", R.drawable.ic_close, false,
                    () -> moveAppOutOfFolder(folder, app, true)));
        }
        quick.add(new BubbleQuickAction("卸载", R.drawable.ic_delete, true,
                () -> uninstallApp(app)));

        final List<ShortcutInfo> shortcuts = clone || context == BUBBLE_FOLDER
                ? new ArrayList<>() : querySafeShortcuts(cn);
        final boolean keep = !clone && context != BUBBLE_FOLDER
                && config.keepThirdPartyMenu(app.packageName, app.label);
        if (keep) {
            addShortcutRows(rows, cn, shortcuts, anchor);
        }
        rows.add(new BubbleRow("打开应用", 0, app.icon, false, () -> launchApp(app)));
        rows.add(new BubbleRow("更改图标", R.drawable.ic_palette, null, false,
                () -> openIconEdit(app.key())));
        if (!keep && !shortcuts.isEmpty() && context != BUBBLE_FOLDER) {
            rows.add(new BubbleRow("展开第三方选单", R.drawable.ic_chevron_right, null, false,
                    () -> showShortcutBubble(app.label + " · 第三方选单", cn, shortcuts, anchor)));
        }
        if (!clone && context == BUBBLE_HOME) {
            if (!config.dock.contains(app.key())) {
                rows.add(new BubbleRow("固定到 Dock", R.drawable.ic_pin, null, false,
                        () -> addToDock(cn)));
            }
            rows.add(new BubbleRow("移动到文件夹…", R.drawable.ic_folder, null, false,
                    () -> showFolderPicker(cn, item)));
        } else if (!clone && context == BUBBLE_DRAWER) {
            rows.add(new BubbleRow("放入文件夹…", R.drawable.ic_folder, null, false,
                    () -> showFolderPicker(cn, null)));
            if (!config.dock.contains(app.key())) {
                rows.add(new BubbleRow("固定到 Dock", R.drawable.ic_pin, null, false,
                        () -> addToDock(cn)));
            }
        } else if (!clone && context == BUBBLE_FOLDER) {
            rows.add(new BubbleRow("仅移出文件夹", R.drawable.ic_close, null, false,
                    () -> moveAppOutOfFolder(folder, app, false)));
        }
        showBubble(quick, rows, anchor, closeParent);
    }

    private void showBubble(final List<BubbleQuickAction> quickActions,
                            final List<BubbleRow> rows,
                            final View anchor, final Runnable closeParent) {
        boolean hasQuick = quickActions != null && !quickActions.isEmpty();
        boolean hasRows = rows != null && !rows.isEmpty();
        if (!hasQuick && !hasRows) return;
        dismissAppBubble();

        final DisplayMetrics dm = getResources().getDisplayMetrics();
        final int screenW = dm.widthPixels;
        final int screenH = dm.heightPixels;
        final int bubbleW = Math.max(Ui.dp(this, 160),
                Math.min(Ui.dp(this, 360), screenW - Ui.dp(this, 16)));
        final int gap = Ui.dp(this, 10);
        final int edge = Ui.dp(this, 8);
        final int navBottom = navigationBarBottomInsetPx();
        final int rippleColor = Color.argb(0x33, Color.red(palette.onSurface),
                Color.green(palette.onSurface), Color.blue(palette.onSurface));
        final int rowHeight = Ui.dp(this, 50);
        final int maxListH = Ui.dp(this, 252);

        final PopupWindow popup = new PopupWindow(this);
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.shape(palette.surface, Ui.dp(this, 22)));
        card.setClipToOutline(true);
        card.setElevation(Ui.dp(this, 12));

        if (hasQuick) {
            LinearLayout quickRow = new LinearLayout(this);
            quickRow.setOrientation(LinearLayout.HORIZONTAL);
            quickRow.setPadding(Ui.dp(this, 4), Ui.dp(this, 6),
                    Ui.dp(this, 4), Ui.dp(this, 4));
            for (final BubbleQuickAction action : quickActions) {
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setClickable(true);
                cell.setFocusable(true);
                cell.setContentDescription(action.label);
                cell.setPadding(Ui.dp(this, 2), Ui.dp(this, 3),
                        Ui.dp(this, 2), Ui.dp(this, 3));
                cell.setBackground(Ui.clickableTransparent(this, Ui.dp(this, 14), rippleColor));
                ImageView icon = new ImageView(this);
                icon.setImageResource(action.iconRes);
                icon.setColorFilter(action.destructive ? palette.error : palette.onSurface);
                int is = Ui.dp(this, 23);
                cell.addView(icon, new LinearLayout.LayoutParams(is, is));
                TextView tv = text(action.label, 11,
                        action.destructive ? palette.error : palette.onSurface);
                tv.setSingleLine(true);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tv.setGravity(Gravity.CENTER_HORIZONTAL);
                tv.setPadding(0, Ui.dp(this, 4), 0, 0);
                cell.addView(tv, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                cell.setOnClickListener(v -> activateBubble(popup, closeParent, action.action));
                quickRow.addView(cell, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            card.addView(quickRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        ScrollView scroll = null;
        int listH = 0;
        if (hasRows) {
            if (hasQuick) {
                View divider = new View(this);
                divider.setBackgroundColor(palette.surfaceVariant);
                card.addView(divider, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));
            }
            scroll = new ScrollView(this);
            scroll.setFillViewport(false);
            scroll.setClipToPadding(false);
            scroll.setVerticalScrollBarEnabled(true);
            scroll.setScrollbarFadingEnabled(false);
            scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));
            for (final BubbleRow item : rows) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(rowHeight);
                row.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
                row.setClickable(true);
                row.setFocusable(true);
                row.setBackground(Ui.clickableTransparent(this, Ui.dp(this, 12), rippleColor));
                Drawable d = item.icon;
                int iconRes = item.iconRes;
                if (d != null || iconRes != 0) {
                    ImageView icon = new ImageView(this);
                    if (d != null) icon.setImageDrawable(d);
                    else {
                        icon.setImageResource(iconRes);
                        icon.setColorFilter(item.destructive
                                ? palette.error : palette.onSurfaceVariant);
                    }
                    int is = Ui.dp(this, 22);
                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(is, is);
                    ilp.rightMargin = Ui.dp(this, 14);
                    row.addView(icon, ilp);
                }
                TextView tv = text(item.label, 14,
                        item.destructive ? palette.error : palette.onSurface);
                tv.setSingleLine(true);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(tv, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.setOnClickListener(v -> activateBubble(popup, closeParent, item.action));
                list.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            scroll.addView(list, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            int contentH = rows.size() * rowHeight + Ui.dp(this, 10);
            listH = Math.min(contentH, maxListH);
            card.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, listH));
        }

        int[] anchorLoc = null;
        int anchorW = 0;
        int anchorH = 0;
        if (anchor != null) {
            anchorLoc = new int[2];
            anchor.getLocationOnScreen(anchorLoc);
            anchorW = anchor.getWidth();
            anchorH = anchor.getHeight();
        }

        card.measure(View.MeasureSpec.makeMeasureSpec(bubbleW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int measuredH = card.getMeasuredHeight();
        int availableAbove = 0;
        int availableBelow = 0;
        if (anchorLoc != null) {
            availableAbove = anchorLoc[1] - gap - edge;
            availableBelow = screenH - (anchorLoc[1] + anchorH) - gap - navBottom - edge;
            if (scroll != null && measuredH > Math.max(availableAbove, availableBelow)) {
                int available = Math.max(availableAbove, availableBelow);
                int newListH = Math.max(Ui.dp(this, 36), available - (measuredH - listH));
                if (newListH < listH) {
                    listH = newListH;
                    ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                    lp.height = listH;
                    scroll.setLayoutParams(lp);
                    card.measure(View.MeasureSpec.makeMeasureSpec(bubbleW, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    measuredH = card.getMeasuredHeight();
                }
            }
        }

        int x;
        int y;
        if (anchorLoc == null) {
            x = (screenW - bubbleW) / 2;
            y = Math.max(edge, (screenH - measuredH - navBottom) / 2);
        } else {
            boolean above;
            if (measuredH <= availableAbove) above = true;
            else if (measuredH <= availableBelow) above = false;
            else above = availableAbove >= availableBelow;
            x = anchorLoc[0] + (anchorW - bubbleW) / 2;
            y = above ? anchorLoc[1] - gap - measuredH
                    : anchorLoc[1] + anchorH + gap;
        }
        x = Math.max(edge, Math.min(screenW - bubbleW - edge, x));
        y = Math.max(edge, Math.min(Math.max(edge, screenH - navBottom - measuredH - edge), y));

        popup.setWidth(bubbleW);
        popup.setHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
        popup.setFocusable(true);
        popup.setOutsideTouchable(true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setClippingEnabled(false);
        popup.setElevation(Ui.dp(this, 12));
        popup.setContentView(card);
        appBubble = popup;
        popup.setOnDismissListener(() -> {
            if (appBubble == popup) appBubble = null;
        });
        View parent = anchor != null ? anchor : root;
        if (parent == null) return;
        popup.showAtLocation(parent, Gravity.TOP | Gravity.LEFT, x, y);
        card.setAlpha(0f);
        card.setScaleX(0.96f);
        card.setScaleY(0.96f);
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void dismissLauncherMenu(final Dialog dialog, final View sheet,
                                     final View overlay, final Runnable after) {
        if (dialog == null || sheet == null) return;
        if ("launcher-menu-closing".equals(sheet.getTag())) return;
        sheet.setTag("launcher-menu-closing");
        sheet.animate().translationY(Ui.dp(this, 80)).alpha(0f).setDuration(170)
                .withEndAction(() -> {
                    try { dialog.dismiss(); } catch (Throwable ignored) {}
                    if (after != null) after.run();
                }).start();
        if (overlay != null) overlay.animate().alpha(0f).setDuration(170).start();
    }

    private void showLauncherMenu(String title, Drawable headerIcon,
                                  final List<String> labels, final List<Runnable> actions) {
        if (labels == null || actions == null || labels.isEmpty() || actions.isEmpty()) return;
        final Dialog dialog = new Dialog(this, R.style.GlassDialogTheme);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);

        final FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(palette.dark ? 0x66000000 : 0x40000000);

        final LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setClickable(true);
        sheet.setBackground(Ui.shape(palette.surface, Ui.dp(this, 28)));
        sheet.setElevation(Ui.dp(this, 12));

        FrameLayout handleWrap = new FrameLayout(this);
        View handle = new View(this);
        handle.setBackground(Ui.shape(palette.outline, Ui.dp(this, 2)));
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                Ui.dp(this, 36), Ui.dp(this, 4));
        hlp.gravity = Gravity.CENTER;
        handleWrap.addView(handle, hlp);
        sheet.addView(handleWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 20)));

        if ((title != null && !title.isEmpty()) || headerIcon != null) {
            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(Ui.dp(this, 20), Ui.dp(this, 2),
                    Ui.dp(this, 20), Ui.dp(this, 10));
            if (headerIcon != null) {
                ImageView icon = new ImageView(this);
                icon.setImageDrawable(headerIcon);
                int sz = Ui.dp(this, 36);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(sz, sz);
                ilp.rightMargin = Ui.dp(this, 12);
                header.addView(icon, ilp);
            }
            TextView titleView = text(title == null ? "" : title, 17, palette.onSurface);
            titleView.setTypeface(typeface, android.graphics.Typeface.BOLD);
            titleView.setSingleLine(true);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            header.addView(titleView, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sheet.addView(header, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            View divider = new View(this);
            divider.setBackgroundColor(palette.surfaceVariant);
            sheet.addView(divider, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        final LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 6));

        final DisplayMetrics dm = getResources().getDisplayMetrics();
        final int rowHeight = Ui.dp(this, 54);
        final int navBottom = navigationBarBottomInsetPx();
        final int maxListHeight = Math.max(Ui.dp(this, 80),
                dm.heightPixels - Ui.dp(this, 150) - navBottom);
        final int listContentHeight = labels.size() * rowHeight + Ui.dp(this, 10);
        final int listHeight = Math.min(listContentHeight, maxListHeight);
        final int rippleColor = Color.argb(0x33, Color.red(palette.onSurface),
                Color.green(palette.onSurface), Color.blue(palette.onSurface));

        for (int i = 0; i < labels.size(); i++) {
            final String label = labels.get(i);
            final boolean destructive = isDestructiveMenuLabel(label);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(rowHeight);
            row.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(Ui.clickableTransparent(this, Ui.dp(this, 16), rippleColor));
            ImageView icon = new ImageView(this);
            icon.setImageResource(menuRowIcon(label));
            icon.setColorFilter(destructive ? palette.error : palette.onSurfaceVariant);
            int iconSize = Ui.dp(this, 22);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(iconSize, iconSize);
            ilp.rightMargin = Ui.dp(this, 14);
            row.addView(icon, ilp);
            TextView tv = text(label, 15, destructive ? palette.error : palette.onSurface);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(tv, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final Runnable action = i < actions.size() ? actions.get(i) : null;
            row.setOnClickListener(v -> dismissLauncherMenu(dialog, sheet, overlay, action));
            rows.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        scroll.addView(rows);
        scroll.setVerticalScrollBarEnabled(listContentHeight > maxListHeight);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, listHeight));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                Math.min(dm.widthPixels - Ui.dp(this, 24), Ui.dp(this, 480)),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = navBottom + Ui.dp(this, 12);
        overlay.addView(sheet, lp);
        sheet.setTranslationY(Ui.dp(this, 80));
        sheet.setAlpha(0f);
        overlay.setAlpha(0f);
        overlay.setOnClickListener(v -> dismissLauncherMenu(dialog, sheet, overlay, null));

        dialog.setContentView(overlay);
        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    dismissLauncherMenu(dialog, sheet, overlay, null);
                }
                return true;
            }
            return false;
        });
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
            if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false);
        }
        dialog.setOnShowListener(d -> {
            overlay.animate().alpha(1f).setDuration(180).start();
            sheet.animate().translationY(0f).alpha(1f).setDuration(220)
                    .setInterpolator(new DecelerateInterpolator(1.6f)).start();
        });
        dialog.show();
    }

    private android.graphics.drawable.Drawable itemSelector() {
        android.graphics.drawable.StateListDrawable d =
                new android.graphics.drawable.StateListDrawable();
        int c = Color.argb(0x26, Color.red(palette.primary), Color.green(palette.primary),
                Color.blue(palette.primary));
        android.graphics.drawable.Drawable highlight = Ui.shape(c, Ui.dp(this, 20));
        d.addState(new int[]{android.R.attr.state_pressed}, highlight);
        d.addState(new int[]{android.R.attr.state_selected}, highlight);
        d.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return d;
    }

    private int dialogTheme() {
        return palette.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

    private void removeHomeAppItem(String componentKey) {
        for (int i = config.items.size() - 1; i >= 0; i--) {
            Config.Item item = config.items.get(i);
            if ("app".equals(item.type) && item.userId == 0
                    && componentKey.equals(item.component)) {
                config.items.remove(i);
                if (workspace != null) workspace.removeItemView(item);
            }
        }
    }

    /** Replaces normal one-app folders with their app at the folder's old position. */
    private boolean normalizeSingleAppFolders() {
        if (config.allowSingleAppFolder) return false;
        boolean changed = false;
        for (int i = config.items.size() - 1; i >= 0; i--) {
            Config.Item folder = config.items.get(i);
            if (folder == null || !"folder".equals(folder.type)) continue;
            String type = folder.folderType == null ? "auto" : folder.folderType;
            if ("large".equals(type) || "custom".equals(type)) continue;
            if (folder.children.size() != 1) continue;
            String key = folder.children.get(0);
            ComponentName cn = ComponentName.unflattenFromString(key);
            if (cn == null) continue;
            AppInfo app = AppRepository.get().find(this, cn);
            if (app == null) continue;
            Config.Item existing = config.findAppItem(key);
            config.items.remove(i);
            if (existing != null) {
                existing.page = folder.page;
                existing.x = folder.x;
                existing.y = folder.y;
            } else {
                Config.Item item = new Config.Item();
                item.type = "app";
                item.component = key;
                item.page = folder.page;
                item.x = folder.x;
                item.y = folder.y;
                config.items.add(item);
            }
            changed = true;
        }
        return changed;
    }

    private void removeAppFromFolders(String componentKey) {
        for (Config.Item item : config.items) {
            if ("folder".equals(item.type)) {
                item.children.remove(componentKey);
            }
        }
    }

    private void showFolderPopup(final Config.Item folder) {
        if (folder == null) return;
        if (folderDialog != null) {
            try { folderDialog.dismiss(); } catch (Throwable ignored) {}
            folderDialog = null;
        }
        final List<AppInfo> apps = folderApps(folder);

        // AOSP 17 device profiles use these folder grids:
        //   3x home -> 3x2, 4x -> 4x3, 5x -> 4x4, 6x/tablet -> 3x3.
        // A custom folder keeps its explicitly configured internal grid.
        int homeColumns = config.homeColumns > 0 ? config.homeColumns
                : Device.homeColumns(this);
        int defaultColumns;
        int defaultRows;
        if (homeColumns >= 6) {
            defaultColumns = 3;
            defaultRows = 3;
        } else if (homeColumns == 5) {
            defaultColumns = 4;
            defaultRows = 4;
        } else if (homeColumns == 4) {
            defaultColumns = 4;
            defaultRows = 3;
        } else {
            defaultColumns = 3;
            defaultRows = 2;
        }
        int columns = defaultColumns;
        int rows = defaultRows;
        if (folder.folderColumns > 0) columns = Math.max(1, Math.min(5, folder.folderColumns));
        if (folder.folderRows > 0) rows = Math.max(1, Math.min(5, folder.folderRows));
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int padding = Ui.dp(this, 18);
        int spacing = Ui.dp(this, 4);
        int maxCardW = Math.min(screenW - Ui.dp(this, 32), Ui.dp(this, 440));
        int cell = Math.max(Ui.dp(this, 42),
                Math.min(Ui.dp(this, 80),
                        (maxCardW - 2 * padding - spacing * (columns - 1)) / columns));
        int cardW = columns * cell + spacing * (columns - 1) + 2 * padding;
        int iconSize = Math.min(Ui.dp(this, 56), cell - Ui.dp(this, 6));
        float labelSp = 11.5f;
        int labelH = Math.round(Ui.sp(this, labelSp) * 1.3f);
        int rowH = iconSize + labelH + Ui.dp(this, 6);
        int vSpacing = Ui.dp(this, 6);
        int gridH = rows * rowH + Math.max(0, rows - 1) * vSpacing;

        final Dialog dialog = new Dialog(this, R.style.GlassDialogTheme);
        folderDialog = dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);

        FrameLayout overlay = new FrameLayout(this);
        int scrim = palette.dark ? 0x77000000 : 0x4D000000;
        overlay.setBackgroundColor(scrim);
        overlay.setOnClickListener(v -> dialog.dismiss());

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setClickable(true);

        // Floating header: the folder name is clickable to rename, and the
        // settings button opens folder settings. This is deliberately above the
        // panel (unlike the AOSP footer) so it stays visible over the blur.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClickable(true);

        TextView title = text(folder.folderName == null || folder.folderName.isEmpty()
                ? "文件夹" : folder.folderName, 20, 0xFFFFFFFF);
        title.setTypeface(typeface, android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setShadowLayer(Ui.dp(this, 3), 0, Ui.dp(this, 1), 0xCC000000);
        title.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
        title.setClickable(true);
        title.setOnClickListener(v -> {
            dialog.dismiss();
            showRenameFolder(folder);
        });
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout settingsButton = new LinearLayout(this);
        settingsButton.setOrientation(LinearLayout.HORIZONTAL);
        settingsButton.setGravity(Gravity.CENTER_VERTICAL);
        settingsButton.setPadding(Ui.dp(this, 10), Ui.dp(this, 6),
                Ui.dp(this, 10), Ui.dp(this, 6));
        settingsButton.setBackground(Ui.clickable(this, 0x33000000, Ui.dp(this, 999), 0x33FFFFFF));
        ImageView gear = new ImageView(this);
        gear.setImageResource(R.drawable.ic_settings);
        gear.setColorFilter(0xFFFFFFFF);
        int gearSize = Ui.dp(this, 20);
        settingsButton.addView(gear, new LinearLayout.LayoutParams(gearSize, gearSize));
        TextView settingsLabel = text("设置", 14, 0xFFFFFFFF);
        settingsLabel.setPadding(Ui.dp(this, 6), 0, 0, 0);
        settingsButton.addView(settingsLabel);
        settingsButton.setOnClickListener(v -> {
            dialog.dismiss();
            showFolderSettings(folder);
        });
        header.addView(settingsButton);
        container.addView(header, new LinearLayout.LayoutParams(
                cardW, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) header.getLayoutParams()).bottomMargin = Ui.dp(this, 10);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setPadding(padding, padding, padding, padding);
        // The panel is intentionally a little more transparent than v0.6.
        int cardColor = palette.dark ? 0xB8202024 : 0xBFFFFFFF;
        int borderColor = palette.dark ? 0x33FFFFFF : 0xAAFFFFFF;
        card.setBackground(Ui.shapeStroke(cardColor, Ui.dp(this, 32), Ui.dp(this, 1), borderColor));

        if (apps.isEmpty()) {
            TextView empty = text("空文件夹\n长按桌面上的文件夹可以设置类型或重命名", 13,
                    palette.onSurfaceVariant);
            empty.setGravity(Gravity.CENTER);
            card.addView(empty, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, gridH));
        } else {
            final AppAdapter adapter = new AppAdapter();
            adapter.setMetrics(cell, iconSize, labelSp);
            adapter.setApps(apps);
            final GridView grid = new GridView(this);
            grid.setNumColumns(columns);
            grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
            grid.setVerticalSpacing(vSpacing);
            grid.setHorizontalSpacing(spacing);
            grid.setPadding(0, 0, 0, 0);
            grid.setClipToPadding(false);
            grid.setBackgroundColor(Color.TRANSPARENT);
            grid.setSelector(itemSelector());
            grid.setAdapter(adapter);
            grid.setVerticalScrollBarEnabled(apps.size() > columns * rows);
            grid.setOnItemClickListener((parent, view, position, id) -> {
                if (position >= 0 && position < adapter.getCount()) {
                    AppInfo app = adapter.getItem(position);
                    dialog.dismiss();
                    launchApp(app);
                }
            });

            final FolderDragState dragState = new FolderDragState();
            grid.setOnItemLongClickListener((parent, view, position, id) -> {
                if (position < 0 || position >= adapter.getCount()) return false;
                AppInfo app = adapter.getItem(position);
                dragState.app = app;
                dragState.anchor = view;
                dragState.from = position;
                dragState.moved = false;
                int[] loc = new int[2];
                view.getLocationOnScreen(loc);
                dragState.startX = loc[0] + view.getWidth() / 2f;
                dragState.startY = loc[1] + view.getHeight() / 2f;
                ClipData clip = ClipData.newPlainText("folder-app", app.key());
                boolean started = view.startDragAndDrop(clip,
                        new View.DragShadowBuilder(view), null, 0);
                if (!started) {
                    dragState.app = null;
                    showFolderAppMenu(folder, app, view);
                }
                return true;
            });

            final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
            final Handler folderDragHandler = new Handler(Looper.getMainLooper());
            final Runnable[] pendingAutoReturn = new Runnable[1];
            final Runnable autoReturnToDesktop = () -> {
                pendingAutoReturn[0] = null;
                AppInfo app = dragState.app;
                if (app == null || !dragState.outside || !dragState.moved
                        || !dialog.isShowing()) return;
                dragState.app = null;
                dialog.dismiss();
                moveAppOutOfFolder(folder, app, true, dragState.lastRawX, dragState.lastRawY);
            };
            final View.OnDragListener dragListener = (v, event) -> {
                switch (event.getAction()) {
                    case DragEvent.ACTION_DRAG_STARTED:
                        return dragState.app != null;
                    case DragEvent.ACTION_DRAG_LOCATION: {
                        int[] loc = new int[2];
                        v.getLocationOnScreen(loc);
                        float sx = loc[0] + event.getX();
                        float sy = loc[1] + event.getY();
                        float dx = sx - dragState.startX;
                        float dy = sy - dragState.startY;
                        if (dx * dx + dy * dy > touchSlop * touchSlop) dragState.moved = true;
                        dragState.lastRawX = sx;
                        dragState.lastRawY = sy;
                        int[] cardLoc = new int[2];
                        card.getLocationOnScreen(cardLoc);
                        dragState.outside = sx < cardLoc[0]
                                || sx > cardLoc[0] + card.getWidth()
                                || sy < cardLoc[1]
                                || sy > cardLoc[1] + card.getHeight();
                        if (dragState.outside && dragState.moved) {
                            if (pendingAutoReturn[0] == null) {
                                pendingAutoReturn[0] = autoReturnToDesktop;
                                folderDragHandler.postDelayed(autoReturnToDesktop, 500L);
                            }
                        } else if (pendingAutoReturn[0] != null) {
                            folderDragHandler.removeCallbacks(autoReturnToDesktop);
                            pendingAutoReturn[0] = null;
                        }
                        return true;
                    }
                    case DragEvent.ACTION_DROP: {
                        if (pendingAutoReturn[0] != null) {
                            folderDragHandler.removeCallbacks(autoReturnToDesktop);
                            pendingAutoReturn[0] = null;
                        }
                        AppInfo app = dragState.app;
                        if (app == null) return false;
                        int[] loc = new int[2];
                        v.getLocationOnScreen(loc);
                        float sx = loc[0] + event.getX();
                        float sy = loc[1] + event.getY();
                        int[] cardLoc = new int[2];
                        card.getLocationOnScreen(cardLoc);
                        boolean insideCard = sx >= cardLoc[0]
                                && sx <= cardLoc[0] + card.getWidth()
                                && sy >= cardLoc[1]
                                && sy <= cardLoc[1] + card.getHeight();
                        dragState.app = null;
                        if (!dragState.moved) {
                            final View menuAnchor = dragState.anchor;
                            overlay.post(() -> showFolderAppMenu(folder, app, menuAnchor));
                            return true;
                        }
                        if (!insideCard) {
                            dialog.dismiss();
                            moveAppOutOfFolder(folder, app, true, sx, sy);
                            return true;
                        }
                        int[] gridLoc = new int[2];
                        grid.getLocationOnScreen(gridLoc);
                        int gx = Math.round(sx - gridLoc[0]);
                        int gy = Math.round(sy - gridLoc[1]);
                        int target = grid.pointToPosition(gx, gy);
                        reorderFolderApp(folder, adapter, app, dragState.from, target);
                        return true;
                    }
                    case DragEvent.ACTION_DRAG_ENDED:
                        if (pendingAutoReturn[0] != null) {
                            folderDragHandler.removeCallbacks(autoReturnToDesktop);
                            pendingAutoReturn[0] = null;
                        }
                        dragState.app = null;
                        return true;
                    default:
                        return true;
                }
            };
            overlay.setOnDragListener(dragListener);
            card.setOnDragListener(dragListener);
            grid.setOnDragListener(dragListener);
            card.addView(grid, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, gridH));
        }

        container.addView(card, new LinearLayout.LayoutParams(
                cardW, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams containerLp = new FrameLayout.LayoutParams(
                cardW, ViewGroup.LayoutParams.WRAP_CONTENT);
        containerLp.gravity = Gravity.CENTER;
        overlay.addView(container, containerLp);
        dialog.setContentView(overlay);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
            if (Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(false);
            }
        }
        dialog.setOnDismissListener(d -> {
            if (folderDialog == dialog) folderDialog = null;
        });
        container.setAlpha(0f);
        container.setScaleX(0.90f);
        container.setScaleY(0.90f);
        overlay.setAlpha(0f);
        dialog.setOnShowListener(d -> {
            overlay.animate().alpha(1f).setDuration(160).start();
            container.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240)
                    .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            Window w = dialog.getWindow();
            if (w != null && Build.VERSION.SDK_INT >= 31) {
                WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
                if (wm != null && wm.isCrossWindowBlurEnabled()) {
                    w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    w.setBackgroundBlurRadius(Ui.dp(this, 34));
                }
            }
        });
        dialog.show();
    }

    private static class FolderDragState {
        AppInfo app;
        View anchor;
        int from;
        float startX;
        float startY;
        boolean moved;
        boolean outside;
        float lastRawX;
        float lastRawY;
    }

    private void reorderFolderApp(Config.Item folder, AppAdapter adapter, AppInfo app,
                                  int fromVisible, int targetVisible) {
        if (folder == null || adapter == null || app == null) return;
        if (!folder.children.contains(app.key())) return;
        if (targetVisible >= adapter.getCount()) targetVisible = adapter.getCount();
        String targetKey = null;
        if (targetVisible >= 0 && targetVisible < adapter.getCount()) {
            AppInfo target = adapter.getItem(targetVisible);
            if (target != null) targetKey = target.key();
        }
        if (app.key().equals(targetKey)) return;
        folder.children.remove(app.key());
        if (targetKey == null) {
            folder.children.add(app.key());
        } else {
            int index = folder.children.indexOf(targetKey);
            if (index < 0) {
                folder.children.add(app.key());
            } else {
                if (targetVisible > fromVisible) index++;
                folder.children.add(Math.min(index, folder.children.size()), app.key());
            }
        }
        adapter.setApps(folderApps(folder));
        View folderView = workspace == null ? null : workspace.getViewFor(folder);
        if (folderView instanceof FolderFrame) {
            ((FolderFrame) folderView).getContentView().reload();
        }
        persistConfig();
    }

    private void showFolderAppMenu(final Config.Item folder, final AppInfo app,
                                   final View anchor) {
        if (app == null) return;
        showAppBubble(app, null, folder, BUBBLE_FOLDER, anchor);
    }

    private void moveAppOutOfFolder(final Config.Item folder, final AppInfo app,
                                    boolean createDesktopShortcut) {
        moveAppOutOfFolder(folder, app, createDesktopShortcut, Float.NaN, Float.NaN);
    }

    private void moveAppOutOfFolder(final Config.Item folder, final AppInfo app,
                                    boolean createDesktopShortcut, float rawX, float rawY) {
        if (folder == null || app == null) return;
        if (!folder.children.remove(app.key())) return;
        boolean alreadyOnDesktop = config.findAppItem(app.key()) != null;
        boolean added = false;
        if (createDesktopShortcut && !alreadyOnDesktop && workspace != null) {
            Config.Item item = new Config.Item();
            item.type = "app";
            item.component = app.key();
            item.page = workspace.getCurrentPage();
            item.x = -1f;
            item.y = -1f;
            config.items.add(item);
            View view = createItemView(item);
            if (view != null) {
                workspace.addItemView(view, item);
                if (!Float.isNaN(rawX) && !Float.isNaN(rawY)) {
                    workspace.placeNewItemAtDrop(item, rawX, rawY);
                }
                added = true;
            } else {
                config.items.remove(item);
            }
        }
        boolean normalized = normalizeSingleAppFolders();
        View folderView = workspace == null ? null : workspace.getViewFor(folder);
        if (folderView instanceof FolderFrame) {
            ((FolderFrame) folderView).getContentView().reload();
        }
        persistConfig();
        if (createDesktopShortcut) {
            if (added) AppUtil.toast(this, "已移到桌面");
            else if (alreadyOnDesktop) AppUtil.toast(this, "已移出文件夹（桌面已有快捷方式）");
            else AppUtil.toast(this, "已移出文件夹");
        } else {
            AppUtil.toast(this, "已移出文件夹");
        }
        if (normalized) recreate();
    }

    private void dismissFolderDialog() {
        if (folderDialog != null) {
            try { folderDialog.dismiss(); } catch (Throwable ignored) {}
            folderDialog = null;
        }
    }

    private List<AppInfo> folderApps(Config.Item folder) {
        List<AppInfo> result = new ArrayList<>();
        if (folder == null) return result;
        for (String key : folder.children) {
            ComponentName cn = ComponentName.unflattenFromString(key);
            AppInfo app = AppRepository.get().find(this, cn);
            if (app != null) result.add(app);
        }
        return result;
    }

    private boolean isLargeFolder(Config.Item item) {
        if (item == null || !"folder".equals(item.type)) return false;
        if ("large".equals(item.folderType)) return true;
        if ("folder".equals(item.folderType) || "custom".equals(item.folderType)) return false;
        // Legacy "auto" folders: infer from their size.
        if (item.folderColumns > 0 || item.folderRows > 0) return false;
        int cellW = workspace == null ? 0 : workspace.getCellWidthPx();
        int cellH = workspace == null ? 0 : workspace.getCellHeightPx();
        int fw = Ui.dp(this, item.w);
        int fh = Ui.dp(this, item.h);
        return (cellW > 0 && fw > cellW * 1.5f) || (cellH > 0 && fh > cellH * 1.5f);
    }

    private ArrayAdapter<String> paletteSpinnerAdapter(final String[] labels) {
        return new ArrayAdapter<String>(this, 0, labels) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = text(labels[position], 15, palette.onSurface);
                tv.setSingleLine(true);
                tv.setGravity(Gravity.CENTER_VERTICAL);
                tv.setPadding(Ui.dp(LauncherActivity.this, 2), 0,
                        Ui.dp(LauncherActivity.this, 2), 0);
                return tv;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView tv = text(labels[position], 15, palette.onSurface);
                tv.setSingleLine(true);
                tv.setGravity(Gravity.CENTER_VERTICAL);
                tv.setPadding(Ui.dp(LauncherActivity.this, 18), Ui.dp(LauncherActivity.this, 13),
                        Ui.dp(LauncherActivity.this, 18), Ui.dp(LauncherActivity.this, 13));
                tv.setBackgroundColor(palette.surface);
                return tv;
            }
        };
    }

    private void styleSpinner(Spinner spinner) {
        try {
            spinner.setPopupBackgroundDrawable(Ui.shape(palette.surface, Ui.dp(this, 14)));
            spinner.setBackgroundTintList(ColorStateList.valueOf(palette.onSurfaceVariant));
        } catch (Throwable ignored) {
        }
    }

    private void showFolderSettings(Config.Item folder) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 4));

        String currentType = folder.folderType == null ? "auto" : folder.folderType;
        if (currentType.isEmpty() || "auto".equals(currentType)) {
            int cellW = workspace == null ? 0 : workspace.getCellWidthPx();
            int cellH = workspace == null ? 0 : workspace.getCellHeightPx();
            int fw = Ui.dp(this, folder.w);
            int fh = Ui.dp(this, folder.h);
            boolean larger = (cellW > 0 && fw > cellW * 1.5f) || (cellH > 0 && fh > cellH * 1.5f);
            if (folder.folderColumns > 0 || folder.folderRows > 0) currentType = "custom";
            else if (larger) currentType = "large";
            else currentType = "folder";
        }
        final Spinner typeSpinner = new Spinner(this);
        ArrayAdapter<String> typeAdapter = paletteSpinnerAdapter(
                new String[]{"文件夹", "大文件夹", "自定义文件夹"});
        typeSpinner.setAdapter(typeAdapter);
        styleSpinner(typeSpinner);
        typeSpinner.setSelection("folder".equals(currentType) ? 0 : "large".equals(currentType) ? 1 : 2);
        LinearLayout typeRow = new LinearLayout(this);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        typeRow.setGravity(Gravity.CENTER_VERTICAL);
        typeRow.addView(text("文件夹类型", 14, palette.onSurface), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        typeRow.addView(typeSpinner);
        box.addView(typeRow);
        TextView typeHint = text("文件夹：1×1 预览，点击打开弹窗；大文件夹：按外部尺寸自动网格；自定义：可设置内部行列、滚动方式和尺寸。",
                11, palette.onSurfaceVariant);
        typeHint.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        box.addView(typeHint);

        String[] colLabels = {"自动", "1", "2", "3", "4", "5"};
        final Spinner colSpinner = new Spinner(this);
        ArrayAdapter<String> colAdapter = paletteSpinnerAdapter(colLabels);
        colSpinner.setAdapter(colAdapter);
        styleSpinner(colSpinner);
        colSpinner.setSelection(Math.max(0, Math.min(5, folder.folderColumns)));
        LinearLayout colRow = new LinearLayout(this);
        colRow.setOrientation(LinearLayout.HORIZONTAL);
        colRow.setGravity(Gravity.CENTER_VERTICAL);
        colRow.addView(text("内部列数", 14, palette.onSurface), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        colRow.addView(colSpinner);
        box.addView(colRow);

        final Spinner rowSpinner = new Spinner(this);
        ArrayAdapter<String> rowAdapter = paletteSpinnerAdapter(colLabels);
        rowSpinner.setAdapter(rowAdapter);
        styleSpinner(rowSpinner);
        rowSpinner.setSelection(Math.max(0, Math.min(5, folder.folderRows)));
        LinearLayout rowRow = new LinearLayout(this);
        rowRow.setOrientation(LinearLayout.HORIZONTAL);
        rowRow.setGravity(Gravity.CENTER_VERTICAL);
        rowRow.addView(text("内部行数", 14, palette.onSurface), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rowRow.addView(rowSpinner);
        box.addView(rowRow);

        TextView scrollLabel = text("内容滚动方式", 14, palette.onSurface);
        scrollLabel.setPadding(0, Ui.dp(this, 10), 0, 0);
        box.addView(scrollLabel);
        final RadioGroup scrollGroup = new RadioGroup(this);
        scrollGroup.setOrientation(RadioGroup.HORIZONTAL);
        final RadioButton scrollBtn = new RadioButton(this);
        scrollBtn.setText("无级滑动");
        scrollBtn.setTextColor(palette.onSurface);
        scrollBtn.setButtonTintList(ColorStateList.valueOf(palette.primary));
        scrollBtn.setId(View.generateViewId());
        final RadioButton pageBtn = new RadioButton(this);
        pageBtn.setText("翻页");
        pageBtn.setTextColor(palette.onSurface);
        pageBtn.setButtonTintList(ColorStateList.valueOf(palette.primary));
        pageBtn.setId(View.generateViewId());
        scrollGroup.addView(scrollBtn);
        scrollGroup.addView(pageBtn);
        if ("page".equals(folder.folderScrollMode)) pageBtn.setChecked(true);
        else scrollBtn.setChecked(true);
        box.addView(scrollGroup);

        final Switch direct = new Switch(this);
        direct.setText("点击应用图标直接打开");
        direct.setTextColor(palette.onSurface);
        direct.setChecked(folder.folderDirectOpen);
        direct.setThumbTintList(new ColorStateList(
                new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                new int[]{ palette.outline, palette.primary }));
        direct.setTrackTintList(new ColorStateList(
                new int[][]{ {-android.R.attr.state_checked}, {android.R.attr.state_checked} },
                new int[]{ palette.surfaceVariant, Color.argb(0x55, Color.red(palette.primary),
                        Color.green(palette.primary), Color.blue(palette.primary)) }));
        box.addView(direct);

        TextView hint = text("“文件夹”只显示预览，点击打开弹窗；“大文件夹”直接在桌面显示应用网格；"
                + "“自定义文件夹”可以设置内部列数/行数、滚动方式，并可拖成 1×3 等任意比例。"
                + "关闭“直接打开”后，点击应用只会打开文件夹弹窗。", 11,
                palette.onSurfaceVariant);
        hint.setPadding(0, Ui.dp(this, 8), 0, 0);
        box.addView(hint);

        final Runnable updateTypeUi = () -> {
            int selected = typeSpinner.getSelectedItemPosition();
            colSpinner.setEnabled(selected == 2);
            rowSpinner.setEnabled(selected == 2);
            scrollBtn.setEnabled(selected != 0);
            pageBtn.setEnabled(selected != 0);
            direct.setEnabled(selected != 0);
        };
        typeSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                updateTypeUi.run();
            }
            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        updateTypeUi.run();

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(box);
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle("文件夹设置 · " + folder.folderName)
                .setView(scroll)
                .setNegativeButton("取消", null)
                .setNeutralButton("从桌面移除", (dialog, which) -> removeItem(folder))
                .setPositiveButton("保存", (dialog, which) -> {
                    int typeIndex = typeSpinner.getSelectedItemPosition();
                    String newType = typeIndex == 0 ? "folder" : typeIndex == 1 ? "large" : "custom";
                    folder.folderType = newType;
                    folder.folderColumns = newType.equals("custom") ? colSpinner.getSelectedItemPosition() : 0;
                    folder.folderRows = newType.equals("custom") ? rowSpinner.getSelectedItemPosition() : 0;
                    folder.folderScrollMode = newType.equals("folder") ? "scroll"
                            : (scrollGroup.getCheckedRadioButtonId() == pageBtn.getId() ? "page" : "scroll");
                    folder.folderDirectOpen = direct.isChecked();
                    int cellW = workspace == null ? 0 : workspace.getCellWidthPx();
                    int cellH = workspace == null ? 0 : workspace.getCellHeightPx();
                    if (cellW > 0 && cellH > 0) {
                        if ("folder".equals(newType)) {
                            folder.w = Math.max(1, Math.round(Ui.pxToDp(this, cellW)));
                            folder.h = Math.max(1, Math.round(Ui.pxToDp(this, cellH)));
                        } else if ("large".equals(newType)) {
                            int fw = folder.w > 0 ? Ui.dp(this, folder.w) : 0;
                            int fh = folder.h > 0 ? Ui.dp(this, folder.h) : 0;
                            int cellsW = Math.max(2, Math.round(fw / (float) cellW));
                            int cellsH = Math.max(2, Math.round(fh / (float) cellH));
                            folder.w = Math.round(Ui.pxToDp(this, cellsW * cellW));
                            folder.h = Math.round(Ui.pxToDp(this, cellsH * cellH));
                        }
                    }
                    persistConfig();
                    recreate();
                })
                .show();
    }

    private void showRenameFolder(Config.Item folder) {
        final EditText edit = new EditText(this);
        edit.setText(folder.folderName);
        edit.setSelectAllOnFocus(true);
        edit.setTextColor(palette.onSurface);
        edit.setBackground(Ui.shape(palette.surfaceVariant, Ui.dp(this, 12)));
        edit.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        int pad = Ui.dp(this, 18);
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        wrap.setPadding(pad, Ui.dp(this, 8), pad, 0);
        wrap.addView(edit);
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle("重命名文件夹")
                .setView(wrap)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (dialog, which) -> {
                    String name = edit.getText().toString().trim();
                    if (name.isEmpty()) name = "文件夹";
                    folder.folderName = name;
                    persistConfig();
                    recreate();
                }).show();
    }

    private void showFolderPicker(final ComponentName cn, final Config.Item sourceItem) {
        if (cn == null) return;
        final String key = cn.flattenToString();
        final List<Config.Item> folders = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (Config.Item item : config.items) {
            if ("folder".equals(item.type)) {
                folders.add(item);
                labels.add(item.folderName + "（" + item.children.size() + "）");
            }
        }
        labels.add("新建文件夹");
        final List<Runnable> actions = new ArrayList<>();
        for (final Config.Item folder : folders) {
            actions.add(() -> {
                removeAppFromFolders(key);
                removeHomeAppItem(key);
                if (!folder.children.contains(key)) folder.children.add(key);
                config.items.remove(sourceItem);
                persistConfig();
                recreate();
            });
        }
        actions.add(() -> newFolder(cn, sourceItem));
        showLauncherMenu("移动到文件夹", null, labels, actions);
    }

    private Config.Item makeFolder(String name, ComponentName cn, Config.Item sourceItem) {
        Config.Item folder = new Config.Item();
        folder.type = "folder";
        folder.folderName = name;
        folder.page = sourceItem != null ? sourceItem.page
                : (workspace == null ? 0 : workspace.getCurrentPage());
        if (sourceItem != null) {
            folder.x = sourceItem.x;
            folder.y = sourceItem.y;
        }
        int cw = workspace == null ? 0 : workspace.getCellWidthPx();
        int ch = workspace == null ? 0 : workspace.getCellHeightPx();
        if (cw > 0) folder.w = Math.max(1, Math.round(Ui.pxToDp(this, cw)));
        if (ch > 0) folder.h = Math.max(1, Math.round(Ui.pxToDp(this, ch)));
        if (cn != null) folder.children.add(cn.flattenToString());
        return folder;
    }

    private void newFolder(ComponentName cn, Config.Item sourceItem) {
        String key = cn == null ? "" : cn.flattenToString();
        removeAppFromFolders(key);
        removeHomeAppItem(key);
        Config.Item folder = makeFolder(nextFolderName(), cn, sourceItem);
        config.items.remove(sourceItem);
        config.items.add(folder);
        persistConfig();
        recreate();
    }

    private void newEmptyFolder() {
        Config.Item folder = makeFolder(nextFolderName(), null, null);
        folder.x = -1f;
        folder.y = -1f;
        config.items.add(folder);
        persistConfig();
        recreate();
    }

    private String nextFolderName() {
        boolean used = false;
        for (Config.Item item : config.items) {
            if ("folder".equals(item.type) && "文件夹".equals(item.folderName)) {
                used = true;
                break;
            }
        }
        if (!used) return "文件夹";
        for (int n = 2; n < 1000; n++) {
            String candidate = "文件夹 " + n;
            boolean exists = false;
            for (Config.Item item : config.items) {
                if ("folder".equals(item.type) && candidate.equals(item.folderName)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) return candidate;
        }
        return "文件夹 " + System.currentTimeMillis();
    }

    private String shortcutLabel(ShortcutInfo info) {
        if (info == null) return "";
        CharSequence label = info.getShortLabel();
        if (label == null || label.length() == 0) label = info.getLongLabel();
        return label == null ? "" : label.toString();
    }

    private boolean isDangerousShortcut(ShortcutInfo info, String label) {
        String text = (label == null ? "" : label).toLowerCase(Locale.ROOT);
        String id = info == null ? "" : String.valueOf(info.getId()).toLowerCase(Locale.ROOT);
        for (String word : DANGEROUS_SHORTCUT_WORDS) {
            if (text.contains(word) || id.contains(word)) return true;
        }
        return false;
    }

    private List<ShortcutInfo> querySafeShortcuts(ComponentName cn) {
        List<ShortcutInfo> result = new ArrayList<>();
        if (cn == null) return result;
        try {
            LauncherApps la = getSystemService(LauncherApps.class);
            if (la == null) return result;
            LauncherApps.ShortcutQuery query = new LauncherApps.ShortcutQuery();
            query.setPackage(cn.getPackageName());
            query.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                    | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                    | LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            List<ShortcutInfo> list = la.getShortcuts(query, android.os.Process.myUserHandle());
            if (list == null) return result;
            for (ShortcutInfo info : list) {
                if (info == null) continue;
                try {
                    if (!info.isEnabled()) continue;
                } catch (Throwable ignored) {}
                String label = shortcutLabel(info);
                if (label.trim().isEmpty()) continue;
                if (isDangerousShortcut(info, label)) continue;
                result.add(info);
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private void showShortcutMenu(String title, final ComponentName cn, final View anchor,
                                  final List<ShortcutInfo> shortcuts) {
        if (shortcuts == null || shortcuts.isEmpty()) return;
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (final ShortcutInfo sc : shortcuts) {
            labels.add(shortcutLabel(sc));
            actions.add(() -> startShortcut(cn, sc, anchor));
        }
        AppInfo app = AppRepository.get().find(this, cn);
        if (app != null) ensureAppIcon(app);
        showLauncherMenu(title + " · 第三方选单", app == null ? null : app.icon, labels, actions);
    }

    private void startShortcut(ComponentName cn, ShortcutInfo sc, View anchor) {
        try {
            LauncherApps la = getSystemService(LauncherApps.class);
            if (la == null) return;
            Rect source = null;
            if (anchor != null) {
                int[] loc = new int[2];
                anchor.getLocationOnScreen(loc);
                source = new Rect(loc[0], loc[1], loc[0] + anchor.getWidth(), loc[1] + anchor.getHeight());
            }
            la.startShortcut(cn.getPackageName(), sc.getId(), source, null, android.os.Process.myUserHandle());
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开应用快捷方式");
        }
    }

    // ---- file / folder shortcuts ----

    private void startAddFile() {
        try {
            Intent intent = new Intent(this, ShizukuFilesActivity.class);
            intent.putExtra(ShizukuFilesActivity.EXTRA_MODE, ShizukuFilesActivity.MODE_FILE);
            intent.putExtra(ShizukuFilesActivity.EXTRA_ROOT, "/sdcard");
            intent.putExtra(ShizukuFilesActivity.EXTRA_START, "/sdcard");
            intent.putExtra(ShizukuFilesActivity.EXTRA_PAGE,
                    workspace == null ? 0 : workspace.getCurrentPage());
            startActivity(intent);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开文件选择器");
        }
    }

    private void startAddFolder() {
        try {
            Intent intent = new Intent(this, ShizukuFilesActivity.class);
            intent.putExtra(ShizukuFilesActivity.EXTRA_MODE, ShizukuFilesActivity.MODE_FOLDER);
            intent.putExtra(ShizukuFilesActivity.EXTRA_ROOT, "/sdcard");
            intent.putExtra(ShizukuFilesActivity.EXTRA_START, "/sdcard");
            intent.putExtra(ShizukuFilesActivity.EXTRA_PAGE,
                    workspace == null ? 0 : workspace.getCurrentPage());
            startActivity(intent);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开文件夹选择器");
        }
    }

    private void handleAddFileResult(Intent data) {
        if (data == null || data.getData() == null) return;
        Uri uri = data.getData();
        takePersistablePermission(uri, data);
        String path = derivePath(uri);
        String fallback = path.isEmpty() ? "文件" : new File(path).getName();
        String name = queryDisplayName(uri, fallback);
        String mime = null;
        try { mime = getContentResolver().getType(uri); } catch (Throwable ignored) {}
        if (mime == null || mime.isEmpty()) mime = mimeFromName(name);
        Config.Item item = new Config.Item();
        item.type = "file";
        item.fileUri = uri.toString();
        item.fileName = name;
        item.fileMime = mime == null ? "" : mime;
        item.filePath = path;
        item.fileIsDirectory = false;
        item.page = workspace == null ? 0 : workspace.getCurrentPage();
        addFileShortcut(item);
    }

    private void handleAddFolderResult(Intent data) {
        if (data == null || data.getData() == null) return;
        Uri tree = data.getData();
        takePersistablePermission(tree, data);
        String path = derivePath(tree);
        String docId = DocumentsContract.getTreeDocumentId(tree);
        Uri docUri = DocumentsContract.buildDocumentUriUsingTree(tree, docId);
        String fallback = path.isEmpty() ? "文件夹" : new File(path).getName();
        String name = queryDisplayName(docUri, fallback);
        Config.Item item = new Config.Item();
        item.type = "file";
        item.fileUri = docUri.toString();
        item.treeUri = tree.toString();
        item.fileName = name;
        item.fileMime = "vnd.android.document/directory";
        item.filePath = path;
        item.fileIsDirectory = true;
        item.page = workspace == null ? 0 : workspace.getCurrentPage();
        addFileShortcut(item);
    }

    private void addFileShortcut(Config.Item item) {
        config.items.add(item);
        View view = createItemView(item);
        if (view == null) {
            config.items.remove(item);
            AppUtil.toast(this, "无法添加这个文件");
            return;
        }
        workspace.addItemView(view, item);
        persistConfig();
        AppUtil.toast(this, "已添加到桌面");
    }

    private void takePersistablePermission(Uri uri, Intent data) {
        try {
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            flags &= Intent.FLAG_GRANT_READ_URI_PERMISSION;
            if (flags == 0) flags = Intent.FLAG_GRANT_READ_URI_PERMISSION;
            getContentResolver().takePersistableUriPermission(uri, flags);
        } catch (Throwable ignored) {
        }
    }

    private String queryDisplayName(Uri uri, String fallback) {
        try (android.database.Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.isEmpty()) return name;
            }
        } catch (Throwable ignored) {
        }
        return fallback == null || fallback.isEmpty() ? "文件" : fallback;
    }

    private String derivePath(Uri uri) {
        try {
            if (uri == null) return "";
            if (!"com.android.externalstorage.documents".equals(uri.getAuthority())) return "";
            String id = DocumentsContract.isTreeUri(uri)
                    ? DocumentsContract.getTreeDocumentId(uri)
                    : DocumentsContract.getDocumentId(uri);
            int colon = id.indexOf(':');
            if (colon < 0) return "";
            String volume = id.substring(0, colon);
            String rest = id.substring(colon + 1);
            String root;
            if ("primary".equalsIgnoreCase(volume)) root = "/storage/emulated/0";
            else root = "/storage/" + volume;
            if (rest == null || rest.isEmpty()) return root;
            return root + "/" + rest;
        } catch (Throwable e) {
            return "";
        }
    }

    private String mimeFromName(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mime == null ? "" : mime;
    }

    private String fileExtension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String fileOpenerKey(Config.Item item) {
        String ext = fileExtension(item.fileName);
        if (!ext.isEmpty()) return "ext:" + ext;
        String mime = item.fileMime == null ? "" : item.fileMime.toLowerCase(Locale.ROOT);
        if (!mime.isEmpty()) return "mime:" + mime;
        return "mime:*/*";
    }

    private void openFileItem(Config.Item item) {
        if (item == null) return;
        if (item.fileIsDirectory) {
            locateFile(item);
            return;
        }
        String key = fileOpenerKey(item);
        String opener = config.fileOpeners.get(key);
        boolean hasUri = item.fileUri != null && !item.fileUri.isEmpty();
        if (!hasUri) {
            // Path-only shortcuts (for example from Android/data via Shizuku)
            // cannot be handed to arbitrary external apps. Built-in players
            // can use the path (MediaUtil may copy it through Shizuku).
            if (OPENER_BUILTIN_MUSIC.equals(opener)) {
                openBuiltinPlayer(item, true);
                return;
            }
            if (OPENER_BUILTIN_VIDEO.equals(opener)) {
                openBuiltinPlayer(item, false);
                return;
            }
            if (OPENER_LOCATE.equals(opener)) {
                locateFile(item);
                return;
            }
            if (isAudioItem(item) || isVideoItem(item)) {
                showOpenWith(item, false, true);
                return;
            }
            locateFile(item);
            return;
        }
        if (opener == null) {
            showOpenWith(item, false, true);
            return;
        }
        if (OPENER_BUILTIN_MUSIC.equals(opener)) {
            openBuiltinPlayer(item, true);
            return;
        }
        if (OPENER_BUILTIN_VIDEO.equals(opener)) {
            openBuiltinPlayer(item, false);
            return;
        }
        if (OPENER_LOCATE.equals(opener)) {
            locateFile(item);
            return;
        }
        ComponentName cn = ComponentName.unflattenFromString(opener);
        if (cn == null) {
            config.fileOpeners.remove(key);
            persistConfig();
            showOpenWith(item, false, true);
            return;
        }
        launchFileWith(item, cn);
    }

    private boolean isAudioItem(Config.Item item) {
        if (item == null) return false;
        String mime = item.fileMime == null ? "" : item.fileMime.toLowerCase(Locale.ROOT);
        if (mime.startsWith("audio/")) return true;
        String ext = fileExtension(item.fileName);
        return "mp3".equals(ext) || "flac".equals(ext) || "wav".equals(ext)
                || "ogg".equals(ext) || "oga".equals(ext) || "m4a".equals(ext)
                || "aac".equals(ext) || "opus".equals(ext) || "wma".equals(ext)
                || "ape".equals(ext) || "mid".equals(ext) || "midi".equals(ext)
                || "amr".equals(ext);
    }

    private boolean isVideoItem(Config.Item item) {
        if (item == null) return false;
        String mime = item.fileMime == null ? "" : item.fileMime.toLowerCase(Locale.ROOT);
        if (mime.startsWith("video/")) return true;
        String ext = fileExtension(item.fileName);
        return "mp4".equals(ext) || "m4v".equals(ext) || "mkv".equals(ext)
                || "webm".equals(ext) || "avi".equals(ext) || "mov".equals(ext)
                || "3gp".equals(ext) || "3g2".equals(ext) || "ts".equals(ext)
                || "flv".equals(ext) || "wmv".equals(ext) || "rmvb".equals(ext)
                || "mpg".equals(ext) || "mpeg".equals(ext) || "vob".equals(ext)
                || "ogv".equals(ext);
    }

    private void openBuiltinPlayer(Config.Item item, boolean music) {
        if (item == null) return;
        Intent intent = new Intent(this, music ? MusicActivity.class : VideoActivity.class);
        if (item.fileUri != null && !item.fileUri.isEmpty()) {
            intent.putExtra(music ? MusicActivity.EXTRA_URI : VideoActivity.EXTRA_URI,
                    item.fileUri);
        }
        if (item.filePath != null && !item.filePath.isEmpty()) {
            intent.putExtra(music ? MusicActivity.EXTRA_PATH : VideoActivity.EXTRA_PATH,
                    item.filePath);
        }
        intent.putExtra(music ? MusicActivity.EXTRA_TITLE : VideoActivity.EXTRA_TITLE,
                item.fileName);
        try {
            startActivity(intent);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开内置播放器");
        }
    }

    private void showOpenWith(final Config.Item item, final boolean force, final boolean firstTime) {
        final String key = fileOpenerKey(item);
        final String mime = item.fileMime == null || item.fileMime.isEmpty() ? "*/*" : item.fileMime;
        final boolean hasUri = item.fileUri != null && !item.fileUri.isEmpty();
        final List<String> labels = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        if (isAudioItem(item)) {
            labels.add("内置音乐播放器");
            actions.add(() -> {
                config.fileOpeners.put(key, OPENER_BUILTIN_MUSIC);
                persistConfig();
                openBuiltinPlayer(item, true);
            });
        }
        if (isVideoItem(item)) {
            labels.add("内置视频播放器");
            actions.add(() -> {
                config.fileOpeners.put(key, OPENER_BUILTIN_VIDEO);
                persistConfig();
                openBuiltinPlayer(item, false);
            });
        }
        if (hasUri) {
            final List<ResolveInfo> openers = queryOpeners(mime);
            for (final ResolveInfo ri : openers) {
                CharSequence label = ri.activityInfo.loadLabel(getPackageManager());
                labels.add(label == null ? ri.activityInfo.packageName : label.toString());
                actions.add(() -> {
                    ComponentName cn = new ComponentName(ri.activityInfo.packageName,
                            ri.activityInfo.name);
                    config.fileOpeners.put(key, cn.flattenToString());
                    persistConfig();
                    launchFileWith(item, cn);
                });
            }
            if (!openers.isEmpty()) {
                labels.add("在更多应用中打开…");
                actions.add(() -> openWithSystemChooser(item, mime));
            }
        }
        labels.add("用 MT管理器 / 文件定位");
        actions.add(() -> {
            config.fileOpeners.put(key, OPENER_LOCATE);
            persistConfig();
            locateFile(item);
        });
        AlertDialog.Builder builder = new AlertDialog.Builder(this, dialogTheme())
                .setTitle((firstTime ? "首次打开：选择默认方式" : "设置默认打开方式")
                        + " · " + fileExtension(item.fileName))
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    if (which >= 0 && which < actions.size()) actions.get(which).run();
                });
        if (firstTime) {
            builder.setOnCancelListener(dialog -> {
                if (!config.fileOpeners.containsKey(key)) {
                    config.fileOpeners.put(key, OPENER_LOCATE);
                    persistConfig();
                }
                locateFile(item);
            });
        } else {
            builder.setNegativeButton("取消", null);
        }
        builder.show();
    }

    private void openWithSystemChooser(Config.Item item, String mime) {
        if (item == null || item.fileUri == null || item.fileUri.isEmpty()) return;
        try {
            Uri uri = Uri.parse(item.fileUri);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime == null || mime.isEmpty() ? "*/*" : mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "选择打开方式"));
        } catch (Throwable e) {
            AppUtil.toast(this, "无法显示其他打开方式");
        }
    }

    private List<ResolveInfo> queryOpeners(String mime) {
        List<ResolveInfo> list = new ArrayList<>();
        try {
            Intent probe = new Intent(Intent.ACTION_VIEW);
            probe.setType(mime == null || mime.isEmpty() ? "*/*" : mime);
            List<ResolveInfo> all = getPackageManager().queryIntentActivities(probe, 0);
            if (all == null) return list;
            Map<String, ResolveInfo> byPackage = new LinkedHashMap<>();
            for (ResolveInfo ri : all) {
                if (ri == null || ri.activityInfo == null) continue;
                if (getPackageName().equals(ri.activityInfo.packageName)) continue;
                if (!ri.activityInfo.exported) continue;
                String pkg = ri.activityInfo.packageName;
                if (!byPackage.containsKey(pkg)) byPackage.put(pkg, ri);
            }
            list.addAll(byPackage.values());
            Collections.sort(list, (a, b) -> {
                CharSequence la = a.activityInfo.loadLabel(getPackageManager());
                CharSequence lb = b.activityInfo.loadLabel(getPackageManager());
                return String.valueOf(la).compareToIgnoreCase(String.valueOf(lb));
            });
        } catch (Throwable ignored) {
        }
        return list;
    }

    private void launchFileWith(final Config.Item item, ComponentName cn) {
        if (item.fileUri == null || item.fileUri.isEmpty()) {
            locateFile(item);
            return;
        }
        try {
            Uri uri = Uri.parse(item.fileUri);
            String mime = item.fileMime;
            if (mime == null || mime.isEmpty()) {
                try { mime = getContentResolver().getType(uri); } catch (Throwable ignored) {}
            }
            if (mime == null || mime.isEmpty()) mime = "*/*";
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime);
            intent.setComponent(cn);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                grantUriPermission(cn.getPackageName(), uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {}
            startActivity(intent);
        } catch (Throwable e) {
            config.fileOpeners.remove(fileOpenerKey(item));
            persistConfig();
            AppUtil.toast(this, "默认应用已失效，改为定位模式");
            locateFile(item);
        }
    }

    private void showFileInfo(Config.Item item) {
        StringBuilder sb = new StringBuilder();
        sb.append("名称：").append(item.fileName).append("\n");
        sb.append("类型：").append(item.fileIsDirectory ? "文件夹" : "文件").append("\n");
        if (item.filePath != null && !item.filePath.isEmpty()) {
            sb.append("路径：").append(item.filePath).append("\n");
        }
        if (item.fileMime != null && !item.fileMime.isEmpty()) {
            sb.append("MIME：").append(item.fileMime).append("\n");
        }
        if (item.fileUri != null && !item.fileUri.isEmpty()) {
            sb.append("URI：").append(item.fileUri).append("\n");
        }
        sb.append("读取方式：").append(item.fileUri == null || item.fileUri.isEmpty()
                ? "Shizuku（定位模式）" : "系统文件 URI（可授权给其他应用）");
        new AlertDialog.Builder(this, dialogTheme()).setTitle("属性").setMessage(sb.toString())
                .setPositiveButton("关闭", null).show();
    }

    private void locateFile(Config.Item item) {
        if (item == null) return;
        String folderPath;
        if (item.fileIsDirectory) {
            folderPath = item.filePath == null ? "" : item.filePath;
        } else {
            if (item.filePath != null && !item.filePath.isEmpty()) {
                File parent = new File(item.filePath).getParentFile();
                folderPath = parent == null ? "" : parent.getAbsolutePath();
            } else {
                folderPath = "";
            }
        }
        if (!folderPath.isEmpty() && launchMtManager(folderPath)) return;
        if (launchStockFiles(folderPath, item.treeUri)) return;
        AppUtil.toast(this, "无法定位文件所在位置");
    }

    private boolean launchMtManager(String folderPath) {
        if (folderPath == null || folderPath.isEmpty()) return false;
        if (!AppUtil.isPackageInstalled(this, "bin.mt.plus")) return false;
        try {
            Intent intent = new Intent("bin.mt.plus.ACTION_SHORTCUT");
            intent.setComponent(new ComponentName("bin.mt.plus", "bin.mt.plus.Main"));
            intent.putExtra("path", folderPath);
            intent.putExtra("operation", "goto");
            intent.putExtra("folderColorIcon", "ic_folder");
            startActivity(intent);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    private boolean launchStockFiles(String folderPath, String treeUriString) {
        Uri folderUri = null;
        Uri treeUri = null;
        try {
            if (treeUriString != null && !treeUriString.isEmpty()) {
                treeUri = Uri.parse(treeUriString);
                folderUri = DocumentsContract.buildDocumentUriUsingTree(treeUri,
                        DocumentsContract.getTreeDocumentId(treeUri));
            } else if (folderPath != null && !folderPath.isEmpty()) {
                String docId = pathToDocId(folderPath);
                if (!docId.isEmpty()) {
                    folderUri = DocumentsContract.buildDocumentUri(
                            "com.android.externalstorage.documents", docId);
                    treeUri = DocumentsContract.buildTreeDocumentUri(
                            "com.android.externalstorage.documents", docId);
                }
            }
        } catch (Throwable ignored) {
        }
        if (folderUri != null) {
            String[] packages = {"com.android.documentsui", "com.google.android.documentsui",
                    "com.coloros.filemanager", "com.oplus.filemanager"};
            for (String pkg : packages) {
                try {
                    if (!AppUtil.isPackageInstalled(this, pkg)) continue;
                    Intent view = new Intent(Intent.ACTION_VIEW);
                    view.setDataAndType(folderUri, "vnd.android.document/directory");
                    view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    view.setPackage(pkg);
                    if (view.resolveActivity(getPackageManager()) == null) continue;
                    startActivity(view);
                    return true;
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            if (treeUri != null) pick.putExtra(DocumentsContract.EXTRA_INITIAL_URI, treeUri);
            startActivity(pick);
            return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    private String pathToDocId(String path) {
        if (path == null) return "";
        if (path.equals("/storage/emulated/0")) return "primary:";
        if (path.startsWith("/storage/emulated/0/")) {
            return "primary:" + path.substring("/storage/emulated/0/".length());
        }
        if (path.startsWith("/sdcard/")) {
            return "primary:" + path.substring("/sdcard/".length());
        }
        if (path.equals("/sdcard")) return "primary:";
        if (path.startsWith("/storage/")) {
            String rest = path.substring("/storage/".length());
            int slash = rest.indexOf('/');
            if (slash > 0) {
                return rest.substring(0, slash) + ":" + rest.substring(slash + 1);
            }
        }
        return "";
    }

    private void openPluginPanel(PluginInfo plugin, PluginInfo.WidgetDef def) {
        Intent intent = new Intent(this, PluginPanelActivity.class);
        intent.putExtra(PluginPanelActivity.EXTRA_PLUGIN_ID, plugin.id);
        if (def != null) {
            intent.putExtra(PluginPanelActivity.EXTRA_ENTRY, def.entry);
            intent.putExtra(PluginPanelActivity.EXTRA_TITLE, def.name);
        }
        startActivity(intent);
    }

    private void showDockMenu(final AppInfo app, final View anchor) {
        if (app == null) return;
        showAppBubble(app, null, null, BUBBLE_DOCK, anchor);
    }

    private void showDrawerAppMenu(final AppInfo app, final View anchor) {
        if (app == null) return;
        showAppBubble(app, null, null, BUBBLE_DRAWER, anchor);
    }

    private void uninstallApp(AppInfo app) {
        if (app == null) return;
        if (app.userId != 0) {
            AppUtil.toast(this, "分身应用请在系统的应用管理中卸载原应用");
            return;
        }
        if (getPackageName().equals(app.packageName)) {
            AppUtil.toast(this, "请在系统应用管理中卸载 Launcher4");
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_DELETE,
                    Uri.parse("package:" + app.packageName));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(intent);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开卸载界面");
        }
    }

    private void addAppToDesktop(AppInfo app) {
        if (app == null) return;
        if (config.findAppItem(app.key()) != null) {
            AppUtil.toast(this, "该应用已在桌面");
            return;
        }
        Config.Item item = new Config.Item();
        item.type = "app";
        item.component = app.key();
        item.page = workspace == null ? 0 : workspace.getCurrentPage();
        config.items.add(item);
        AppIconView view = createHomeIcon(app, item);
        workspace.addItemView(view, item);
        persistConfig();
        AppUtil.toast(this, "已添加到桌面");
    }

    private void addToDock(ComponentName cn) {
        if (cn == null) return;
        String key = cn.flattenToString();
        if (config.dock.contains(key)) {
            AppUtil.toast(this, "已在 Dock 中");
            return;
        }
        if (config.dock.size() >= dockAppCapacity()) {
            AppUtil.toast(this, "Dock 已满");
            return;
        }
        config.dock.add(key);
        persistConfig();
        rebuildDock();
        AppUtil.toast(this, "已固定到 Dock");
    }

    private void openAppInfo(ComponentName cn) {
        if (cn == null) return;
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + cn.getPackageName())));
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开应用信息");
        }
    }

    private void editAppIcon(String component) {
        openIconEdit(component);
    }

    private void openIconEdit(String component) {
        if (component == null || component.isEmpty()) return;
        try {
            Intent intent = new Intent(this, AppIconEditActivity.class);
            intent.putExtra(AppIconEditActivity.EXTRA_COMPONENT, component);
            startActivity(intent);
            appliedRevision = -1;
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开更改图标页面");
        }
    }

    private void openIconCrop(String component) {
        if (component == null || component.isEmpty()) return;
        if (!config.icons.containsKey(component)) {
            AppUtil.toast(this, "还没有自定义图标");
            return;
        }
        try {
            Intent intent = new Intent(this, IconCropActivity.class);
            intent.putExtra(IconCropActivity.EXTRA_COMPONENT, component);
            startActivity(intent);
            appliedRevision = -1;
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开裁剪界面");
        }
    }

    private void pickIcon(String component) {
        pendingIconComponent = component;
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_ICON);
        } catch (Throwable e) {
            pendingIconComponent = null;
            AppUtil.toast(this, "无法打开图片选择器");
        }
    }

    private void resetIcon(String component) {
        config.icons.remove(component);
        config.iconCrops.remove(component);
        IconLoader.clearCache();
        persistConfig();
        recreate();
    }

    private void handleIconResult(Intent data) {
        String component = pendingIconComponent;
        pendingIconComponent = null;
        if (component == null || data == null || data.getData() == null) return;
        File file = new File(DataStore.iconsDir(this),
                "icon-" + Math.abs(component.hashCode()) + "-" + System.currentTimeMillis() + ".img");
        if (!DataStore.copyUri(this, data.getData(), file)) {
            AppUtil.toast(this, "读取图片失败");
            return;
        }
        config.icons.put(component, "icons/" + file.getName());
        config.iconCrops.remove(component);
        IconLoader.clearCache();
        persistConfig();
        try {
            Intent crop = new Intent(this, IconCropActivity.class);
            crop.putExtra(IconCropActivity.EXTRA_COMPONENT, component);
            startActivity(crop);
            appliedRevision = -1;
        } catch (Throwable e) {
            recreate();
        }
    }

    private void showWallpaperQuickMenu() {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add("跟随系统壁纸（含动态壁纸）");
        actions.add(() -> {
            config.wallpaperMode = "system";
            persistConfig();
            applyWallpaper();
            updateBarAppearance();
            AppUtil.toast(this, "已跟随系统壁纸");
        });
        labels.add("选择桌面壁纸图片…");
        actions.add(this::pickWallpaper);
        labels.add("打开系统壁纸选择器");
        actions.add(() -> {
            config.wallpaperMode = "system";
            persistConfig();
            applyWallpaper();
            try {
                startActivity(new Intent(Intent.ACTION_SET_WALLPAPER));
            } catch (Throwable e) {
                AppUtil.toast(this, "无法打开系统壁纸选择器");
            }
        });
        labels.add("第三方 / 系统动态壁纸…");
        actions.add(() -> {
            config.wallpaperMode = "system";
            persistConfig();
            applyWallpaper();
            startActivity(new Intent(this, LiveWallpaperListActivity.class));
        });
        labels.add("壁纸与主题设置…");
        actions.add(() -> startActivity(new Intent(this, SettingsActivity.class)));
        showLauncherMenu("更换壁纸", null, labels, actions);
    }

    private void pickWallpaper() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, REQ_WALLPAPER);
        } catch (Throwable e) {
            AppUtil.toast(this, "无法打开图片选择器");
        }
    }

    private void handleWallpaperResult(Intent data) {
        if (data == null || data.getData() == null) return;
        File file = new File(DataStore.wallpapersDir(this),
                "wallpaper-" + System.currentTimeMillis() + ".img");
        if (!DataStore.copyUri(this, data.getData(), file)) {
            AppUtil.toast(this, "读取图片失败");
            return;
        }
        config.wallpaperMode = "custom";
        config.wallpaperPath = "wallpapers/" + file.getName();
        persistConfig();
        recreate();
    }

    // ---- widget add flow ----

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ICON) {
            if (resultCode == RESULT_OK) handleIconResult(data);
            else pendingIconComponent = null;
            return;
        }
        if (requestCode == REQ_WALLPAPER) {
            if (resultCode == RESULT_OK) handleWallpaperResult(data);
            return;
        }
        if (requestCode == REQ_ADD_FILE) {
            if (resultCode == RESULT_OK) handleAddFileResult(data);
            return;
        }
        if (requestCode == REQ_ADD_FOLDER) {
            if (resultCode == RESULT_OK) handleAddFolderResult(data);
            return;
        }
        if (requestCode == REQ_WIDGET_PICK) {
            if (resultCode == RESULT_OK && data != null) {
                String provider = data.getStringExtra(WidgetPickerActivity.EXTRA_PROVIDER);
                ComponentName cn = provider == null ? null : ComponentName.unflattenFromString(provider);
                if (cn != null) beginAddWidget(cn);
            }
            return;
        }
        if (requestCode == REQ_WIDGET_BIND) {
            if (resultCode == RESULT_OK) afterBindPending();
            else releasePendingWidget();
            return;
        }
        if (requestCode == REQ_WIDGET_CONFIG) {
            if (resultCode == RESULT_OK) addPendingWidget();
            else releasePendingWidget();
        }
    }

    private AppWidgetProviderInfo findProvider(ComponentName cn) {
        if (cn == null) return null;
        try {
            for (AppWidgetProviderInfo info : AppWidgetManager.getInstance(this).getInstalledProviders()) {
                if (cn.equals(info.provider)) return info;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void beginAddWidget(ComponentName provider) {
        if (!Config.isDefaultHome(this)) {
            AppUtil.toast(this, "请先将 Launcher4 设为默认桌面");
            requestDefaultHome();
            return;
        }
        if (widgetHost == null) initWidgetHost();
        if (widgetHost == null) {
            AppUtil.toast(this, "无法初始化小组件宿主");
            return;
        }
        AppWidgetProviderInfo info = findProvider(provider);
        if (info == null) {
            AppUtil.toast(this, "未找到该小组件");
            return;
        }
        int id = widgetHost.allocateAppWidgetId();
        pendingWidgetId = id;
        pendingWidgetProvider = provider;
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(this);
            if (manager.bindAppWidgetIdIfAllowed(id, provider)) {
                afterBindPending();
            } else {
                Intent intent = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider);
                startActivityForResult(intent, REQ_WIDGET_BIND);
            }
        } catch (Throwable e) {
            AppUtil.toast(this, "绑定小组件失败");
            releasePendingWidget();
        }
    }

    private void afterBindPending() {
        int id = pendingWidgetId;
        if (id < 0 || widgetHost == null) return;
        try {
            AppWidgetProviderInfo info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id);
            if (info == null) {
                releasePendingWidget();
                return;
            }
            if (info.configure != null) {
                widgetHost.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_WIDGET_CONFIG, null);
            } else {
                addPendingWidget();
            }
        } catch (Throwable e) {
            AppUtil.toast(this, "无法配置小组件");
            releasePendingWidget();
        }
    }

    private void addPendingWidget() {
        int id = pendingWidgetId;
        if (id < 0 || widgetHost == null) return;
        try {
            AppWidgetProviderInfo info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id);
            if (info == null) {
                releasePendingWidget();
                return;
            }
            Config.Item item = new Config.Item();
            item.type = "widget";
            item.appWidgetId = id;
            item.provider = info.provider == null ? "" : info.provider.flattenToString();
            item.page = workspace == null ? 0 : workspace.getCurrentPage();
            item.w = Math.max(120, info.minWidth);
            item.h = Math.max(80, info.minHeight);
            android.appwidget.AppWidgetHostView hostView = widgetHost.createView(this, id, info);
            if (hostView == null) {
                releasePendingWidget();
                return;
            }
            WidgetFrame frame = new WidgetFrame(this, hostView, item, workspace, this);
            frame.updateWidgetSize(item.w, item.h);
            config.items.add(item);
            workspace.addItemView(frame, item);
            persistConfig();
            pendingWidgetId = -1;
            pendingWidgetProvider = null;
            AppUtil.toast(this, "已添加小组件");
        } catch (Throwable e) {
            AppUtil.toast(this, "添加小组件失败");
            releasePendingWidget();
        }
    }

    private void releasePendingWidget() {
        if (pendingWidgetId >= 0 && widgetHost != null) {
            try { widgetHost.deleteAppWidgetId(pendingWidgetId); } catch (Throwable ignored) {}
        }
        pendingWidgetId = -1;
        pendingWidgetProvider = null;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("pendingIcon", pendingIconComponent);
        outState.putInt("pendingWidgetId", pendingWidgetId);
        outState.putString("pendingWidgetProvider",
                pendingWidgetProvider == null ? null : pendingWidgetProvider.flattenToString());
        outState.putInt("home_page", workspace == null ? 0 : workspace.getCurrentPage());
    }

    @Override
    protected void onResume() {
        super.onResume();
        homePaused = false;
        cancelBackgroundWebUnload();
        if (!homeInitialized) {
            resumedBeforeInit = true;
            return;
        }
        if (pausedSnapshotShowing) {
            if (!pausedSnapshotRestoreScheduled) {
                pausedSnapshotRestoreScheduled = true;
                afterNextDraw(pausedSnapshotView, () -> animateSnapshotIn(pausedSnapshotView,
                        this::restoreHomeAfterPausedSnapshot));
            }
            return;
        }
        doResumeWork();
    }

    private void doResumeWork() {
        // SettingsActivity saves through its own Config object. A process-wide
        // save token avoids reading config.json on every return from another
        // app, while still catching settings changes immediately.
        long token = Config.saveToken();
        if (token != appliedSaveToken || appliedRevision < 0) {
            Config current = Config.load(this);
            appliedSaveToken = token;
            if (appliedRevision < 0 || current.revision != appliedRevision) {
                recreate();
                return;
            }
        }
        updateDate();
        // These checks involve binder calls (package/role manager, wallpaper
        // colors) and, in the case of WebViews, framework work. Run them after
        // the home frame so returning from an app shows the native views first.
        if (resumeDeferred != null && root != null) root.removeCallbacks(resumeDeferred);
        resumeDeferred = new Runnable() {
            @Override
            public void run() {
                resumeDeferred = null;
                if (isFinishing() || root == null) return;
                HomeRole.repairIfBrokenHome(LauncherActivity.this);
                boolean nowDefault = Config.isDefaultHome(LauncherActivity.this);
                if (nowDefault != wasDefaultHome) {
                    wasDefaultHome = nowDefault;
                    recreate();
                    return;
                }
                if (appsDirty) handleAppsDirty();
                updateDefaultBanner();
                updateBarAppearance();
                if (!drawerOpen) resumeWebWidgets();
                startBackgroundIconPrefetch();
                AnimatorScaleTuner.sync(LauncherActivity.this, config.animatorScale001);
            }
        };
        if (root != null) root.postDelayed(resumeDeferred, 64L);
        else resumeDeferred.run();
    }

    @Override
    protected void onPause() {
        homePaused = true;
        if (pausedSnapshotShowing) {
            pausedSnapshotRestoreScheduled = false;
            if (pausedSnapshotView != null) {
                pausedSnapshotView.animate().cancel();
                pausedSnapshotView.setScaleX(0.94f);
                pausedSnapshotView.setScaleY(0.94f);
                pausedSnapshotView.setAlpha(0.85f);
            }
        }
        if (homeInitialized) captureHomeSnapshot();
        if (root != null && resumeDeferred != null) {
            root.removeCallbacks(resumeDeferred);
            resumeDeferred = null;
        }
        dismissFolderDialog();
        pauseWebWidgets();
        scheduleBackgroundWebUnload();
        super.onPause();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (config != null && config.webWidgetUnload
                && level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            suspendWebWidgetsForMemory();
        }
    }

    @Override
    protected void onDestroy() {
        iconPrefetchCancelled = true;
        cancelBackgroundWebUnload();
        dismissFolderDialog();
        try { unregisterReceiver(packageReceiver); } catch (Throwable ignored) {}
        if (workspace != null) {
            for (int i = 0; i < workspace.getChildCount(); i++) {
                destroyItemView(workspace.getChildAt(i));
            }
        }
        if (widgetHost != null) {
            try { widgetHost.stopListening(); } catch (Throwable ignored) {}
        }
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        boolean homeIntent = intent != null
                && Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_HOME);
        if (homeIntent) {
            dismissFolderDialog();
            closeDrawerImmediate();
            setEditMode(false);
            // Keep the page the user was on before opening an app; pressing
            // Home must not force the desktop back to page 1.
        }
    }

    @Override
    public void onBackPressed() {
        if (drawerOpen) {
            closeDrawer();
        } else if (editMode) {
            setEditMode(false);
        } else if (exitInteractiveWidget()) {
            // Interaction mode exited.
        } else {
            // Home screen: do nothing.
        }
    }

    private boolean exitInteractiveWidget() {
        if (workspace == null) return false;
        for (int i = 0; i < workspace.getChildCount(); i++) {
            View child = workspace.getChildAt(i);
            if (child instanceof WebWidgetFrame && ((WebWidgetFrame) child).isInteractive()) {
                ((WebWidgetFrame) child).setInteractive(false);
                return true;
            }
        }
        return false;
    }
}
