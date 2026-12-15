package co.valentina.cajon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

/** Un icono con su nombre. */
final class AppCell extends View {
    final AppEntry entry;

    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF iconRect = new RectF();
    private final int labelGap;
    private int iconSize;
    private boolean showLabel;
    private CharSequence shownLabel = "";
    private int shownWidth = -1;

    AppCell(Context context, AppEntry entry, Style style, boolean showLabel) {
        super(context);
        this.entry = entry;
        this.showLabel = showLabel;
        labelGap = Style.dp(context, 7);
        textPaint.setTextSize(Style.sp(context, 12));
        textPaint.setTypeface(Style.REGULAR);
        textPaint.setTextAlign(Paint.Align.CENTER);
        setContentDescription(entry.label);
        setClickable(true);
        setFocusable(true);
        applyStyle(style);
    }

    void applyStyle(Style style) {
        textPaint.setColor(style.ink(0.94f));
        textPaint.setShadowLayer(Style.dp(getContext(), 3), 0, 0, style.labelHalo());
        emptyPaint.setColor(style.ink(0.07f));
        invalidate();
    }

    void configure(int iconSize, boolean showLabel) {
        this.iconSize = iconSize;
        this.showLabel = showLabel;
        shownWidth = -1;
        invalidate();
    }

    @Override public CharSequence getAccessibilityClassName() {
        return "android.widget.Button";
    }

    @Override public void setPressed(boolean pressed) {
        if (pressed != isPressed()) {
            float scale = pressed ? 0.9f : 1f;
            animate().scaleX(scale).scaleY(scale).setDuration(pressed ? 90 : 180).start();
        }
        super.setPressed(pressed);
    }

    @Override protected void onDraw(Canvas canvas) {
        float textHeight = textPaint.descent() - textPaint.ascent();
        float block = iconSize + (showLabel ? labelGap + textHeight : 0);
        float top = (getHeight() - block) / 2f;
        float left = (getWidth() - iconSize) / 2f;
        iconRect.set(left, top, left + iconSize, top + iconSize);

        Bitmap icon = entry.icon;
        if (icon != null) canvas.drawBitmap(icon, null, iconRect, iconPaint);
        else canvas.drawOval(iconRect, emptyPaint);

        if (showLabel) {
            if (shownWidth != getWidth()) {
                shownWidth = getWidth();
                shownLabel = TextUtils.ellipsize(entry.label, textPaint,
                        getWidth() - Style.dp(getContext(), 8), TextUtils.TruncateAt.END);
            }
            canvas.drawText(shownLabel, 0, shownLabel.length(), getWidth() / 2f,
                    iconRect.bottom + labelGap - textPaint.ascent(), textPaint);
        }
    }
}
