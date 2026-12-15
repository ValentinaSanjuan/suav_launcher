package co.valentina.cajon;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ajustes guardados en el teléfono. */
final class Prefs {
    static final int MIN_COLUMNS = 3, MAX_COLUMNS = 7;
    static final int MIN_ROWS = 4, MAX_ROWS = 9;
    static final int MIN_ZONE = 12, MAX_ZONE = 120, DEFAULT_ZONE = 32;
    static final int MIN_ICON = 36, MAX_ICON = 64;

    static final int MAX_GLASS = 95;
    static final int MIN_SEARCH_HEIGHT = 36, MAX_SEARCH_HEIGHT = 68;
    static final int MIN_SEARCH_WIDTH = 45, MAX_SEARCH_WIDTH = 100;

    private final SharedPreferences main;
    private final SharedPreferences opened;

    int tone;               // índice en Style.TONES
    int transparency;       // 0 = fondo sólido, 100 = solo el fondo de pantalla
    boolean horizontal;
    int columns;            // apps por fila en vertical
    int rows;               // apps por columna en horizontal
    int iconDp;
    boolean labels;
    boolean searchBar;
    int searchHeight;       // dp
    int searchWidth;        // porcentaje del ancho disponible
    int glass;              // transparencia del cristal de las barras
    boolean barBottom;
    int swipeZone;          // altura en dp de la franja que abre el cajón desde el inicio
    boolean swipeEnabled;   // abrir deslizando, si están los permisos
    boolean swipeIntroSeen; // ya se mostró cómo activar el gesto
    boolean systemUsage;    // tener en cuenta apps abiertas fuera del launcher
    List<Categories.Category> categories;

    Prefs(Context context) {
        main = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
        opened = context.getSharedPreferences("recientes", Context.MODE_PRIVATE);
        tone = clamp(main.getInt("tone", 0), 0, Style.TONES.length - 1);
        transparency = clamp(main.getInt("transparency", 40), 0, 100);
        horizontal = main.getBoolean("horizontal", false);
        columns = clamp(main.getInt("columns", 4), MIN_COLUMNS, MAX_COLUMNS);
        rows = clamp(main.getInt("rows", 6), MIN_ROWS, MAX_ROWS);
        iconDp = clamp(main.getInt("icon", 54), MIN_ICON, MAX_ICON);
        labels = main.getBoolean("labels", true);
        searchBar = main.getBoolean("searchBar", true);
        searchHeight = clamp(main.getInt("searchHeight", 46), MIN_SEARCH_HEIGHT, MAX_SEARCH_HEIGHT);
        searchWidth = clamp(main.getInt("searchWidth", 100), MIN_SEARCH_WIDTH, MAX_SEARCH_WIDTH);
        glass = clamp(main.getInt("glass", 60), 0, MAX_GLASS);
        barBottom = main.getBoolean("barBottom", true);
        systemUsage = main.getBoolean("systemUsage", false);
        swipeZone = readSwipeZone(context);
        swipeEnabled = readSwipeEnabled(context);
        swipeIntroSeen = main.getBoolean("swipeIntroSeen", false);
        categories = Categories.fromJson(main.getString("categories", null));
    }

    static int readSwipeZone(Context context) {
        return clamp(context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
                .getInt("swipeZone", DEFAULT_ZONE), MIN_ZONE, MAX_ZONE);
    }

    static boolean readSwipeEnabled(Context context) {
        return context.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getBoolean("swipeEnabled", true);
    }

    void save() {
        main.edit()
                .putInt("tone", tone)
                .putInt("transparency", transparency)
                .putBoolean("horizontal", horizontal)
                .putInt("columns", columns)
                .putInt("rows", rows)
                .putInt("icon", iconDp)
                .putBoolean("labels", labels)
                .putBoolean("searchBar", searchBar)
                .putInt("searchHeight", searchHeight)
                .putInt("searchWidth", searchWidth)
                .putInt("glass", glass)
                .putBoolean("barBottom", barBottom)
                .putBoolean("systemUsage", systemUsage)
                .putInt("swipeZone", swipeZone)
                .putBoolean("swipeEnabled", swipeEnabled)
                .putBoolean("swipeIntroSeen", swipeIntroSeen)
                .putString("categories", Categories.toJson(categories))
                .apply();
    }

    /** Tamaño de la fila (vertical) o de la columna (horizontal): también es la cantidad de sugeridas. */
    int span() {
        return horizontal ? rows : columns;
    }

    void setSpan(int value) {
        if (horizontal) rows = clamp(value, MIN_ROWS, MAX_ROWS);
        else columns = clamp(value, MIN_COLUMNS, MAX_COLUMNS);
    }

    void markOpened(String key) {
        opened.edit().putLong(key, System.currentTimeMillis()).apply();
    }

    Map<String, Long> openedTimes() {
        Map<String, Long> out = new HashMap<>();
        for (Map.Entry<String, ?> e : opened.getAll().entrySet()) {
            if (e.getValue() instanceof Long) out.put(e.getKey(), (Long) e.getValue());
        }
        return out;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
