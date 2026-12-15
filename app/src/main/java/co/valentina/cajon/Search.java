package co.valentina.cajon;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Búsqueda de apps por nombre, sin distinguir tildes ni mayúsculas. */
final class Search {
    private Search() {}

    /** Primero las que empiezan por el texto, luego las que tienen una palabra que empieza así, luego el resto. */
    static List<AppEntry> find(List<AppEntry> apps, String query) {
        String q = normalize(query);
        List<AppEntry> starts = new ArrayList<>(), words = new ArrayList<>(), inside = new ArrayList<>();
        for (AppEntry app : apps) {
            String name = normalize(app.label);
            if (name.startsWith(q)) starts.add(app);
            else if (name.contains(" " + q)) words.add(app);
            else if (name.contains(q)) inside.add(app);
        }
        starts.addAll(words);
        starts.addAll(inside);
        return starts;
    }

    static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).trim();
    }
}
