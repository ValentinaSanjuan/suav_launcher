package co.valentina.cajon;

import android.content.ComponentName;
import android.graphics.Bitmap;
import android.os.UserHandle;

/** Una aplicación instalada que se puede abrir. */
final class AppEntry {
    final String key;          // identificador estable: componente + perfil
    final String pkg;
    final String label;
    final boolean mainUser;    // falso en apps del perfil de trabajo
    final int group;           // grupo automático, ver Categories
    final ComponentName component;
    final UserHandle user;
    volatile Bitmap icon;      // se carga en segundo plano

    AppEntry(String key, String pkg, String label, boolean mainUser, int group,
             ComponentName component, UserHandle user) {
        this.key = key;
        this.pkg = pkg;
        this.label = label;
        this.mainUser = mainUser;
        this.group = group;
        this.component = component;
        this.user = user;
    }
}
