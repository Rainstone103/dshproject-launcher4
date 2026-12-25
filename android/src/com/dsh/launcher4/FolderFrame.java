package com.dsh.launcher4;

import android.content.Context;

public class FolderFrame extends BaseItemFrame {
    private final FolderContentView content;

    public FolderFrame(Context context, FolderContentView content, Config.Item item,
                       DesktopView desktop, FrameHost host) {
        super(context, item, desktop, host);
        this.content = content;
        setContent(content);
        setEditMode(desktop != null && desktop.isEditMode());
    }

    public FolderContentView getContentView() {
        return content;
    }
}
