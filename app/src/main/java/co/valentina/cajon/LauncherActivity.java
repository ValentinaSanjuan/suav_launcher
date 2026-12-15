package co.valentina.cajon;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ComponentName;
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
import android.os.SystemClock;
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
    static final String ACTION_OPEN = "co.valentina.cajon.ABRIR";
    /** Momento en que el cajón se mostró por última vez; lo consulta SwipeService. */
    static volatile long lastShown;

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Prefs prefs;
    private Style style;
    private AppStore store;
    private SettingsPanels panels;

    private DrawerFrame root;
    private ContentFrame content;
    private ViewGroup scroller;
    private AppGrid grid;
    private CategoryBar bar;
    private SearchBar search;

    private final Deque<Sheet> sheets = new ArrayDeque<>();
    private String query = "";
    private String categoryId;                       // null = Todas
    private List<String> visibleCategories = new ArrayList<>();
    private boolean isHome;                          // Cajón es la pantalla de inicio
    private boolean launchedApp;
    private int insetTop, insetBottom, insetLeft, insetRight;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        style = new Style(this, prefs);
        store = new AppStore(this, this);
        panels = new SettingsPanels(this);

        root = new DrawerFrame(this, this::canSwipeClosed, () -> hideDrawer(false));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            insetTop = insets.getSystemWindowInsetTop();
            insetBottom = insets.getSystemWindowInsetBottom();
            insetLeft = insets.getSystemWindowInsetLeft();
            insetRight = insets.getSystemWindowInsetRight();
            positionViews();
            return insets;
        });
        // El foco empieza aquí para que el teclado no salga solo.
        root.setFocusableInTouchMode(true);
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) root.post(this::positionViews); // giro o cambio de tamaño
        });
        setContentView(root);
        buildLayout();
        store.load();
        if (!isDefaultLauncher() && !SwipeService.hasPermissions(this) && !prefs.swipeIntroSeen) {
            prefs.swipeIntroSeen = true;
            prefs.save();
            root.post(panels::openSwipeSetup);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        lastShown = SystemClock.uptimeMillis();
        root.reset();
    }

    @Override protected void onStop() {
        super.onStop();
        // Tras abrir una app el cajón se aparta, para que "atrás" lleve al inicio del teléfono.
        if (launchedApp && !isHome) {
            moveTaskToBack(true);
            resetPosition();
        }
        launchedApp = false;
        search.reset();
    }

    @Override protected void onResume() {
        super.onResume();
        isHome = isDefaultLauncher();
        SwipeService.sync(this);
        refreshSuggestions();
        store.refreshUsage(prefs.systemUsage);
        // Al volver de los ajustes del teléfono puede haber cambiado un permiso.
        if (!sheets.isEmpty()) sheets.peek().render();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Botón de inicio o deslizamiento: vuelve al punto de partida.
        lastShown = SystemClock.uptimeMillis();
        while (!sheets.isEmpty()) sheets.peek().close();
        if (isHome) {
            selectCategory(0);
            scrollToStart();
        } else {
            root.reset();
            resetPosition();
        }
    }

    private void resetPosition() {
        selectCategory(0);
        grid.animate().cancel();
        grid.setAlpha(1f);
        scroller.scrollTo(0, 0);
    }

    private boolean canSwipeClosed() {
        return !isHome && sheets.isEmpty() && (prefs.horizontal || scroller.getScrollY() == 0);
    }

    /** Aparta el cajón y deja ver la pantalla de inicio del teléfono. */
    @SuppressWarnings("deprecation")
    private void hideDrawer(boolean animate) {
        search.reset();
        moveTaskToBack(true);
        overridePendingTransition(0, animate ? R.anim.drawer_out : 0);
    }

    @Override protected void onDestroy() {
        store.close();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (!sheets.isEmpty()) sheets.peek().close();
        else if (!query.isEmpty()) search.reset();
        else if (categoryId != null) selectCategory(0);
        else if (!isHome) hideDrawer(true);
        else scrollToStart();
    }

    // ---- Construcción de la pantalla ----

    /** Crea la cuadrícula y la barra según la orientación y la posición elegidas. */
    void buildLayout() {
        if (content != null) root.removeView(content);
        if (bar != null) root.removeView(bar);
        if (search != null) root.removeView(search);
        query = "";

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
        scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content = new ContentFrame(this);
        content.addView(scroller, new FrameLayout.LayoutParams(MATCH, MATCH));
        root.addView(content, 0, new FrameLayout.LayoutParams(MATCH, MATCH));

        bar = new CategoryBar(this, this::selectCategory, this::openSettings);
        root.addView(bar, 1, new FrameLayout.LayoutParams(WRAP, style.dp(CategoryBar.HEIGHT)));

        search = new SearchBar(this, this::onQuery, this::launchFirstResult);
        search.setVisibility(prefs.searchBar ? View.VISIBLE : View.GONE);
        root.addView(search, 2, new FrameLayout.LayoutParams(MATCH, style.dp(prefs.searchHeight)));
        content.setBars(bar, search);
        grid.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> content.refreshGlass());
        scroller.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            content.refreshGlass();
            if (x > 0 || y > 0) search.hideKeyboard();
        });

        positionViews();
        refreshAll();
        applyStyle();
    }

    /** Coloca la lista, la búsqueda y las categorías según los ajustes. */
    void positionViews() {
        int barHeight = style.dp(CategoryBar.HEIGHT);
        int margin = style.dp(12);
        int searchSpace = prefs.searchBar ? style.dp(prefs.searchHeight + 8) : 0;

        FrameLayout.LayoutParams q = (FrameLayout.LayoutParams) search.getLayoutParams();
        int available = (root.getWidth() > 0 ? root.getWidth() : getResources().getDisplayMetrics().widthPixels)
                - insetLeft - insetRight - style.dp(32);
        q.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        q.height = style.dp(prefs.searchHeight);
        q.width = prefs.searchWidth == 100 ? MATCH : available * prefs.searchWidth / 100;
        search.setHeightDp(prefs.searchHeight);
        q.setMargins(insetLeft + style.dp(16), insetTop + style.dp(8), insetRight + style.dp(16), 0);
        search.setLayoutParams(q);

        FrameLayout.LayoutParams b = (FrameLayout.LayoutParams) bar.getLayoutParams();
        b.gravity = Gravity.CENTER_HORIZONTAL | (prefs.barBottom ? Gravity.BOTTOM : Gravity.TOP);
        b.setMargins(insetLeft + margin, insetTop + style.dp(8) + searchSpace, insetRight + margin, insetBottom + margin);
        bar.setLayoutParams(b);

        int top = searchSpace + (prefs.barBottom ? style.dp(8) : barHeight + margin + style.dp(4));
        int bottom = insetBottom + margin + (prefs.barBottom ? barHeight + margin : 0);
        FrameLayout.LayoutParams s = (FrameLayout.LayoutParams) content.getLayoutParams();
        // En vertical las apps pasan por debajo de las barras de cristal; en horizontal quedan entre ellas.
        s.setMargins(insetLeft, insetTop + (prefs.horizontal ? top : 0), insetRight, prefs.horizontal ? bottom : 0);
        content.setLayoutParams(s);
        grid.setPadding(0, prefs.horizontal ? 0 : top, 0, prefs.horizontal ? 0 : bottom);
    }

    /** Aplica tono y transparencia sin reconstruir nada: se puede llamar mientras se mueve el control. */
    void applyStyle() {
        style = new Style(this, prefs);
        root.setBackground(new ColorDrawable(style.background()));
        grid.applyStyle(style);
        bar.applyStyle(style, content);
        search.applyStyle(style, content);
        content.refreshGlass();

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
        if (!query.isEmpty()) return; // los resultados van sin la fila de sugeridas
        grid.setSuggested(Suggestions.pick(prefs.span(), store.apps,
                prefs.openedTimes(), store.usage, store.fallback));
    }

    private void onQuery(String text) {
        if (text.equals(query)) return;
        query = text;
        if (query.isEmpty()) {
            grid.endResults();
            refreshSuggestions();
        }
        refreshApps();
        scroller.scrollTo(0, 0);
    }

    private void launchFirstResult() {
        AppEntry first = query.isEmpty() ? null : grid.first();
        if (first != null) launch(first, search);
        else search.hideKeyboard();
    }

    private void refreshApps() {
        if (!query.isEmpty()) {
            grid.setResults(Search.find(store.apps, query));
            return;
        }
        Categories.Category selected = null;
        for (Categories.Category c : prefs.categories) if (c.id.equals(categoryId)) selected = c;
        List<AppEntry> list = new ArrayList<>();
        for (AppEntry app : store.apps) if (selected == null || selected.contains(app)) list.add(app);
        grid.setApps(list);
    }

    private void selectCategory(int index) {
        search.reset();
        String id = visibleCategories.get(index);
        if (id == null ? categoryId == null : id.equals(categoryId)) return;
        categoryId = id;
        bar.select(index);
        refreshApps();
        scroller.scrollTo(0, 0);
        grid.animate().cancel();
        grid.setAlpha(0f);
        grid.animate().alpha(1f).setDuration(180)
                .setUpdateListener(a -> content.refreshGlass()).start();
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
        content.refreshGlass();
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
            launchedApp = true;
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

    /** Muestra la pantalla de inicio del teléfono. */
    void goHome() {
        open(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    boolean isDefaultLauncher() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo info = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return info != null && info.activityInfo != null
                && getPackageName().equals(info.activityInfo.packageName);
    }

    /** Enciende o apaga la posibilidad de que Cajón sea la pantalla de inicio. */
    void setHomeEnabled(boolean enabled) {
        getPackageManager().setComponentEnabledSetting(homeAlias(), enabled
                ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                : PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
    }

    boolean isHomeEnabled() {
        return getPackageManager().getComponentEnabledSetting(homeAlias())
                == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
    }

    private ComponentName homeAlias() {
        return new ComponentName(getPackageName(), "co.valentina.cajon.Inicio");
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
        search.hideKeyboard();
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
