package com.dsh.launcher4;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class FileIconView extends LinearLayout implements CellIconView {
    private final Config.Item item;
    private final Config config;
    private final ImageView iconView;
    private final TextView labelView;

    public FileIconView(Context context, Config.Item item, Config config, Ui.Palette palette) {
        super(context);
        this.item = item;
        this.config = config;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setClipChildren(false);
        setClipToPadding(false);
        setClickable(false);
        setFocusable(false);

        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iconView.setImageResource(item.fileIsDirectory ? R.drawable.ic_folder : R.drawable.ic_file);
        iconView.setColorFilter(0xFFFFFFFF);
        iconView.setBackground(Ui.shape(0x4D000000, Ui.dp(context, 16)));
        addView(iconView);

        labelView = new TextView(context);
        labelView.setText(item.fileName == null || item.fileName.isEmpty() ? "文件" : item.fileName);
        labelView.setGravity(Gravity.CENTER_HORIZONTAL);
        labelView.setSingleLine(true);
        labelView.setEllipsize(TextUtils.TruncateAt.END);
        labelView.setIncludeFontPadding(false);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, Device.labelSizeSp(context) + 1);
        labelView.setTextColor(0xFFFFFFFF);
        labelView.setShadowLayer(Ui.dp(context, 2), 0, Ui.dp(context, 1), 0xB0000000);
        labelView.setTypeface(Ui.typeface(context, config));
        addView(labelView, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        setContentDescription(labelView.getText());
        setIconSize(Ui.dp(context, 56));
    }

    @Override
    public void setIconSize(int sizePx) {
        if (sizePx <= 0) return;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) iconView.getLayoutParams();
        if (lp == null) lp = new LinearLayout.LayoutParams(sizePx, sizePx);
        lp.width = sizePx;
        lp.height = sizePx;
        iconView.setLayoutParams(lp);
        int pad = Math.round(sizePx * 0.22f);
        iconView.setPadding(pad, pad, pad, pad);
        float radius = "circle".equals(config.iconShape) ? sizePx / 2f : sizePx * 0.24f;
        iconView.setBackground(Ui.shape(0x4D000000, radius));
    }

    @Override
    public void setLabelTextSize(float sp) {
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    }

    @Override
    public void setLabelWidth(int px) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) labelView.getLayoutParams();
        if (lp == null) return;
        lp.width = px;
        labelView.setLayoutParams(lp);
    }

    public Config.Item getItem() {
        return item;
    }
}
