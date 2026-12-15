package co.valentina.cajon;

import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * Abre el cajón al deslizar hacia arriba sobre la pantalla de inicio del teléfono.
 *
 * Pone una franja invisible en la parte baja, solo mientras el inicio está al frente. Para saberlo
 * consulta qué app se abrió de última (acceso al uso) mientras la pantalla está encendida.
 */
public final class SwipeService extends Service {
    private static final String CHANNEL = "deslizar";
    private static final long CHECK_EVERY = 400;

    private static SwipeService running;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable check = this::check;
    private HandlerThread thread;
    private Handler background;
    private WindowManager windows;
    private WindowManager.LayoutParams params;
    private View strip;
    private boolean shown;
    private boolean highlightNext = true;

    // Solo se usan en el hilo de fondo.
    private long lastEvent;
    private String frontPackage = "";

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            background.removeCallbacks(check);
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) background.post(check);
        }
    };

    /** Están dados los dos permisos que necesita el gesto. */
    static boolean hasPermissions(Context c) {
        return Settings.canDrawOverlays(c) && AppStore.hasUsageAccess(c);
    }

    /** Enciende o apaga el servicio según el ajuste y los permisos actuales. */
    static void sync(Context c) {
        Intent intent = new Intent(c, SwipeService.class);
        try {
            if (Prefs.readSwipeEnabled(c) && hasPermissions(c)) c.startForegroundService(intent);
            else c.stopService(intent);
        } catch (RuntimeException ignored) {
            // El sistema no permite iniciarlo en este momento; se reintenta al abrir Cajón.
        }
    }

    /** Cambió la altura de la zona: se muestra un momento al volver al inicio. */
    static void zoneChanged() {
        if (running != null) running.highlightNext = true;
    }

    @Override public void onCreate() {
        super.onCreate();
        startForeground(1, notification());
        windows = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        strip = new Strip(this);
        thread = new HandlerThread("cajon-inicio");
        thread.start();
        background = new Handler(thread.getLooper());
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screen, filter);
        running = this;
        PowerManager power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (power.isInteractive()) background.post(check);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        // Android exige repetirlo en cada inicio en primer plano.
        startForeground(1, notification());
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public void onDestroy() {
        running = null;
        unregisterReceiver(screen);
        thread.quitSafely();
        main.removeCallbacksAndMessages(null);
        hide();
        super.onDestroy();
    }

    private Notification notification() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL, getString(R.string.swipe_label), NotificationManager.IMPORTANCE_MIN);
        channel.setShowBadge(false);
        ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, LauncherActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_up)
                .setContentTitle(getString(R.string.swipe_label))
                .setContentText(getString(R.string.swipe_description))
                .setContentIntent(open)
                .setOngoing(true)
                .build();
    }

    // ---- ¿Está el inicio al frente? ----

    private void check() {
        boolean home = false;
        try {
            readEvents();
            home = frontPackage.equals(homePackage());
        } catch (RuntimeException ignored) {
            // Teléfono aún bloqueado tras reiniciar, o permiso retirado: se oculta la franja.
        }
        boolean visible = home;
        main.post(() -> {
            if (running != this) return;
            if (visible) show();
            else hide();
        });
        background.postDelayed(check, CHECK_EVERY);
    }

    private void readEvents() {
        UsageStatsManager usage = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        long now = System.currentTimeMillis();
        if (lastEvent > now) lastEvent = 0; // cambiaron la hora del teléfono
        // La primera vez se mira más atrás para encontrar la app que ya estaba abierta.
        long from = lastEvent == 0 ? now - 6L * 60 * 60 * 1000 : Math.max(lastEvent, now - 10 * 60 * 1000);
        UsageEvents events = usage.queryEvents(from, now + 1000);
        if (events == null) return;
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            if (event.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                frontPackage = event.getPackageName();
                lastEvent = event.getTimeStamp();
            }
        }
        if (lastEvent == 0) lastEvent = now;
    }

    /** Paquete del inicio del teléfono, o null si el inicio es Cajón. */
    private String homePackage() {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo info = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (info == null || info.activityInfo == null) return null;
        String home = info.activityInfo.packageName;
        return home.equals(getPackageName()) ? null : home;
    }

    // ---- Franja ----

    private void show() {
        if (shown) return;
        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                Style.dp(this, Prefs.readSwipeZone(this)) + hiddenGestureInset(),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM;
        params.setTitle("Cajón: deslizar para abrir");
        try {
            windows.addView(strip, params);
            shown = true;
        } catch (RuntimeException e) {
            return; // quitaron el permiso de mostrarse sobre otras apps
        }
        strip.setBackgroundColor(highlightNext ? 0x808C95A3 : 0);
        if (highlightNext) {
            highlightNext = false;
            main.postDelayed(() -> strip.setBackgroundColor(0), 1600);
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
        main.postDelayed(() -> {
            if (LauncherActivity.lastShown < asked) {
                Toast.makeText(this, "El teléfono bloqueó la apertura. Abre Cajón desde su icono y revisa "
                        + "Ajustes > Deslizar para abrir.", Toast.LENGTH_LONG).show();
            }
        }, 2500);
    }

    /** Un toque suelto no es para el cajón: la franja se aparta un momento y deja usar lo que tapa. */
    private void stepAside() {
        setTouchable(false);
        main.postDelayed(() -> setTouchable(true), 1500);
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
        private final int distance = Style.dp(getContext(), 22);
        private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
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
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!opened && -dy > distance && -dy > Math.abs(dx)) {
                        opened = true;
                        openDrawer();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (!opened && Math.hypot(dx, dy) < slop) stepAside();
                    break;
                default:
                    break;
            }
            return true;
        }
    }
}
