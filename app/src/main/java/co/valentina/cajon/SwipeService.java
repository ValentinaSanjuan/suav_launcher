package co.valentina.cajon;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Toast;

/**
 * Abre el cajón al deslizar hacia arriba sobre la pantalla de inicio del teléfono.
 *
 * Pone una franja invisible en la parte baja, solo mientras el inicio está al frente. De las
 * ventanas lee únicamente a qué app pertenecen; no lee ni guarda su contenido.
 */
public final class SwipeService extends AccessibilityService {
    private static SwipeService running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable evaluate = this::evaluate;
    private WindowManager windows;
    private WindowManager.LayoutParams params;
    private View strip;
    private boolean shown;
    private boolean highlightNext;
    private String lastPackage = "";

    static boolean isRunning() {
        return running != null;
    }

    /** Cambió la altura de la zona: se muestra un momento al volver al inicio. */
    static void zoneChanged() {
        if (running != null) running.highlightNext = true;
    }

    @Override protected void onServiceConnected() {
        windows = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        strip = new Strip(this);
        running = this;
        highlightNext = true;
        evaluateSoon();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && event.getPackageName() != null) {
            lastPackage = event.getPackageName().toString();
        }
        evaluateSoon();
    }

    @Override public void onInterrupt() {}

    @Override public boolean onUnbind(Intent intent) {
        stop();
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        stop();
        super.onDestroy();
    }

    private void stop() {
        handler.removeCallbacksAndMessages(null);
        hide();
        if (running == this) running = null;
    }

    private void evaluateSoon() {
        handler.removeCallbacks(evaluate);
        handler.postDelayed(evaluate, 80);
    }

    private void evaluate() {
        if (isHomeInFront()) show();
        else hide();
    }

    private boolean isHomeInFront() {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo info = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (info == null || info.activityInfo == null) return false;
        String home = info.activityInfo.packageName;
        if (home.equals(getPackageName())) return false; // Cajón ya es el inicio
        for (AccessibilityWindowInfo window : getWindows()) {
            if (!window.isFocused()) continue;
            // Panel de notificaciones o pantalla de bloqueo por encima del inicio.
            if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) return false;
            AccessibilityNodeInfo root = window.getRoot();
            if (root != null && root.getPackageName() != null) return home.contentEquals(root.getPackageName());
        }
        return home.equals(lastPackage);
    }

    // ---- Franja ----

    private void show() {
        if (shown) return;
        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                Style.dp(this, Prefs.readSwipeZone(this)) + hiddenGestureInset(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM;
        params.setTitle("Cajón: deslizar para abrir");
        try {
            windows.addView(strip, params);
            shown = true;
        } catch (RuntimeException e) {
            return; // el servicio se está cerrando
        }
        strip.setBackgroundColor(highlightNext ? 0x808C95A3 : 0);
        if (highlightNext) {
            highlightNext = false;
            handler.postDelayed(() -> strip.setBackgroundColor(0), 1400);
        }
    }

    private void hide() {
        if (!shown) return;
        shown = false;
        try {
            windows.removeViewImmediate(strip);
        } catch (RuntimeException ignored) {
            // Ya la había quitado el sistema.
        }
    }

    /** Si la barra de gestos está oculta, el borde inferior sigue siendo del sistema: se compensa. */
    private int hiddenGestureInset() {
        if (Build.VERSION.SDK_INT < 30) return 0;
        try {
            WindowInsets insets = windows.getMaximumWindowMetrics().getWindowInsets();
            return Math.max(0, insets.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom
                    - insets.getInsets(WindowInsets.Type.navigationBars()).bottom);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private void openDrawer() {
        long asked = SystemClock.uptimeMillis();
        Intent intent = new Intent(this, LauncherActivity.class)
                .setAction(LauncherActivity.ACTION_OPEN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent, ActivityOptions.makeCustomAnimation(this, R.anim.drawer_in, 0).toBundle());
        } catch (RuntimeException e) {
            // Se avisa abajo, igual que cuando el teléfono lo bloquea en silencio.
        }
        handler.postDelayed(() -> {
            if (LauncherActivity.lastShown < asked) {
                Toast.makeText(this, "El teléfono bloqueó la apertura. Abre Cajón desde su icono y revisa "
                        + "Ajustes > Deslizar para abrir.", Toast.LENGTH_LONG).show();
            }
        }, 2500);
    }

    /** Repite en el inicio un toque que cayó en la franja, para no tapar lo que haya debajo. */
    private void passThrough(float x1, float y1, float x2, float y2, long duration) {
        if (!shown) return;
        setTouchable(false);
        Path path = new Path();
        path.moveTo(Math.max(0, x1), Math.max(0, y1));
        if (x1 != x2 || y1 != y2) path.lineTo(Math.max(0, x2), Math.max(0, y2));
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(
                        path, 0, Math.max(30, Math.min(1200, duration))))
                .build();
        handler.postDelayed(() -> {
            boolean sent = dispatchGesture(gesture, new GestureResultCallback() {
                @Override public void onCompleted(GestureDescription g) { setTouchable(true); }
                @Override public void onCancelled(GestureDescription g) { setTouchable(true); }
            }, handler);
            if (!sent) setTouchable(true);
        }, 40);
    }

    private void setTouchable(boolean touchable) {
        if (!shown) return; // al mostrarla de nuevo se crea con los valores iniciales
        int flag = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        params.flags = touchable ? params.flags & ~flag : params.flags | flag;
        try {
            windows.updateViewLayout(strip, params);
        } catch (RuntimeException ignored) {
            // La ventana se quitó entre tanto.
        }
    }

    private final class Strip extends View {
        private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        private final int distance = Style.dp(getContext(), 22);
        private float startX, startY;
        private boolean opened;

        Strip(Context context) {
            super(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float dx = e.getRawX() - startX, dy = e.getRawY() - startY;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX = e.getRawX();
                    startY = e.getRawY();
                    opened = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!opened && -dy > distance && -dy > Math.abs(dx)) {
                        opened = true;
                        openDrawer();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!opened) {
                        long duration = e.getEventTime() - e.getDownTime();
                        boolean still = Math.hypot(dx, dy) < slop;
                        passThrough(startX, startY, still ? startX : e.getRawX(),
                                still ? startY : e.getRawY(), duration);
                    }
                    return true;
                default:
                    return true;
            }
        }
    }
}
