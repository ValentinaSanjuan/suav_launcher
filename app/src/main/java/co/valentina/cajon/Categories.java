package co.valentina.cajon;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Categorías del usuario y clasificación automática de las apps. */
final class Categories {
    static final int NONE = -1, SOCIAL = 0, GAMES = 1, MEDIA = 2, WORK = 3, MONEY = 4, TRAVEL = 5, TOOLS = 6;

    private static final String[] NAMES = {
            "Social", "Juegos", "Multimedia", "Productividad", "Compras y finanzas", "Viajes", "Herramientas"
    };

    // Muchas apps no declaran su categoría; estas palabras del nombre del paquete ayudan.
    private static final String[][] HINTS = {
            {"whatsapp", "instagram", "facebook", "telegram", "twitter", "musically", "snapchat", "discord",
                    "linkedin", "pinterest", "reddit", "messaging", "contacts", "dialer", "com.google.android.apps.tachyon"},
            {"com.supercell", "com.king.", "roblox", "mojang"},
            {"spotify", "youtube", "netflix", "camera", "gallery", "photos", "disney", "deezer", "videolan",
                    "primevideo", "shazam", "capcut", "lemon.lvoverseas"},
            {"docs.editors", "com.google.android.gm", "calendar", "com.microsoft.office", "com.microsoft.teams",
                    "notion", "classroom", "moodle", "keep", "outlook", "zoom", "com.anthropic", "openai",
                    "adobe.reader", "com.google.android.apps.docs", "github"},
            {"nequi", "daviplata", "davivienda", "bancolombia", "banco", "bank", "mercadolibre", "mercadopago",
                    "com.mercadoenvios", "rappi", "amazon.mshop", "paypal", "alibaba", "com.einnovation.temu",
                    "com.zzkko", "walletnfcrel", "binance"},
            {"apps.maps", "waze", "com.ubercab", "didi", "indriver", "airbnb", "booking", "avianca", "latam"},
            {"calculator", "deskclock", "clock", "settings", "filemanager", "nbu.files", "recorder", "weather",
                    "vending", "chrome", "browser", "translate"}
    };

    private Categories() {}

    static final class Category {
        final String id;
        String name;
        final int group;                             // NONE si la creó el usuario
        final Set<String> include = new HashSet<>(); // agregadas a mano
        final Set<String> exclude = new HashSet<>(); // quitadas a mano

        Category(String id, String name, int group) {
            this.id = id;
            this.name = name;
            this.group = group;
        }

        boolean contains(AppEntry app) {
            if (exclude.contains(app.key)) return false;
            return include.contains(app.key) || (group != NONE && group == app.group);
        }

        void set(AppEntry app, boolean member) {
            boolean automatic = group != NONE && group == app.group;
            include.remove(app.key);
            exclude.remove(app.key);
            if (member && !automatic) include.add(app.key);
            if (!member && automatic) exclude.add(app.key);
        }
    }

    static List<Category> defaults() {
        List<Category> list = new ArrayList<>();
        for (int i = 0; i < NAMES.length; i++) list.add(new Category("auto" + i, NAMES[i], i));
        return list;
    }

    /** @param system valor de ApplicationInfo.category */
    static int classify(String pkg, int system, boolean systemApp) {
        if (system == 0) return GAMES;
        String p = pkg.toLowerCase(Locale.ROOT);
        for (int group = 0; group < HINTS.length; group++) {
            for (String hint : HINTS[group]) if (p.contains(hint)) return group;
        }
        switch (system) {
            case 1: case 2: case 3: case 5: return MEDIA;   // audio, video, imagen, noticias
            case 4: return SOCIAL;
            case 6: return TRAVEL;
            case 7: return WORK;
            case 8: return TOOLS;
            default: return systemApp ? TOOLS : NONE;
        }
    }

    static String toJson(List<Category> list) {
        JSONArray out = new JSONArray();
        try {
            for (Category c : list) {
                JSONObject o = new JSONObject();
                o.put("id", c.id);
                o.put("name", c.name);
                o.put("group", c.group);
                o.put("include", array(c.include));
                o.put("exclude", array(c.exclude));
                out.put(o);
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return out.toString();
    }

    static List<Category> fromJson(String json) {
        if (json == null) return defaults();
        try {
            List<Category> list = new ArrayList<>();
            JSONArray in = new JSONArray(json);
            for (int i = 0; i < in.length(); i++) {
                JSONObject o = in.getJSONObject(i);
                Category c = new Category(o.getString("id"), o.getString("name"), o.getInt("group"));
                fill(c.include, o.getJSONArray("include"));
                fill(c.exclude, o.getJSONArray("exclude"));
                list.add(c);
            }
            return list;
        } catch (JSONException e) {
            return defaults();
        }
    }

    private static JSONArray array(Set<String> keys) {
        JSONArray a = new JSONArray();
        for (String k : keys) a.put(k);
        return a;
    }

    private static void fill(Set<String> out, JSONArray in) throws JSONException {
        for (int i = 0; i < in.length(); i++) out.add(in.getString(i));
    }
}
