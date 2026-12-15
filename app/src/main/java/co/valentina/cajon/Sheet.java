package co.valentina.cajon;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** Panel inferior con las piezas que usan los ajustes. */
final class Sheet extends FrameLayout {
    interface Host {
        Style style();
        int bottomInset();
        void onSheetClosed(Sheet sheet);
    }

    private final Host host;
    private final Consumer<Sheet> filler;
    private final LinearLayout panel;
    private final LinearLayout content;
    private final ScrollView scroll;
    private final View handle;
    private final TextView title;
    private boolean closing;

    /** @param maxHeight fracción de la pantalla que puede ocupar */
    Sheet(Context context, Host host, String titleText, float maxHeight, Consumer<Sheet> filler) {
        super(context);
        this.host = host;
        this.filler = filler;
        setOnClickListener(v -> close());

        panel = new LinearLayout(context) {
            @Override protected void onMeasure(int w, int h) {
                int max = Math.round(MeasureSpec.getSize(h) * maxHeight);
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);
        panel.setClipToOutline(true);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(24), dp(10), dp(24), dp(8));
        handle = new View(context);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(32), dp(3));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        header.addView(handle, hp);
        title = new TextView(context);
        title.setText(titleText);
        title.setTextSize(20);
        title.setTypeface(Style.MEDIUM);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(0, dp(14), 0, dp(2));
        header.addView(title);
        header.setOnTouchListener(new DragToClose());
        panel.addView(header);

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        scroll.addView(content, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        panel.addView(scroll, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 1));

        addView(panel, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        render();
    }

    /** Vuelve a construir el contenido conservando la posición. */
    void render() {
        Style s = style();
        int y = scroll.getScrollY();
        GradientDrawable bg = s.hairlineBox(s.surface(), 0);
        float r = dp(26);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        panel.setBackground(bg);
        handle.setBackground(s.box(s.ink(0.25f), dp(2)));
        title.setTextColor(s.ink(1f));
        content.removeAllViews();
        content.setPadding(0, 0, 0, host.bottomInset() + dp(16));
        filler.accept(this);
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    void open() {
        panel.setVisibility(INVISIBLE);
        post(() -> {
            panel.setTranslationY(panel.getHeight());
            panel.setVisibility(VISIBLE);
            panel.animate().translationY(0).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator(2f)).start();
        });
    }

    void close() {
        if (closing) return;
        closing = true;
        host.onSheetClosed(this);
        panel.animate().translationY(panel.getHeight()).setDuration(180).withEndAction(() -> {
            ViewGroup parent = (ViewGroup) getParent();
            if (parent != null) parent.removeView(this);
        }).start();
    }

    private Style style() {
        return host.style();
    }

    private int dp(float v) {
        return Style.dp(getContext(), v);
    }

    // ---- Piezas ----

    void section(String text) {
        TextView t = text(text, 12.5f, style().ink(0.55f));
        t.setTypeface(Style.MEDIUM);
        t.setPadding(dp(24), dp(20), dp(24), dp(6));
        content.addView(t);
    }

    void note(String text) {
        TextView t = text(text, 13, style().ink(0.6f));
        t.setPadding(dp(24), dp(4), dp(24), dp(10));
        content.addView(t);
    }

