package co.valentina.cajon;

import android.app.ActivityManager;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.MediaStore;
import android.provider.Telephony;
import android.telecom.TelecomManager;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lee las apps instaladas, sus iconos del sistema y el uso reciente, siempre en segundo plano. */
final class AppStore {
    interface Listener {
        void onAppsChanged();
        void onIconsLoaded();
        void onUsageChanged();
    }

    private static final int ICON_BATCH = 12;
    private static final long WEEK = 7L * 24 * 60 * 60 * 1000;

    private final Context context;
    private final Listener listener;
    private final LauncherApps launcherApps;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Runnable reload = this::load;
    private volatile int generation;

    // Solo se modifican en el hilo principal.
    List<AppEntry> apps = Collections.emptyList();
    Map<String, Long> usage = Collections.emptyMap();
    List<String> fallback = Collections.emptyList();

    private final LauncherApps.Callback callback = new LauncherApps.Callback() {
        @Override public void onPackageRemoved(String pkg, UserHandle user) { reloadSoon(); }
        @Override public void onPackageAdded(String pkg, UserHandle user) { reloadSoon(); }
        @Override public void onPackageChanged(String pkg, UserHandle user) { reloadSoon(); }
        @Override public void onPackagesAvailable(String[] p, UserHandle user, boolean r) { reloadSoon(); }
        @Override public void onPackagesUnavailable(String[] p, UserHandle user, boolean r) { reloadSoon(); }
    };

    AppStore(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        launcherApps = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        launcherApps.registerCallback(callback, main);
    }

    void close() {
        generation++;
        main.removeCallbacksAndMessages(null);
        launcherApps.unregisterCallback(callback);
        worker.shutdownNow();
    }

    private void reloadSoon() {
        main.removeCallbacks(reload);
        main.postDelayed(reload, 400);
    }

    void load() {
        int run = ++generation;
        Map<String, Bitmap> known = new HashMap<>();
        for (AppEntry app : apps) if (app.icon != null) known.put(app.key, app.icon);
        worker.execute(() -> {
            List<LauncherActivityInfo> infos = new ArrayList<>();
            Map<AppEntry, LauncherActivityInfo> source = new HashMap<>();
            List<AppEntry> list = new ArrayList<>();
            UserManager users = (UserManager) context.getSystemService(Context.USER_SERVICE);
            for (UserHandle user : users.getUserProfiles()) {
                try {
                    infos.addAll(launcherApps.getActivityList(null, user));
                } catch (RuntimeException ignored) {
                    // Perfil bloqueado o en pausa: se omite y se vuelve a leer cuando cambie.
                }
            }
            for (LauncherActivityInfo info : infos) {
                ComponentName component = info.getComponentName();
                if (component.getPackageName().equals(context.getPackageName())) continue;
                ApplicationInfo app = info.getApplicationInfo();
                boolean mainUser = info.getUser().equals(Process.myUserHandle());
                String key = component.flattenToShortString()
                        + (mainUser ? "" : "#" + users.getSerialNumberForUser(info.getUser()));
                CharSequence label = info.getLabel();
                AppEntry entry = new AppEntry(key, component.getPackageName(),
                        label == null ? component.getPackageName() : label.toString().trim(), mainUser,
                        Categories.classify(component.getPackageName(), app.category,
                                (app.flags & ApplicationInfo.FLAG_SYSTEM) != 0),
                        component, info.getUser());
                entry.icon = known.get(key);
                list.add(entry);
                source.put(entry, info);
            }
            Collator collator = Collator.getInstance();
            list.sort((a, b) -> {
                int c = collator.compare(a.label, b.label);
                return c != 0 ? c : a.key.compareTo(b.key);
            });
            List<String> defaults = defaultPackages();
            main.post(() -> {
                if (run != generation) return;
                apps = list;
                fallback = defaults;
                listener.onAppsChanged();
            });
            loadIcons(run, list, source);
        });
    }

    private void loadIcons(int run, List<AppEntry> list, Map<AppEntry, LauncherActivityInfo> source) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        int density = am.getLauncherLargeIconDensity();
        int size = Style.dp(context, Prefs.MAX_ICON);
        int done = 0;
        for (AppEntry entry : list) {
            if (run != generation) return;
            try {
                // El icono tal como lo entrega el sistema, con la forma que usa el teléfono.
                Drawable icon = source.get(entry).getBadgedIcon(density);
                Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                icon.setBounds(0, 0, size, size);
                icon.draw(new Canvas(bitmap));
                bitmap.setHasMipMap(true);
                entry.icon = bitmap;
            } catch (RuntimeException ignored) {
                // App desinstalada mientras se leía: la lista se recarga sola.
            }
            if (++done % ICON_BATCH == 0 || done == list.size()) {
                main.post(() -> {
                    if (run == generation) listener.onIconsLoaded();
                });
            }
        }
    }

    /** Teléfono, mensajes, navegador y cámara: completan las sugeridas la primera vez. */
    private List<String> defaultPackages() {
        List<String> out = new ArrayList<>();
        try {
            TelecomManager telecom = (TelecomManager) context.getSystemService(Context.TELECOM_SERVICE);
            if (telecom != null) out.add(telecom.getDefaultDialerPackage());
            out.add(Telephony.Sms.getDefaultSmsPackage(context));
        } catch (RuntimeException ignored) {
            // Tabletas sin telefonía.
        }
        out.add(resolve(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
                .addCategory(Intent.CATEGORY_BROWSABLE)));
        out.add(resolve(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)));
        out.removeAll(Collections.singleton(null));
        return out;
    }

    private String resolve(Intent intent) {
        ResolveInfo info = context.getPackageManager().resolveActivity(intent, 0);
        return info == null || info.activityInfo == null ? null : info.activityInfo.packageName;
    }

    static boolean hasUsageAccess(Context c) {
        AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                == AppOpsManager.MODE_ALLOWED;
    }

    /** Actualiza el uso reciente que reporta Android, si el usuario lo activó y dio el permiso. */
    void refreshUsage(boolean enabled) {
        if (!enabled || !hasUsageAccess(context)) {
            usage = Collections.emptyMap();
            listener.onUsageChanged();
            return;
        }
        worker.execute(() -> {
            UsageStatsManager manager =
                    (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            Map<String, Long> result = new HashMap<>();
            List<UsageStats> stats =
                    manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - WEEK, now);
            if (stats != null) {
                for (UsageStats s : stats) {
                    if (s.getTotalTimeInForeground() <= 0) continue;
                    Long previous = result.get(s.getPackageName());
                    if (previous == null || previous < s.getLastTimeUsed()) {
                        result.put(s.getPackageName(), s.getLastTimeUsed());
                    }
                }
            }
            main.post(() -> {
                usage = result;
                listener.onUsageChanged();
            });
        });
    }
}
