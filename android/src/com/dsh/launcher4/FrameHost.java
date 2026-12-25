package com.dsh.launcher4;

import android.content.ComponentName;
import android.view.View;

public interface FrameHost {
    void onRemoveItem(Config.Item item);
    void onResizeItem(Config.Item item, int widthDp, int heightDp);
    void onMenuForItem(Config.Item item, View anchor);
    void onOpenFolder(Config.Item item);
    void onOpenFolderApp(Config.Item folder, ComponentName component);
}
