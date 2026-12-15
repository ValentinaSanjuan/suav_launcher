package co.valentina.cajon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Elige las apps de la primera fila (o columna): siempre exactamente {@code count}. */
final class Suggestions {
    private Suggestions() {}

    /**
     * @param opened   última apertura desde este launcher, por clave de app
     * @param usage    último uso según Android, por paquete (vacío si no hay permiso)
     * @param fallback paquetes con los que se completa mientras no haya historial
     */
    static List<AppEntry> pick(int count, List<AppEntry> apps, Map<String, Long> opened,
                               Map<String, Long> usage, List<String> fallback) {
        // Un paquete puede tener varios iconos (Teléfono y Contactos, por ejemplo).
        // El uso que reporta Android se le asigna solo al que se abrió más recientemente.
        Map<String, AppEntry> owner = new HashMap<>();
        for (AppEntry app : apps) {
            if (!app.mainUser) continue;
            AppEntry current = owner.get(app.pkg);
            if (current == null || time(opened, app.key) > time(opened, current.key)) {
                owner.put(app.pkg, app);
            }
        }

        Map<String, Long> last = new HashMap<>();
        List<AppEntry> recent = new ArrayList<>();
        for (AppEntry app : apps) {
            long t = time(opened, app.key);
            if (owner.get(app.pkg) == app) t = Math.max(t, time(usage, app.pkg));
            if (t > 0) {
                last.put(app.key, t);
                recent.add(app);
            }
        }
        recent.sort((a, b) -> Long.compare(last.get(b.key), last.get(a.key)));

        List<AppEntry> result = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (AppEntry app : recent) add(result, used, app, count);
        for (String pkg : fallback) {
            AppEntry app = owner.get(pkg);
            if (app != null) add(result, used, app, count);
        }
        for (AppEntry app : apps) add(result, used, app, count);
        return result;
    }

    private static void add(List<AppEntry> out, Set<String> used, AppEntry app, int count) {
        if (out.size() < count && used.add(app.key)) out.add(app);
    }

    private static long time(Map<String, Long> map, String key) {
        Long t = map.get(key);
        return t == null ? 0 : t;
    }
}
