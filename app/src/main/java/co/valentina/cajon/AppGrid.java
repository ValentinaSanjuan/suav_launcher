package co.valentina.cajon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

/**
 * Cuadrícula de apps. En vertical se llena por filas y en horizontal por columnas.
 * La primera fila (o columna) es la de sugeridas y va separada por una línea fina.
 */
final class AppGrid extends ViewGroup {
    interface CellFactory {
        AppCell create(AppEntry entry);
    }

    private final Prefs prefs;
    private final CellFactory factory;
    private final Paint line = new Paint();
    private final List<AppCell> suggested = new ArrayList<>();
    private final List<AppCell> apps = new ArrayList<>();
    private final int side;     // margen lateral
    private final int gap;      // espacio alrededor de la línea
    private final int labelHeight;
    private final Paint message = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean searching;
    private int resultColumns = 1;
    private int cellW, cellH;

    AppGrid(Context context, Prefs prefs, CellFactory factory) {
        super(context);
        this.prefs = prefs;
        this.factory = factory;
        side = Style.dp(context, 12);
        gap = Style.dp(context, 8);
        Paint text = new Paint();
        text.setTextSize(Style.sp(context, 12));
        labelHeight = Math.round(text.descent() - text.ascent()) + Style.dp(context, 7);
        line.setStrokeWidth(1);
        message.setTextSize(Style.sp(context, 14));
        message.setTextAlign(Paint.Align.CENTER);
    }

    void applyStyle(Style style) {
        line.setColor(style.ink(0.2f));
        message.setColor(style.ink(0.7f));
        for (AppCell c : suggested) c.applyStyle(style);
        for (AppCell c : apps) c.applyStyle(style);
        invalidate();
    }

    /** Muestra los resultados de una búsqueda: sin la fila de sugeridas ni la línea. */
    void setResults(List<AppEntry> entries) {
        searching = true;
        setSuggested(new ArrayList<>());
        setApps(entries);
        requestLayout();
        invalidate();
    }

    void endResults() {
        if (!searching) return;
        searching = false;
        requestLayout();
        invalidate();
    }

    AppEntry first() {
        return apps.isEmpty() ? null : apps.get(0).entry;
    }

    void setSuggested(List<AppEntry> entries) {
        replace(suggested, entries, 0);
    }

    void setApps(List<AppEntry> entries) {
        replace(apps, entries, suggested.size());
    }

    private void replace(List<AppCell> cells, List<AppEntry> entries, int index) {
        if (sameEntries(cells, entries)) return;
        removeViewsInLayout(index, cells.size());
        cells.clear();
        for (AppEntry entry : entries) {
            AppCell cell = factory.create(entry);
            addView(cell, index + cells.size());
            cells.add(cell);
        }
        requestLayout();
        invalidate();
    }

    private static boolean sameEntries(List<AppCell> cells, List<AppEntry> entries) {
        if (cells.size() != entries.size()) return false;
        for (int i = 0; i < cells.size(); i++) if (cells.get(i).entry != entries.get(i)) return false;
        return true;
    }

    void redrawIcons() {
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).invalidate();
    }

    private int span() {
        return prefs.span();
    }

    private int lines() {
        return (apps.size() + span() - 1) / span();
    }

    /** Espacio que ocupa la línea separadora entre sugeridas y el resto. */
    private int divider() {
        return suggested.isEmpty() ? 0 : gap * 2 + 1;
    }

    /** Líneas que ocupan las sugeridas. */
    private int head() {
        return suggested.isEmpty() ? 0 : 1;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int wanted = Style.dp(getContext(), prefs.iconDp);
        int label = prefs.labels ? labelHeight : 0;
        int icon;
        int width, height;
        if (prefs.horizontal) {
            height = MeasureSpec.getSize(heightSpec);
            cellH = Math.max(1, (height - getPaddingTop() - getPaddingBottom()) / span());
            icon = Math.min(wanted, cellH - label - Style.dp(getContext(), 6));
            icon = Math.max(icon, Style.dp(getContext(), 20));
            cellW = Math.max(icon + Style.dp(getContext(), 26),
                    prefs.labels ? Style.dp(getContext(), 84) : 0);
            width = side * 2 + cellW * (head() + lines()) + divider();
            if (searching) {
                // Los resultados se llenan de izquierda a derecha para que el teclado no los tape.
                width = ((View) getParent()).getWidth();
                resultColumns = Math.max(1, (width - side * 2) / cellW);
            }
        } else {
            width = MeasureSpec.getSize(widthSpec);
            cellW = Math.max(1, (width - side * 2) / span());
            icon = Math.min(wanted, cellW - Style.dp(getContext(), 8));
            cellH = icon + label + Style.dp(getContext(), 22);
            height = getPaddingTop() + getPaddingBottom() + cellH * (head() + lines()) + divider();
        }
        int w = MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY);
        int h = MeasureSpec.makeMeasureSpec(cellH, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            AppCell cell = (AppCell) getChildAt(i);
            cell.configure(icon, prefs.labels);
            cell.measure(w, h);
        }
        setMeasuredDimension(width, height);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < suggested.size(); i++) place(suggested.get(i), 0, i, 0);
        for (int i = 0; i < apps.size(); i++) {
            if (searching && prefs.horizontal) place(apps.get(i), i % resultColumns, i / resultColumns, 0);
            else place(apps.get(i), head() + i / span(), i % span(), divider());
        }
    }

    /** @param major fila en vertical, columna en horizontal */
    private void place(View cell, int major, int minor, int offset) {
        int x = side, y = getPaddingTop();
        if (prefs.horizontal) {
            x += major * cellW + offset;
            y += minor * cellH;
        } else {
            // Reparte los píxeles sobrantes para que la cuadrícula quede centrada.
            x += (getWidth() - side * 2 - cellW * span()) / 2 + minor * cellW;
            y += major * cellH + offset;
        }
        cell.layout(x, y, x + cellW, y + cellH);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        if (!suggested.isEmpty()) {
            int inset = side + Style.dp(getContext(), 10);
            if (prefs.horizontal) {
                float x = side + cellW + gap + 0.5f;
                canvas.drawLine(x, getPaddingTop() + inset, x, getHeight() - getPaddingBottom() - inset, line);
            } else {
                float y = getPaddingTop() + cellH + gap + 0.5f;
                canvas.drawLine(inset, y, getWidth() - inset, y, line);
            }
        }
        if (searching && apps.isEmpty()) {
            canvas.drawText("No hay apps con ese nombre", getWidth() / 2f,
                    getPaddingTop() + Style.dp(getContext(), 40), message);
        }
        super.dispatchDraw(canvas);
    }
}
