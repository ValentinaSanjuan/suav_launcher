package co.valentina.cajon;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Pantalla de inicio: la cuadrícula de apps, la barra de categorías y los paneles. */
public final class LauncherActivity extends Activity implements AppStore.Listener, Sheet.Host {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Prefs prefs;
    private Style style;
    private AppStore store;
    private SettingsPanels panels;

    private FrameLayout root;
    private ViewGroup scroller;
    private AppGrid grid;
    private CategoryBar bar;

    private final Deque<Sheet> sheets = new ArrayDeque<>();
    private String categoryId;                       // null = Todas
    private List<String> visibleCategories = new ArrayList<>();
    private int insetTop, insetBottom, insetLeft, insetRight;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        style = new Style(this, prefs);
        store = new AppStore(this, this);
        panels = new SettingsPanels(this);

        root = new FrameLayout(this);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            insetTop = insets.getSystemWindowInsetTop();
            insetBottom = insets.getSystemWindowInsetBottom();
            insetLeft = insets.getSystemWindowInsetLeft();
            insetRight = insets.getSystemWindowInsetRight();
            positionViews();
            return insets;
        });
        setContentView(root);
        buildLayout();
        store.load();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshSuggestions();
        store.refreshUsage(prefs.systemUsage);
        // Al volver de los ajustes del teléfono puede haber cambiado un permiso.
        if (!sheets.isEmpty()) sheets.peek().render();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Botón de inicio: vuelve al punto de partida.
        while (!sheets.isEmpty()) sheets.peek().close();
        selectCategory(0);
        scrollToStart();
    }

    @Override protected void onDestroy() {
        store.close();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (!sheets.isEmpty()) sheets.peek().close();
        else if (categoryId != null) selectCategory(0);
        else if (!isDefaultLauncher()) moveTaskToBack(true);
        else scrollToStart();
    }

    // ---- Construcción de la pantalla ----

    /** Crea la cuadrícula y la barra según la orientación y la posición elegidas. */
    void buildLayout() {
        if (scroller != null) root.removeView(scroller);
        if (bar != null) root.removeView(bar);

        grid = new AppGrid(this, prefs, this::createCell);
        if (prefs.horizontal) {
            HorizontalScrollView h = new HorizontalScrollView(this);
            h.setHorizontalScrollBarEnabled(false);
            h.setHorizontalFadingEdgeEnabled(true);
            h.addView(grid, new FrameLayout.LayoutParams(WRAP, MATCH));
            scroller = h;
        } else {
            ScrollView v = new ScrollView(this) {
                @Override protected float getBottomFadingEdgeStrength() {
                    return 0;
                }
            };
            v.setVerticalScrollBarEnabled(false);
            v.setVerticalFadingEdgeEnabled(true);
            v.addView(grid, new FrameLayout.LayoutParams(MATCH, WRAP));
            scroller = v;
        }
        scroller.setFadingEdgeLength(style.dp(24));
        root.addView(scroller, 0, new FrameLayout.LayoutParams(MATCH, MATCH));

        bar = new CategoryBar(this, this::selectCategory, this::openSettings);
        root.addView(bar, 1, new FrameLayout.LayoutParams(WRAP, style.dp(CategoryBar.HEIGHT)));

        positionViews();
        refreshAll();
        applyStyle();
    }

    private void positionViews() {
        int barHeight = style.dp(CategoryBar.HEIGHT);
        int margin = style.dp(12);

        FrameLayout.LayoutParams b = (FrameLayout.LayoutParams) bar.getLayoutParams();
        b.gravity = Gravity.CENTER_HORIZONTAL | (prefs.barBottom ? Gravity.BOTTOM : Gravity.TOP);
        b.setMargins(insetLeft + margin, insetTop + style.dp(8), insetRight + margin, insetBottom + margin);
        bar.setLayoutParams(b);

        int top = insetTop + (prefs.barBottom ? style.dp(4) : barHeight + margin + style.dp(4));
        int bottom = insetBottom + margin + (prefs.barBottom ? barHeight + margin : 0);
        FrameLayout.LayoutParams s = (FrameLayout.LayoutParams) scroller.getLayoutParams();
        // En vertical las apps pasan por debajo de la barra flotante; en horizontal quedan encima de ella.
        s.setMargins(insetLeft, top, insetRight, prefs.horizontal ? bottom : 0);
        scroller.setLayoutParams(s);
        grid.setPadding(0, 0, 0, prefs.horizontal ? 0 : bottom);
    }

    /** Aplica tono y transparencia sin reconstruir nada: se puede llamar mientras se mueve el control. */
    void applyStyle() {
        style = new Style(this, prefs);
        root.setBackground(new ColorDrawable(style.background()));
        grid.applyStyle(style);
        bar.applyStyle(style);

        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!style.dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        root.setSystemUiVisibility(flags);
    }

    private AppCell createCell(AppEntry entry) {
        AppCell cell = new AppCell(this, entry, style, prefs.labels);
        cell.setOnClickListener(v -> launch(entry, v));
        cell.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            panels.openAppMenu(entry);
            return true;
        });
        return cell;
    }

    // ---- Datos ----

    void refreshAll() {
        refreshCategories();
        refreshSuggestions();
        refreshApps();
    }

    void refreshCategories() {
        List<String> names = new ArrayList<>();
        visibleCategories = new ArrayList<>();
        names.add("Todas");
        visibleCategories.add(null);
        for (Categories.Category c : prefs.categories) {
            // Las automáticas sin apps no ocupan espacio en la barra.
            if (c.group != Categories.NONE && count(c) == 0) continue;
            names.add(c.name);
            visibleCategories.add(c.id);
        }
        int selected = visibleCategories.indexOf(categoryId);
        if (selected < 0) {
            selected = 0;
            // Mientras carga la lista aún no se sabe si la categoría quedó vacía.
            if (!store.apps.isEmpty()) categoryId = null;
        }
        bar.setCategories(names, selected);
    }

    int count(Categories.Category category) {
        int n = 0;
        for (AppEntry app : store.apps) if (category.contains(app)) n++;
        return n;
    }

    private void refreshSuggestions() {
        grid.setSuggested(Suggestions.pick(prefs.span(), store.apps,
                prefs.openedTimes(), store.usage, store.fallback));
    }

    private void refreshApps() {
        Categories.Category selected = null;
        for (Categories.Category c : prefs.categories) if (c.id.equals(categoryId)) selected = c;
        List<AppEntry> list = new ArrayList<>();
        for (AppEntry app : store.apps) if (selected == null || selected.contains(app)) list.add(app);
        grid.setApps(list);
    }

    private void selectCategory(int index) {
        String id = visibleCategories.get(index);
        if (id == null ? categoryId == null : id.equals(categoryId)) return;
        categoryId = id;
        bar.select(index);
        refreshApps();
        scroller.scrollTo(0, 0);
        grid.animate().cancel();
        grid.setAlpha(0f);
        grid.animate().alpha(1f).setDuration(180).start();
    }

    private void scrollToStart() {
        if (scroller instanceof ScrollView) ((ScrollView) scroller).smoothScrollTo(0, 0);
        else ((HorizontalScrollView) scroller).smoothScrollTo(0, 0);
    }

    /** Cambió el tamaño del icono o la visibilidad de los nombres. */
    void relayoutGrid() {
        grid.requestLayout();
        grid.redrawIcons();
    }

    @Override public void onAppsChanged() {
        refreshAll();
    }

    @Override public void onIconsLoaded() {
        grid.redrawIcons();
    }

    @Override public void onUsageChanged() {
        refreshSuggestions();
    }

    // ---- Acciones ----

    private void launch(AppEntry entry, View source) {
        int[] at = new int[2];
        source.getLocationOnScreen(at);
        Rect bounds = new Rect(at[0], at[1], at[0] + source.getWidth(), at[1] + source.getHeight());
        Bundle options = ActivityOptions.makeClipRevealAnimation(
                source, 0, 0, source.getWidth(), source.getHeight()).toBundle();
        try {
            launcherApps().startMainActivity(entry.component, entry.user, bounds, options);
            prefs.markOpened(entry.key); // las sugeridas se reordenan al volver
        } catch (RuntimeException e) {
            toast("No se pudo abrir " + entry.label);
        }
    }

    void openAppInfo(AppEntry entry) {
        try {
            launcherApps().startAppDetailsActivity(entry.component, entry.user, null, null);
        } catch (RuntimeException e) {
            toast("No se pudo abrir la información de la app");
        }
    }

    void uninstall(AppEntry entry) {
        Intent intent = new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", entry.pkg, null));
        intent.putExtra("android.intent.extra.USER", entry.user);
        open(intent);
    }

    boolean open(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            toast("Tu teléfono no permite abrir esta pantalla");
            return false;
        }
    }

    boolean isDefaultLauncher() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo info = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return info != null && info.activityInfo != null
                && getPackageName().equals(info.activityInfo.packageName);
    }

    private void openSettings() {
        panels.openSettings();
    }

    private LauncherApps launcherApps() {
        return (LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE);
    }

    void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    // ---- Paneles ----

    void show(Sheet sheet) {
        sheets.push(sheet);
        root.addView(sheet, new FrameLayout.LayoutParams(MATCH, MATCH));
        sheet.open();
    }

    @Override public void onSheetClosed(Sheet sheet) {
        sheets.remove(sheet);
        if (!sheets.isEmpty()) sheets.peek().render();
    }

    @Override public Style style() {
        return style;
    }

    @Override public int bottomInset() {
        return insetBottom;
    }

    Prefs prefs() {
        return prefs;
    }

    AppStore store() {
        return store;
    }
}
