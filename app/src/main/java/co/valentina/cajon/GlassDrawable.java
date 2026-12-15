package co.valentina.cajon;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Fondo de cristal: desenfoca la lista, la tiñe con el tono elegido y añade un brillo y un borde finos. */
final class GlassDrawable extends Drawable {
    private final View bar;
    private final ContentFrame content;
    private final Style style;
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path shape = new Path();
    private RenderNode blurred;

    GlassDrawable(View bar, ContentFrame content, Style style) {
        this.bar = bar;
        this.content = content;
        this.style = style;
        tint.setColor(style.glass());
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1);
    }

    @Override protected void onBoundsChange(Rect b) {
        // Medio píxel hacia dentro para que el borde de un píxel quede nítido.
        box.set(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);
        float r = box.height() / 2f;
        shape.reset();
        shape.addRoundRect(box, r, r, Path.Direction.CW);
        // Luz que entra por arriba, como en el canto de un vidrio.
        sheen.setShader(new LinearGradient(0, box.top, 0, box.bottom,
                new int[]{Style.alpha(0xFFFFFF, style.dark ? 0.13f : 0.42f), Style.alpha(0xFFFFFF, 0.02f)},
                null, Shader.TileMode.CLAMP));
        border.setShader(new LinearGradient(0, box.top, 0, box.bottom,
                new int[]{style.dark ? Style.alpha(0xFFFFFF, 0.42f) : style.ink(0.20f),
                        style.dark ? Style.alpha(0xFFFFFF, 0.12f) : style.ink(0.12f)},
                null, Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas canvas) {
        if (box.isEmpty()) return;
        if (ContentFrame.BLUR && canvas.isHardwareAccelerated()) drawBlur(canvas);
        float r = box.height() / 2f;
        canvas.drawRoundRect(box, r, r, tint);
        canvas.drawRoundRect(box, r, r, sheen);
        canvas.drawRoundRect(box, r, r, border);
    }

    private void drawBlur(Canvas canvas) {
        if (blurred == null) {
            blurred = new RenderNode("cajon-cristal");
            float radius = style.dp(14);
            blurred.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        }
        Rect b = getBounds();
        blurred.setPosition(0, 0, b.width(), b.height());
        RecordingCanvas recording = blurred.beginRecording();
        try {
            content.drawBehind(recording, bar);
        } finally {
            blurred.endRecording();
        }
        canvas.save();
        canvas.clipPath(shape);
        canvas.drawRenderNode(blurred);
        canvas.restore();
    }

    @Override public void getOutline(Outline outline) {
        Rect b = getBounds();
        outline.setRoundRect(b, b.height() / 2f);
        outline.setAlpha(0);
    }

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter filter) {}

    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
