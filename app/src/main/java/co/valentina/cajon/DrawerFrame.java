package co.valentina.cajon;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import java.util.function.BooleanSupplier;

/** Contenedor que se cierra al deslizar hacia abajo cuando la lista está al principio. */
final class DrawerFrame extends FrameLayout {
    private final BooleanSupplier canClose;
    private final Runnable onClose;
    private final int slop;
    private float startX, startY;
    private boolean allowed, dragging;

    DrawerFrame(Context context, BooleanSupplier canClose, Runnable onClose) {
        super(context);
        this.canClose = canClose;
        this.onClose = onClose;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    void reset() {
        animate().cancel();
        setTranslationY(0);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = e.getRawX();
                startY = e.getRawY();
                dragging = false;
                allowed = canClose.getAsBoolean();
                return false;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(e.getRawX() - startX), dy = e.getRawY() - startY;
                if (allowed && dy > slop && dy > dx) {
                    dragging = true;
                    startY = e.getRawY();
                }
                // Si el gesto empezó en otra dirección, es de la lista.
                if (!dragging && (dx > slop || -dy > slop)) allowed = false;
                return dragging;
            default:
                return false;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        // Un toque que empezó en un espacio vacío llega directo aquí.
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
        if (!dragging) {
            onInterceptTouchEvent(e);
            return true;
        }
        float offset = Math.max(0, e.getRawY() - startY);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                setTranslationY(offset);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                if (e.getActionMasked() == MotionEvent.ACTION_UP && offset > Style.dp(getContext(), 72)) {
                    animate().translationY(getHeight()).setDuration(170).withEndAction(onClose).start();
                } else {
                    animate().translationY(0).setDuration(180)
                            .setInterpolator(new DecelerateInterpolator()).start();
                }
                break;
            default:
                break;
        }
        return true;
    }
}