    /** Fila con título, detalle opcional y un control a la derecha. */
    LinearLayout row(String label, String detail, View leading, View trailing, OnClickListener onClick) {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(24), dp(8), dp(24), dp(8));
        if (leading != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(34), dp(34));
            lp.rightMargin = dp(14);
            row.addView(leading, lp);
        }
        LinearLayout texts = new LinearLayout(getContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(label, 15.5f, style().ink(0.95f)));
        if (detail != null) {
            TextView d = text(detail, 13, style().ink(0.6f));
            d.setPadding(0, dp(1), 0, 0);
            texts.addView(d);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        if (trailing != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            lp.leftMargin = dp(12);
            row.addView(trailing, lp);
        }
        if (onClick != null) {
            row.setBackground(style().ripple(0, 0));
            row.setOnClickListener(onClick);
        }
        content.addView(row, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        return row;
    }

    void toggle(String label, String detail, boolean value, Consumer<Boolean> onChange) {
        Switch sw = new Switch(getContext());
        sw.setChecked(value);
        sw.setClickable(false);
        sw.setFocusable(false);
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states, new int[]{style().ink(1f), style().ink(0.6f)}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{style().ink(0.5f), style().ink(0.25f)}));
        row(label, detail, null, sw, v -> {
            sw.setChecked(!sw.isChecked());
            onChange.accept(sw.isChecked());
        });
    }

    void slider(String label, int min, int max, int value, IntFunction<String> format,
                IntConsumer onMove, Runnable onRelease) {
        TextView amount = text(format.apply(value), 14, style().ink(0.7f));
        LinearLayout row = row(label, null, null, amount, null);
        row.setMinimumHeight(0);
        row.setPadding(dp(24), dp(10), dp(24), 0);

        SeekBar bar = new SeekBar(getContext());
        bar.setContentDescription(label);
        bar.setMax(max - min);
        bar.setProgress(value - min);
        bar.setProgressTintList(ColorStateList.valueOf(style().ink(0.95f)));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(style().ink(0.4f)));
        bar.setThumbTintList(ColorStateList.valueOf(style().ink(1f)));
        bar.setPadding(dp(24), dp(12), dp(24), dp(12));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {
                if (!fromUser) return;
                amount.setText(format.apply(min + progress));
                onMove.accept(min + progress);
                // Con teclado o lector de pantalla no hay gesto de soltar.
                if (!b.isPressed()) onRelease.run();
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) { onRelease.run(); }
        });
        content.addView(bar, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    void stepper(String label, String detail, int value, int min, int max, IntConsumer onChange) {
        LinearLayout box = new LinearLayout(getContext());
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(stepButton("−", "Menos", value > min, () -> onChange.accept(value - 1)));
        TextView number = text(String.valueOf(value), 16, style().ink(1f));
        number.setTypeface(Style.MEDIUM);
        number.setGravity(Gravity.CENTER);
        box.addView(number, new LinearLayout.LayoutParams(dp(36), LayoutParams.WRAP_CONTENT));
        box.addView(stepButton("+", "Más", value < max, () -> onChange.accept(value + 1)));
        row(label, detail, null, box, null);
    }

    private View stepButton(String symbol, String description, boolean enabled, Runnable action) {
        TextView b = text(symbol, 20, style().ink(enabled ? 1f : 0.25f));
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(description);
        b.setIncludeFontPadding(false);
        b.setBackground(style().ripple(style().ink(0.08f), dp(20)));
        b.setEnabled(enabled);
        if (enabled) b.setOnClickListener(v -> action.run());
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        return b;
    }

    void segmented(String label, String[] options, int selected, IntConsumer onChange) {
        LinearLayout box = new LinearLayout(getContext());
        box.setBackground(style().hairlineBox(0, dp(20)));
        box.setPadding(dp(3), dp(3), dp(3), dp(3));
        for (int i = 0; i < options.length; i++) {
            int index = i;
            TextView t = text(options[i], 13.5f, style().ink(i == selected ? 1f : 0.6f));
            t.setTypeface(Style.MEDIUM);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(14), 0, dp(14), 0);
            t.setSelected(i == selected);
            t.setBackground(style().ripple(i == selected ? style().ink(0.13f) : 0, dp(17)));
            t.setOnClickListener(v -> {
                if (index != selected) onChange.accept(index);
            });
            box.addView(t, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(34)));
        }
        row(label, null, null, box, null);
    }

    void tones(int selected, IntConsumer onChange) {
        LinearLayout row = new LinearLayout(getContext());
        row.setPadding(dp(18), dp(4), dp(18), dp(4));
        for (int i = 0; i < Style.TONES.length; i++) {
            int index = i;
            LinearLayout item = new LinearLayout(getContext());
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(0, dp(6), 0, dp(6));
            item.setContentDescription("Tono " + Style.TONE_NAMES[i]);
            item.setSelected(i == selected);
            item.setBackground(style().ripple(0, dp(12)));
            item.setOnClickListener(v -> {
                if (index != selected) onChange.accept(index);
            });
            View dot = new View(getContext());
            GradientDrawable fill = style().box(Style.TONES[i], dp(19));
            fill.setStroke(i == selected ? dp(2) : 1, style().ink(i == selected ? 1f : 0.35f));
            dot.setBackground(fill);
            item.addView(dot, new LinearLayout.LayoutParams(dp(38), dp(38)));
            TextView name = text(Style.TONE_NAMES[i], 10.5f, style().ink(i == selected ? 1f : 0.6f));
            name.setSingleLine(true);
            name.setPadding(0, dp(6), 0, 0);
            item.addView(name, new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            row.addView(item, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        }
        content.addView(row);
    }

    ImageView iconButton(int drawable, String description, boolean enabled, Runnable action) {
        ImageView b = new ImageView(getContext());
        b.setImageResource(drawable);
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setColorFilter(style().ink(enabled ? 0.8f : 0.2f));
        b.setContentDescription(description);
        b.setBackground(style().ripple(0, dp(20)));
        b.setEnabled(enabled);
        if (enabled) b.setOnClickListener(v -> action.run());
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        return b;
    }

    private TextView text(String value, float size, int color) {
        TextView t = new TextView(getContext());
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Style.REGULAR);
        return t;
    }

    /** Arrastrar el encabezado hacia abajo cierra el panel. */
    private final class DragToClose implements OnTouchListener {
        private float startY;

        @Override public boolean onTouch(View v, MotionEvent e) {
            float offset = Math.max(0, e.getRawY() - startY);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!closing) panel.setTranslationY(offset);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (offset > dp(80)) close();
                    else if (!closing) panel.animate().translationY(0).setDuration(160).start();
                    return true;
                default:
                    return false;
            }
        }
    }
}
