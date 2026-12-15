package co.valentina.cajon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RenderNode;
import android.os.Build;
import android.view.View;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Contiene la lista de apps y la comparte con las barras de cristal, que la dibujan desenfocada.
 * Debajo de cada barra no se dibuja la versión nítida, para que solo se vea la desenfocada.
 */
final class ContentFrame extends FrameLayout {
    /** El desenfoque necesita Android 12. */
    static final boolean BLUR = Build.VERSION.SDK_INT >= 31;

    private final List<View> bars = new ArrayList<>();
    private final Path hole = new Path();
    private RenderNode node;

    ContentFrame(Context context) {
        super(context);
    }

    void setBars(View... views) {
        bars.clear();
        for (View bar : views) {
            bars.add(bar);
            bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (l != ol || t != ot || r != or || b != ob) refreshGlass();
            });
        }
    }

    /** La lista se movió o cambió: hay que volver a dibujar el cristal. */
    void refreshGlass() {
        if (!BLUR) return;
        invalidate();
        for (View bar : bars) bar.invalidate();
    }

    /** Dibuja en el cristal lo que hay debajo de la barra. */
    void drawBehind(RecordingCanvas canvas, View bar) {
        if (node == null || !node.hasDisplayList()) return;
        canvas.translate(getLeft() - bar.getLeft(), getTop() - bar.getTop());
        canvas.drawRenderNode(node);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        if (!BLUR || !canvas.isHardwareAccelerated()) {
            super.dispatchDraw(canvas);
            return;
        }
        if (node == null) node = new RenderNode("cajon-lista");
        node.setPosition(0, 0, getWidth(), getHeight());
        RecordingCanvas recording = node.beginRecording();
        try {
            super.dispatchDraw(recording);
        } finally {
            node.endRecording();
        }
        canvas.save();
        for (View bar : bars) {
            if (bar.getVisibility() != VISIBLE || bar.getWidth() == 0) continue;
            float x = bar.getLeft() - getLeft(), y = bar.getTop() - getTop(), r = bar.getHeight() / 2f;
            hole.reset();
            hole.addRoundRect(x, y, x + bar.getWidth(), y + bar.getHeight(), r, r, Path.Direction.CW);
            canvas.clipOutPath(hole);
        }
        canvas.drawRenderNode(node);
        canvas.restore();
    }
}
