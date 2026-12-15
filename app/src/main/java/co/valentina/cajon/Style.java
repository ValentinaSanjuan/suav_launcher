package co.valentina.cajon;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.util.TypedValue;

/** Colores y medidas que salen del tono y la transparencia elegidos. */
final class Style {
    static final String[] TONE_NAMES = {"Negro", "Grafito", "Medianoche", "Blanco", "Perla", "Arena"};
    static final int[] TONES = {0xFF000000, 0xFF1C1D20, 0xFF0B1324, 0xFFFFFFFF, 0xFFEEF0F3, 0xFFF3EDE3};

    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private final Context context;
    final int tone;
    final boolean dark;
    final int transparency;
    private final int glassTransparency;

    Style(Context context, Prefs prefs) {
        this.context = context;
        tone = TONES[prefs.tone];
        dark = isDark(tone);
        transparency = prefs.transparency;
        glassTransparency = prefs.glass;
    }

    static boolean isDark(int color) {
        return Color.red(color) * 0.299 + Color.green(color) * 0.587 + Color.blue(color) * 0.114 < 128;
    }

    static int alpha(int color, float alpha) {
        return (color & 0x00FFFFFF) | (Math.round(alpha * 255) << 24);
    }

    /** Fondo del launcher. */
    int background() {
        return alpha(tone, (100 - transparency) / 100f);
    }

    /** Color del texto y los iconos de la interfaz, con la opacidad indicada. */
    int ink(float alpha) {
        return alpha(dark ? 0xFFFFFF : 0x15171A, alpha);
    }

    /** Tono ligeramente elevado para la barra y los paneles. */
    int surface() {
        int target = dark ? 0xFFFFFFFF : 0xFF000000;
        float f = dark ? 0.08f : 0.02f;
        return Color.rgb(mix(Color.red(tone), Color.red(target), f),
                mix(Color.green(tone), Color.green(target), f),
                mix(Color.blue(tone), Color.blue(target), f));
    }

    /** Tinte del cristal: el tono elegido, un poco más claro, con la transparencia de las barras. */
    int glass() {
        float f = dark ? 0.16f : 0.45f;
        int color = Color.rgb(mix(Color.red(tone), 255, f), mix(Color.green(tone), 255, f),
                mix(Color.blue(tone), 255, f));
        float opacity = (100 - glassTransparency) / 100f;
        // Sin desenfoque (antes de Android 12) hace falta más tinte para que el texto se lea.
        return alpha(color, ContentFrame.BLUR ? opacity : Math.max(0.78f, opacity));
    }

    /** Halo del tono detrás de los nombres: crece con la transparencia para que siempre se lean. */
    int labelHalo() {
        return alpha(tone, Math.min(0.85f, transparency / 100f * 1.1f));
    }

    private static int mix(int a, int b, float f) {
        return Math.round(a + (b - a) * f);
    }

    /** Rectángulo redondeado con borde de un solo píxel. */
    GradientDrawable hairlineBox(int fill, float radius) {
        GradientDrawable d = box(fill, radius);
        d.setStroke(1, ink(0.24f));
        return d;
    }

    GradientDrawable box(int fill, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radius);
        return d;
    }

    /** Respuesta al toque, recortada con esquinas redondeadas. */
    RippleDrawable ripple(int fill, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(ink(0.14f)),
                fill == 0 ? null : box(fill, radius), box(0xFFFFFFFF, radius));
    }

    int dp(float value) {
        return dp(context, value);
    }

    static int dp(Context c, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, c.getResources().getDisplayMetrics()));
    }

    static float sp(Context c, float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, value, c.getResources().getDisplayMetrics());
    }
}
