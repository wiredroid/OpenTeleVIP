package com.my.televip.Drawable;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * OpenTeleVIP's original emblem: a cyan-indigo rounded shield with a geometric paper plane.
 * Drawn in code so it renders identically inside every Telegram client without module resources.
 */
public class AppIconDrawable extends Drawable {

    /** Base tile color used by client settings rows. */
    public static final int TILE_COLOR = 0xFF0EA5E9;

    private final Path shield = new Path();
    private final Path plane = new Path();
    private final Path wingFold = new Path();

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shieldFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shieldStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint planeFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint foldFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int alpha = 255;

    public AppIconDrawable() {
        // 108-unit viewport coordinates matching res/drawable/ic_launcher_foreground.xml
        shield.moveTo(54, 18);
        shield.lineTo(82, 28);
        shield.lineTo(82, 54);
        shield.cubicTo(82, 71, 69.5f, 84, 54, 90);
        shield.cubicTo(38.5f, 84, 26, 71, 26, 54);
        shield.lineTo(26, 28);
        shield.close();

        plane.moveTo(35, 55);
        plane.lineTo(73, 39);
        plane.lineTo(63, 72);
        plane.lineTo(52.5f, 59.5f);
        plane.close();

        wingFold.moveTo(52.5f, 59.5f);
        wingFold.lineTo(73, 39);
        wingFold.lineTo(48, 57);
        wingFold.close();

        shieldFill.setStyle(Paint.Style.FILL);
        shieldFill.setColor(0x28FFFFFF);

        shieldStroke.setStyle(Paint.Style.STROKE);
        shieldStroke.setColor(0xFFFFFFFF);
        shieldStroke.setStrokeWidth(4.5f);
        shieldStroke.setStrokeJoin(Paint.Join.ROUND);

        planeFill.setStyle(Paint.Style.FILL);
        planeFill.setColor(0xFFFFFFFF);

        foldFill.setStyle(Paint.Style.FILL);
        foldFill.setColor(0xFFBAE6FD);
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        bgPaint.setShader(new LinearGradient(
                0, 0, 108, 108,
                0xFF0EA5E9, 0xFF4F46E5,
                Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float side = Math.min(b.width(), b.height());
        if (side <= 0) return;

        float scale = side / 108f;
        canvas.save();
        canvas.translate(b.exactCenterX() - side / 2f, b.exactCenterY() - side / 2f);
        canvas.scale(scale, scale);

        bgPaint.setAlpha(alpha);
        canvas.drawRoundRect(new RectF(0, 0, 108, 108), 26, 26, bgPaint);

        shieldFill.setAlpha(Math.round(alpha * 0.16f));
        shieldStroke.setAlpha(alpha);
        planeFill.setAlpha(alpha);
        foldFill.setAlpha(alpha);

        canvas.drawPath(shield, shieldFill);
        canvas.drawPath(shield, shieldStroke);
        canvas.drawPath(plane, planeFill);
        canvas.drawPath(wingFold, foldFill);

        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        bgPaint.setColorFilter(colorFilter);
        shieldFill.setColorFilter(colorFilter);
        shieldStroke.setColorFilter(colorFilter);
        planeFill.setColorFilter(colorFilter);
        foldFill.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @SuppressWarnings("deprecation")
    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
