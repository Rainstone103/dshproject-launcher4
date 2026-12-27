package com.dsh.launcher4;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Common edit-mode chrome for app widgets and web widgets. */
public abstract class BaseItemFrame extends FrameLayout implements EditModeAware {
    protected final Config.Item item;
    protected final DesktopView desktop;
    protected final FrameHost host;
    private final LinearLayout header;
    private final View resizeHandle;
    private final TextView dragHandle;
    private View baseContentView;
    private boolean resizing;
    private float resizeDownX;
    private float resizeDownY;
    private int resizeStartW;
    private int resizeStartH;
    private boolean editMode;
    private final Handler longPressHandler = new Handler(Looper.getMainLooper());
    private final int longPressSlop;
    private Runnable longPressRunnable;
    private MotionEvent longPressDown;
    private boolean longPressDragStarted;
    private boolean longPressMoved;
    private float longPressDownX;
    private float longPressDownY;

    protected BaseItemFrame(Context context, Config.Item item, DesktopView desktop, FrameHost host) {
        super(context);
        this.item = item;
        this.desktop = desktop;
        this.host = host;
        longPressSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClipChildren(false);
        setClipToPadding(false);

        header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackground(Ui.shape(0x99101014, Ui.dp(context, 10)));
        header.setVisibility(GONE);

        dragHandle = new TextView(context);
        dragHandle.setText("⋮⋮");
        dragHandle.setTextColor(0xFFFFFFFF);
        dragHandle.setTextSize(18);
        dragHandle.setGravity(Gravity.CENTER);
        dragHandle.setTypeface(Typeface.DEFAULT_BOLD);
        dragHandle.setPadding(Ui.dp(context, 10), 0, Ui.dp(context, 10), 0);
        dragHandle.setOnTouchListener(new OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        deselectParent();
                        return desktop.startExternalDrag(BaseItemFrame.this, event);
                    case MotionEvent.ACTION_MOVE:
                        desktop.externalDragMove(event);
                        return true;
                    case MotionEvent.ACTION_UP:
                        desktop.externalDragEnd(event, false);
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        desktop.externalDragEnd(event, false);
                        return true;
                }
                return true;
            }
        });
        header.addView(dragHandle, new LinearLayout.LayoutParams(
                Ui.dp(context, 48), Ui.dp(context, 30)));

        TextView menu = new TextView(context);
        menu.setText("⋯");
        menu.setTextColor(0xFFFFFFFF);
        menu.setTextSize(20);
        menu.setGravity(Gravity.CENTER);
        menu.setClickable(true);
        menu.setFocusable(true);
        menu.setBackground(Ui.clickableTransparent(context, Ui.dp(context, 999), 0x33FFFFFF));
        menu.setOnClickListener(v -> host.onMenuForItem(item, BaseItemFrame.this));
        header.addView(menu, new LinearLayout.LayoutParams(
                Ui.dp(context, 36), Ui.dp(context, 30)));

        TextView remove = new TextView(context);
        remove.setText("×");
        remove.setTextColor(0xFFFFFFFF);
        remove.setTextSize(20);
        remove.setGravity(Gravity.CENTER);
        remove.setClickable(true);
        remove.setFocusable(true);
        remove.setBackground(Ui.clickableTransparent(context, Ui.dp(context, 999), 0x33FFFFFF));
        remove.setOnClickListener(v -> host.onRemoveItem(item));
        header.addView(remove, new LinearLayout.LayoutParams(
                Ui.dp(context, 36), Ui.dp(context, 30)));

        View spacer = new View(context);
        header.addView(spacer, new LinearLayout.LayoutParams(0, Ui.dp(context, 30), 1f));

        addView(header, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 30), Gravity.TOP));

        resizeHandle = new TextView(context);
        ((TextView) resizeHandle).setText("◢");
        ((TextView) resizeHandle).setTextColor(0xFFFFFFFF);
        ((TextView) resizeHandle).setTextSize(19);
        ((TextView) resizeHandle).setGravity(Gravity.BOTTOM | Gravity.END);
        ((TextView) resizeHandle).setPadding(0, 0, Ui.dp(context, 3), 0);
        resizeHandle.setBackgroundColor(0x55000000);
        resizeHandle.setVisibility(GONE);
        resizeHandle.setOnTouchListener(new OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        resizeBegin(event);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        resizeMove(event);
                        return true;
                    case MotionEvent.ACTION_UP:
                        resizeEnd(event);
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        resizing = false;
                        return true;
                }
                return true;
            }
        });
        addView(resizeHandle, new LayoutParams(Ui.dp(context, 30), Ui.dp(context, 30),
                Gravity.BOTTOM | Gravity.END));
    }

    /** True only for widget frames that should react to a normal-mode long press. */
    protected boolean allowLongPressDrag() {
        return false;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (!editMode && allowLongPressDrag()) {
            if (action == MotionEvent.ACTION_DOWN) {
                cancelLongPressGesture();
                if (ev.getPointerCount() == 1) {
                    longPressDownX = ev.getRawX();
                    longPressDownY = ev.getRawY();
                    longPressDown = MotionEvent.obtain(ev);
                    longPressMoved = false;
                    longPressDragStarted = false;
                    final BaseItemFrame self = this;
                    longPressRunnable = new Runnable() {
                        @Override
                        public void run() {
                            longPressRunnable = null;
                            if (longPressDragStarted || self.editMode || !self.allowLongPressDrag()
                                    || longPressDown == null || desktop == null) return;
                            longPressDragStarted = true;
                            try {
                                MotionEvent cancel = MotionEvent.obtain(longPressDown);
                                cancel.setAction(MotionEvent.ACTION_CANCEL);
                                self.superDispatch(cancel);
                                cancel.recycle();
                            } catch (Throwable ignored) {
                            }
                            desktop.startExternalDrag(self, longPressDown);
                        }
                    };
                    longPressHandler.postDelayed(longPressRunnable,
                            ViewConfiguration.getLongPressTimeout() + 30L);
                }
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (longPressRunnable != null) {
                    float dx = ev.getRawX() - longPressDownX;
                    float dy = ev.getRawY() - longPressDownY;
                    if (dx * dx + dy * dy > longPressSlop * longPressSlop) {
                        cancelLongPressOnly();
                    }
                }
            } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
                cancelLongPressOnly();
            }
            if (longPressDragStarted) {
                switch (action) {
                    case MotionEvent.ACTION_MOVE:
                        if (Math.hypot(ev.getRawX() - longPressDownX,
                                ev.getRawY() - longPressDownY) > longPressSlop) {
                            longPressMoved = true;
                        }
                        if (desktop != null) desktop.externalDragMove(ev);
                        return true;
                    case MotionEvent.ACTION_UP: {
                        if (Math.hypot(ev.getRawX() - longPressDownX,
                                ev.getRawY() - longPressDownY) > longPressSlop) {
                            longPressMoved = true;
                        }
                        if (desktop != null) desktop.externalDragEnd(ev, false);
                        boolean noMove = !longPressMoved;
                        cleanupLongPressDrag();
                        if (noMove) onLongPressWithoutMove();
                        return true;
                    }
                    case MotionEvent.ACTION_CANCEL:
                        if (desktop != null) desktop.externalDragEnd(ev, false);
                        cleanupLongPressDrag();
                        return true;
                    default:
                        return true;
                }
            }
            if (action == MotionEvent.ACTION_UP && longPressRunnable != null) {
                cancelLongPressOnly();
            } else if (action == MotionEvent.ACTION_CANCEL && longPressRunnable != null) {
                cancelLongPressOnly();
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private void superDispatch(MotionEvent event) {
        super.dispatchTouchEvent(event);
    }

    private void cancelLongPressOnly() {
        if (longPressRunnable != null) longPressHandler.removeCallbacks(longPressRunnable);
        longPressRunnable = null;
        if (!longPressDragStarted && longPressDown != null) {
            longPressDown.recycle();
            longPressDown = null;
        }
    }

    private void cancelLongPressGesture() {
        cancelLongPressOnly();
        longPressDragStarted = false;
        longPressMoved = false;
        if (longPressDown != null) {
            longPressDown.recycle();
            longPressDown = null;
        }
    }

    private void cleanupLongPressDrag() {
        longPressDragStarted = false;
        longPressMoved = false;
        if (longPressDown != null) {
            longPressDown.recycle();
            longPressDown = null;
        }
    }

    /** Override for widgets that should open their item menu on long-press release. */
    protected void onLongPressWithoutMove() {
        showForcedSizeDialog();
    }

    protected void showForcedSizeDialog() {
        final Context context = getContext();
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(context, 20), Ui.dp(context, 8), Ui.dp(context, 20), 0);
        TextView hint = new TextView(context);
        hint.setText("输入宽度和高度（dp），不受网格吸附限制。");
        hint.setTextSize(12);
        box.addView(hint);
        final EditText width = new EditText(context);
        width.setInputType(InputType.TYPE_CLASS_NUMBER);
        width.setHint("宽度（dp）");
        width.setText(String.valueOf(Math.max(56, item.w)));
        box.addView(width);
        final EditText height = new EditText(context);
        height.setInputType(InputType.TYPE_CLASS_NUMBER);
        height.setHint("高度（dp）");
        height.setText(String.valueOf(Math.max(56, item.h)));
        box.addView(height);
        new AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("强制更改小组件大小")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("应用", (dialog, which) -> {
                    int w;
                    int h;
                    try {
                        w = Integer.parseInt(width.getText().toString().trim());
                        h = Integer.parseInt(height.getText().toString().trim());
                    } catch (Throwable e) {
                        return;
                    }
                    w = Math.max(56, Math.min(1200, w));
                    h = Math.max(56, Math.min(1200, h));
                    if (host != null) host.onResizeItem(item, w, h);
                }).show();
    }

    private void deselectParent() {
        // reserved for future use
    }

    protected void setContent(View content) {
        if (content == null) return;
        content.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        baseContentView = content;
        addView(content, 0);
    }

    /** Replaces the widget body while keeping edit-mode chrome and badges. */
    protected void replaceContent(View content) {
        if (content == null) return;
        int index = baseContentView == null ? 0 : indexOfChild(baseContentView);
        if (baseContentView != null && baseContentView.getParent() == this) {
            removeView(baseContentView);
        }
        content.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        baseContentView = content;
        addView(content, Math.max(0, Math.min(index, getChildCount())));
    }

    protected View getContent() {
        return baseContentView;
    }

    @Override
    public void setEditMode(boolean editMode) {
        this.editMode = editMode;
        header.setVisibility(editMode ? VISIBLE : GONE);
        resizeHandle.setVisibility(editMode ? VISIBLE : GONE);
        if (editMode) cancelLongPressGesture();
    }

    private void resizeBegin(MotionEvent event) {
        resizing = true;
        resizeDownX = event.getRawX();
        resizeDownY = event.getRawY();
        resizeStartW = getMeasuredWidth();
        resizeStartH = getMeasuredHeight();
    }

    private void resizeMove(MotionEvent event) {
        if (!resizing) return;
        int newW = resizeStartW + Math.round(event.getRawX() - resizeDownX);
        int newH = resizeStartH + Math.round(event.getRawY() - resizeDownY);
        int minW = Ui.dp(getContext(), 56);
        int minH = Ui.dp(getContext(), 56);
        newW = Math.max(minW, newW);
        newH = Math.max(minH, newH);
        if (desktop != null && desktop.isGridSnap()) {
            int cw = desktop.getCellWidthPx();
            int ch = desktop.getCellHeightPx();
            if (cw > 0) newW = Math.max(cw, Math.round(newW / (float) cw) * cw);
            if (ch > 0) newH = Math.max(ch, Math.round(newH / (float) ch) * ch);
        }
        item.w = Math.max(56, Math.round(Ui.pxToDp(getContext(), newW)));
        item.h = Math.max(56, Math.round(Ui.pxToDp(getContext(), newH)));
        if (getParent() != null) ((View) getParent()).requestLayout();
        requestLayout();
    }

    private void resizeEnd(MotionEvent event) {
        if (!resizing) return;
        resizing = false;
        // If the user released immediately, keep the existing size/menu behavior predictable.
        host.onResizeItem(item, item.w, item.h);
    }
}
