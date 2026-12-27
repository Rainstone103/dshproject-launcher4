package com.dsh.launcher4;

import android.content.Context;
import android.os.Bundle;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;

public class WidgetFrame extends BaseItemFrame {
    private final AppWidgetHostView widgetView;

    public WidgetFrame(Context context, AppWidgetHostView widgetView, Config.Item item,
                       DesktopView desktop, FrameHost host) {
        super(context, item, desktop, host);
        this.widgetView = widgetView;
        setContent(widgetView);
        setEditMode(desktop != null && desktop.isEditMode());
    }

    @Override
    protected boolean allowLongPressDrag() {
        return true;
    }

    @Override
    protected void onLongPressWithoutMove() {
        if (host != null) host.onMenuForItem(item, this);
    }

    public AppWidgetHostView getWidgetView() {
        return widgetView;
    }

    public void updateWidgetSize(int widthDp, int heightDp) {
        try {
            Bundle options = new Bundle();
            options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp);
            options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp);
            options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp);
            options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp);
            AppWidgetManager.getInstance(getContext()).updateAppWidgetOptions(item.appWidgetId, options);
            widgetView.updateAppWidgetSize(options, widthDp, heightDp, widthDp, heightDp);
        } catch (Throwable ignored) {
        }
    }
}
