package co.valentina.cajon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.function.IntConsumer;

/** Barra de categorías: se desliza cuando no caben todas y termina en la tuerca de ajustes. */
final class CategoryBar extends FrameLayout {
    static final int HEIGHT = 48;

    private final HorizontalScrollView scroller;
    private final LinearLayout chips;
    private final View divider;
    private final ImageView gear;
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final IntConsumer onSelect;
    private Style style;
    private int selected;

    CategoryBar(Context context, IntConsumer onSelect, Runnable onSettings) {
        super(context);
        this.onSelect = onSelect;

        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);

        chips = new LinearLayout(context);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        chips.setPadding(dp(8), 0, dp(8), 0);

        scroller = new HorizontalScrollView(context);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setHorizontalFadingEdgeEnabled(true);
        scroller.setFadingEdgeLength(dp(20));
        scroller.setOverScrollMode(OVER_SCROLL_NEVER);
        scroller.addView(chips, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        scroller.setOnScrollChangeListener((v, x, y, ox, oy) -> invalidate());
        row.addView(scroller, new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, 1));

        divider = new View(context);
        row.addView(divider, new LinearLayout.LayoutParams(1, dp(20)));

        gear = new ImageView(context);
        gear.setImageResource(R.drawable.ic_gear);
        gear.setScaleType(ImageView.ScaleType.CENTER);
        gear.setContentDescription("Ajustes");
        gear.setOnClickListener(v -> onSettings.run());
        row.addView(gear, new LinearLayout.LayoutParams(dp(50), LayoutParams.MATCH_PARENT));

        addView(row, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        setClickable(true); // evita abrir una app que haya quedado debajo
        setClipToOutline(true);
    }

    void applyStyle(Style style) {
        this.style = style;
        setBackground(style.hairlineBox(Style.alpha(style.surface(), 0.92f), dp(HEIGHT / 2f)));
        divider.setBackgroundColor(style.ink(0.2f));
        gear.setColorFilter(style.ink(0.85f));
        gear.setBackground(style.ripple(0, 0));
        thumb.setColor(style.ink(0.5f));
        for (int i = 0; i < chips.getChildCount(); i++) styleChip((TextView) chips.getChildAt(i), i == selected);
        invalidate();
    }

    void setCategories(List<String> names, int selected) {
        this.selected = selected;
        chips.removeAllViews();
        for (int i = 0; i < names.size(); i++) {
            int index = i;
            TextView chip = new TextView(getContext());
            chip.setText(names.get(i));
            chip.setTextSize(13.5f);
            chip.setTypeface(Style.MEDIUM);
            chip.setSingleLine(true);
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setMaxWidth(dp(180));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(14), 0, dp(14), 0);
            chip.setOnClickListener(v -> onSelect.accept(index));
            chips.addView(chip, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(34)));
            styleChip(chip, i == selected);
        }
        post(() -> reveal(false));
    }

    void select(int index) {
        if (index == selected) return;
        int previous = selected;
        selected = index;
        if (previous < chips.getChildCount()) styleChip((TextView) chips.getChildAt(previous), false);
        if (index < chips.getChildCount()) styleChip((TextView) chips.getChildAt(index), true);
        reveal(true);
    }

    /** Desliza la barra para dejar a la vista la categoría elegida. */
    private void reveal(boolean smooth) {
        View chip = chips.getChildAt(selected);
        if (chip == null) return;
        int x = chip.getLeft() - (scroller.getWidth() - chip.getWidth()) / 2;
        if (smooth) scroller.smoothScrollTo(x, 0);
        else scroller.scrollTo(x, 0);
    }

    private void styleChip(TextView chip, boolean on) {
        if (style == null) return;
        chip.setTextColor(style.ink(on ? 1f : 0.62f));
        chip.setBackground(style.ripple(on ? style.ink(0.13f) : 0, dp(17)));
        chip.setSelected(on);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        int hidden = chips.getWidth() - scroller.getWidth();
        if (hidden <= 0) return;
        // Indicador deslizante: solo aparece cuando hay categorías fuera de la vista.
        float track = scroller.getWidth() - dp(48);
        float size = Math.max(dp(20), track * scroller.getWidth() / chips.getWidth());
        float position = Math.max(0f, Math.min(1f, scroller.getScrollX() / (float) hidden));
        float x = dp(24) + (track - size) * position;
        float y = getHeight() - dp(4);
        canvas.drawRoundRect(x, y, x + size, y + dp(1.5f), dp(1), dp(1), thumb);
    }

    private int dp(float v) {
        return Style.dp(getContext(), v);
    }
}
