# Cajón

Launcher para Android 8.0 o superior, tipo cajón de aplicaciones. Está hecho en Java con las API propias de Android, sin librerías externas.

## Generar el APK en GitHub

1. Crea un repositorio y sube **el contenido** de esta carpeta. `gradlew` y `app` deben quedar en la raíz del repositorio.
2. En GitHub elige **Add file > Create new file**, escribe `.github/workflows/apk.yml` como nombre, pega el contenido de `apk.yml` y guarda con **Commit changes**. Si ya está en el repositorio, salta este paso.
3. Abre la pestaña **Actions** y espera a que termine "Generar APK".
4. Abre **Releases** y descarga `CajonLauncher.apk`. También queda en la ejecución de Actions, dentro de un .zip.

Cada cambio que subas genera una versión nueva que se instala encima de la anterior.

## Abrirlo deslizando

Cajón funciona encima de la pantalla de inicio del teléfono, sin reemplazarla. Abre Cajón, toca la tuerca y entra en **Deslizar para abrir**: ahí están los permisos que hacen falta.

## Usarlo como pantalla de inicio

Es opcional: tuerca > **Launcher predeterminado**. En Xiaomi, Redmi y POCO el sistema cambia los gestos por botones mientras el inicio sea de otra app.

## Dónde está cada cosa

| Archivo (`app/src/main/java/co/valentina/cajon`) | Qué hace |
|---|---|
| `LauncherActivity` | Pantalla principal: une la cuadrícula, la barra y los paneles |
| `SwipeService` | Detecta el deslizamiento hacia arriba sobre el inicio del teléfono |
| `StartReceiver` | Reactiva el gesto al reiniciar el teléfono |
| `DrawerFrame` | Cierra el cajón al deslizar hacia abajo |
| `AppGrid`, `AppCell` | Cuadrícula vertical u horizontal y cada icono |
| `ContentFrame`, `GlassDrawable` | Cristal de las barras: desenfoca la lista que pasa por debajo (Android 12 o superior) |
| `SearchBar`, `Search` | Barra de búsqueda y orden de los resultados |
| `CategoryBar` | Barra de categorías con la tuerca |
| `SettingsPanels`, `Sheet` | Ajustes, editor de categorías y menú de cada app |
| `Suggestions` | Elige las apps sugeridas |
| `Categories` | Categorías y clasificación automática |
| `AppStore` | Lee las apps, sus iconos y el uso reciente |
| `Style` | Tonos, transparencia, bordes y tipografía |
| `Prefs` | Ajustes guardados |

## Firma

`app/firma.jks` y su clave están dentro del proyecto para que las actualizaciones se instalen sin desinstalar la app. Si el repositorio es público, cualquiera podría firmar una app con ella, así que para publicar en Google Play crea otra firma y no la subas.
