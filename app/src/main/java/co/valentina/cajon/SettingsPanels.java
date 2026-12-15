package co.valentina.cajon;

import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.content.res.ColorStateList;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Contenido de los paneles: ajustes, categorías y menú de cada app. */
final class SettingsPanels {
    private final LauncherActivity activity;

    SettingsPanels(LauncherActivity activity) {
        this.activity = activity;
    }

    private Prefs prefs() {
        return activity.prefs();
    }

    private Sheet show(String title, float maxHeight, Consumer<Sheet> filler) {
        Sheet sheet = new Sheet(activity, activity, title, maxHeight, filler);
        activity.show(sheet);
        return sheet;
    }

    // ---- Ajustes ----

    void openSettings() {
        // Ocupa poco más de la mitad para ver los cambios en vivo arriba.
        show("Ajustes", 0.6f, this::fillSettings);
    }

    private void fillSettings(Sheet sheet) {
        Prefs p = prefs();

        sheet.section("Abrir");
        sheet.row("Deslizar para abrir", prefs().swipeEnabled && SwipeService.hasPermissions(activity)
                ? "Activo en tu pantalla de inicio" : "Toca para activarlo en tu pantalla de inicio",
                null, null, v -> openSwipeSetup());

        sheet.section("Fondo");
        sheet.tones(p.tone, i -> {
            p.tone = i;
            p.save();
            activity.applyStyle();
            sheet.render();
        });
        sheet.slider("Transparencia", 0, 100, p.transparency, v -> v + " %", v -> {
            p.transparency = v;
            activity.applyStyle();
        }, p::save);

        sheet.section("Barras de cristal");
        sheet.slider("Transparencia del cristal", 0, Prefs.MAX_GLASS, p.glass, v -> v + " %", v -> {
            p.glass = v;
            activity.applyStyle();
        }, p::save);
        sheet.toggle("Barra de búsqueda", null, p.searchBar, on -> {
            p.searchBar = on;
            rebuild(sheet);
        });
        if (p.searchBar) {
            sheet.slider("Alto de la búsqueda", Prefs.MIN_SEARCH_HEIGHT, Prefs.MAX_SEARCH_HEIGHT,
                    p.searchHeight, v -> v + " dp", v -> {
                        p.searchHeight = v;
                        activity.positionViews();
                    }, p::save);
            sheet.slider("Ancho de la búsqueda", Prefs.MIN_SEARCH_WIDTH, Prefs.MAX_SEARCH_WIDTH,
                    p.searchWidth, v -> v + " %", v -> {
                        p.searchWidth = v;
                        activity.positionViews();
                    }, p::save);
        }

        sheet.section("Aplicaciones");
        sheet.segmented("Desplazamiento", new String[]{"Vertical", "Horizontal"}, p.horizontal ? 1 : 0, i -> {
            p.horizontal = i == 1;
            rebuild(sheet);
        });
        sheet.stepper(p.horizontal ? "Apps por columna" : "Apps por fila",
                "También son las " + p.span() + " sugeridas", p.span(),
                p.horizontal ? Prefs.MIN_ROWS : Prefs.MIN_COLUMNS,
                p.horizontal ? Prefs.MAX_ROWS : Prefs.MAX_COLUMNS, v -> {
                    p.setSpan(v);
                    p.save();
                    activity.refreshAll();
                    activity.relayoutGrid();
                    sheet.render();
                });
        sheet.slider("Tamaño de los iconos", Prefs.MIN_ICON, Prefs.MAX_ICON, p.iconDp, v -> v + " dp", v -> {
            p.iconDp = v;
            activity.relayoutGrid();
        }, p::save);
        sheet.toggle("Mostrar nombres", null, p.labels, on -> {
            p.labels = on;
            p.save();
            activity.relayoutGrid();
        });

        sheet.row("Actualizar iconos", "Si cambiaste el tema del teléfono", null, null, v -> {
            activity.store().load();
            activity.toast("Actualizando iconos");
        });

        sheet.section("Categorías");
        sheet.segmented("Barra", new String[]{"Arriba", "Abajo"}, p.barBottom ? 1 : 0, i -> {
            p.barBottom = i == 1;
            rebuild(sheet);
        });
        sheet.row("Editar categorías", "Crear, ordenar y elegir sus apps", null, null, v -> openCategories());

        sheet.section("Sugeridas");
        boolean access = AppStore.hasUsageAccess(activity);
        sheet.toggle("Contar apps abiertas en otros lugares",
                p.systemUsage && !access
                        ? "Falta el permiso de acceso al uso. Apaga y enciende esta opción para darlo."
                        : "Incluye las que abres desde notificaciones o recientes. Pide acceso al uso.",
                p.systemUsage, on -> {
                    p.systemUsage = on;
                    p.save();
                    if (on && !AppStore.hasUsageAccess(activity)) requestUsageAccess();
                    else activity.store().refreshUsage(on);
                });

        sheet.section("Teléfono");
        boolean home = activity.isHomeEnabled();
        String homeDetail = "Reemplaza el inicio de tu teléfono."
                + (isXiaomi() ? " HyperOS cambia los gestos por botones mientras esté activo." : "");
        if (home) {
            homeDetail = activity.isDefaultLauncher() ? "Cajón es tu pantalla de inicio"
                    : "Falta elegir Cajón en las apps predeterminadas. Apaga y enciende esta opción.";
        }
        sheet.toggle("Launcher predeterminado", homeDetail, home, on -> {
            activity.setHomeEnabled(on);
            // Android tarda un momento en registrar el cambio.
            sheet.postDelayed(() -> {
                if (on) requestDefault();
                sheet.render();
            }, 700);
        });
        sheet.row("Cambiar fondo de pantalla", "Se ve a través de la transparencia", null, null, v ->
                activity.open(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), null)));
    }

    // ---- Deslizar para abrir ----

    void openSwipeSetup() {
        show("Deslizar para abrir", 0.85f, this::fillSwipeSetup);
    }

    private void fillSwipeSetup(Sheet sheet) {
        Prefs p = prefs();
        boolean overlay = Settings.canDrawOverlays(activity);
        boolean usage = AppStore.hasUsageAccess(activity);
        sheet.note("Conservas tu pantalla de inicio, tus widgets y tus gestos. Cajón sale al deslizar hacia "
                + "arriba desde la parte baja del inicio, un poco por encima del borde.");
        sheet.toggle("Activar el gesto", overlay && usage ? null : "Faltan permisos de los pasos de abajo",
                p.swipeEnabled, on -> {
                    p.swipeEnabled = on;
                    p.save();
                    SwipeService.sync(activity);
                });
        sheet.slider("Altura de la zona", Prefs.MIN_ZONE, Prefs.MAX_ZONE, p.swipeZone, v -> v + " dp",
                v -> p.swipeZone = v, () -> {
                    p.save();
                    SwipeService.zoneChanged();
                });
        sheet.note("Al volver al inicio verás la zona marcada un momento. Si tapa tus iconos de abajo, redúcela.");

        boolean ready = overlay && usage && p.swipeEnabled && !activity.isDefaultLauncher();
        sheet.row("Probar ahora", ready ? "Te lleva al inicio y marca la zona donde deslizar"
                : "Completa antes los pasos de abajo", null, null, v -> {
                    if (!ready) {
                        activity.toast("Aún falta algún paso");
                        return;
                    }
                    SwipeService.zoneChanged();
                    activity.goHome();
                });

        sheet.section("Pasos");
        int step = 1;
        sheet.row(step++ + ". Inicio del teléfono", activity.isDefaultLauncher()
                ? "Ahora el inicio es Cajón. Toca y elige el de tu teléfono." : "Listo",
                null, null, v -> activity.open(new Intent(Settings.ACTION_HOME_SETTINGS)));
        if (isXiaomi()) {
            sheet.row(step++ + ". Navegación por gestos",
                    "En Ajustes > Pantalla de inicio > Navegación del sistema, elige Gestos",
                    null, null, v -> activity.open(new Intent(Settings.ACTION_SETTINGS)));
        }
        sheet.row(step++ + ". Mostrar sobre otras apps", overlay ? "Listo" : "Toca, busca Cajón y permítelo",
                null, null, v -> activity.open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.fromParts("package", activity.getPackageName(), null))));
        sheet.row(step++ + ". Acceso al uso", usage ? "Listo" : "Para saber cuándo estás en el inicio",
                null, null, v -> requestUsageAccess());
        if (isXiaomi()) {
            sheet.row(step++ + ". Abrirse en segundo plano",
                    "Permite abrir o mostrar ventanas mientras se ejecuta en segundo plano",
                    null, null, v -> openXiaomiPermissions());
            sheet.row(step + ". Inicio automático", "Actívalo para que siga funcionando al reiniciar",
                    null, null, v -> openOwnInfo());
        }
        sheet.row("¿Dice que es un ajuste restringido?",
                "Intenta activarlo una vez. Luego entra aquí, toca los tres puntos y elige permitir ajustes "
                        + "restringidos.", null, null, v -> openOwnInfo());
    }

    private static boolean isXiaomi() {
        return "xiaomi".equalsIgnoreCase(Build.MANUFACTURER);
    }

    private void openXiaomiPermissions() {
        try {
            activity.startActivity(new Intent("miui.intent.action.APP_PERM_EDITOR")
                    .putExtra("extra_pkgname", activity.getPackageName()));
        } catch (RuntimeException e) {
            openOwnInfo();
        }
    }

    private void openOwnInfo() {
        activity.open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", activity.getPackageName(), null)));
    }

    private void rebuild(Sheet sheet) {
        prefs().save();
        activity.buildLayout();
        sheet.render();
    }

    private void requestUsageAccess() {
        activity.toast("Busca Cajón en la lista y permite el acceso");
        activity.open(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
    }

    @SuppressWarnings("deprecation")
    private void requestDefault() {
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager roles = activity.getSystemService(RoleManager.class);
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                try {
                    activity.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 1);
                    return;
                } catch (RuntimeException ignored) {
                    // Algunos fabricantes no incluyen este diálogo: se abre la pantalla de ajustes.
                }
            }
        }
        activity.open(new Intent(Settings.ACTION_HOME_SETTINGS));
    }

    // ---- Categorías ----

    private void openCategories() {
        show("Categorías", 0.85f, this::fillCategories);
    }

    private void fillCategories(Sheet sheet) {
        Prefs p = prefs();
        List<Categories.Category> list = p.categories;
        sheet.note("Toca una categoría para elegir sus apps. Las automáticas que estén vacías no aparecen en la barra.");
        for (int i = 0; i < list.size(); i++) {
            int index = i;
            Categories.Category c = list.get(i);
            int n = activity.count(c);
            LinearLayout buttons = new LinearLayout(activity);
            buttons.addView(sheet.iconButton(R.drawable.ic_up, "Subir " + c.name, i > 0, () -> {
                Collections.swap(list, index, index - 1);
                categoriesChanged(sheet);
            }));
            buttons.addView(sheet.iconButton(R.drawable.ic_down, "Bajar " + c.name, i < list.size() - 1, () -> {
                Collections.swap(list, index, index + 1);
                categoriesChanged(sheet);
            }));
            buttons.addView(sheet.iconButton(R.drawable.ic_edit, "Cambiar nombre de " + c.name, true, () ->
                    askName("Cambiar nombre", c.name, name -> {
                        c.name = name;
                        categoriesChanged(sheet);
                    })));
            buttons.addView(sheet.iconButton(R.drawable.ic_delete, "Eliminar " + c.name, true, () ->
                    confirm("¿Eliminar " + c.name + "?", "Las apps no se desinstalan.", "Eliminar", () -> {
                        list.remove(c);
                        categoriesChanged(sheet);
                    })));
            sheet.row(c.name, n == 1 ? "1 app" : n + " apps", null, buttons, v -> openPicker(c));
        }
        sheet.row("Nueva categoría", "Ponle nombre y elige sus apps", null, null, v ->
                askName("Nueva categoría", "", name -> {
                    Categories.Category c =
                            new Categories.Category(UUID.randomUUID().toString(), name, Categories.NONE);
                    list.add(c);
                    categoriesChanged(sheet);
                    openPicker(c);
                }));
        sheet.row("Restablecer categorías", "Vuelve a las automáticas", null, null, v ->
                confirm("¿Restablecer categorías?", "Se pierden las que creaste y tus cambios.", "Restablecer", () -> {
                    list.clear();
                    list.addAll(Categories.defaults());
                    categoriesChanged(sheet);
                }));
    }

    private void categoriesChanged(Sheet sheet) {
        prefs().save();
        activity.refreshAll();
        sheet.render();
    }

    /** Lista de apps con casilla para decidir cuáles van en la categoría. */
    private void openPicker(Categories.Category c) {
        show(c.name, 0.85f, sheet -> {
            for (AppEntry app : activity.store().apps) {
                CheckBox box = checkBox(c.contains(app));
                ImageView icon = new ImageView(activity);
                icon.setImageBitmap(app.icon);
                sheet.row(app.label, null, icon, box, v -> {
                    box.setChecked(!box.isChecked());
                    c.set(app, box.isChecked());
                    prefs().save();
                    activity.refreshAll();
                });
            }
        });
    }

    // ---- Menú de una app ----

    void openAppMenu(AppEntry app) {
        Sheet[] menu = new Sheet[1];
        menu[0] = show(app.label, 0.6f, sheet -> {
            sheet.row("Información de la app", null, null, null, v -> {
                menu[0].close();
                activity.openAppInfo(app);
            });
            sheet.row("Categorías", null, null, null, v -> {
                menu[0].close();
                openMembership(app);
            });
            sheet.row("Desinstalar", null, null, null, v -> {
                menu[0].close();
                activity.uninstall(app);
            });
        });
    }

    private void openMembership(AppEntry app) {
        show("Categorías de " + app.label, 0.7f, sheet -> {
            for (Categories.Category c : prefs().categories) {
                CheckBox box = checkBox(c.contains(app));
                sheet.row(c.name, null, null, box, v -> {
                    box.setChecked(!box.isChecked());
                    c.set(app, box.isChecked());
                    prefs().save();
                    activity.refreshAll();
                });
            }
        });
    }

    private CheckBox checkBox(boolean checked) {
        CheckBox box = new CheckBox(activity);
        box.setChecked(checked);
        box.setClickable(false);
        box.setFocusable(false);
        box.setButtonTintList(ColorStateList.valueOf(activity.style().ink(0.9f)));
        return box;
    }

    // ---- Diálogos ----

    private AlertDialog.Builder dialog(String title) {
        return new AlertDialog.Builder(activity, activity.style().dark
                ? R.style.DialogDark
                : R.style.DialogLight).setTitle(title);
    }

    private void confirm(String title, String message, String action, Runnable onYes) {
        dialog(title).setMessage(message)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton(action, (d, w) -> onYes.run())
                .show();
    }

    private void askName(String title, String current, Consumer<String> onName) {
        AlertDialog.Builder builder = dialog(title);
        EditText input = new EditText(builder.getContext());
        input.setText(current);
        input.setSelection(current.length());
        input.setHint("Nombre");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        FrameLayout box = new FrameLayout(builder.getContext());
        int side = activity.style().dp(20);
        box.setPadding(side, activity.style().dp(8), side, 0);
        box.addView(input, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        AlertDialog dialog = builder.setView(box)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty()) onName.accept(name);
                })
                .create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
        input.requestFocus();
    }
}
