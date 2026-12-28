package net.kdt.pojavlaunch.ruby;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.Button;

import androidx.core.graphics.PathParser;

/** Desktop icons for the top bar and the moving shine on Play. */
public final class Fx {
    private static String path(String label) {
        switch (label) {
            case "Extra": return "M12 3l2.6 5.6 6 .7 -4.5 4.1 1.2 6 -5.3 -3 -5.3 3 1.2 -6L3.4 9.3l6 -.7z";
            case "Library": return "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z";
            case "Versions": return "M12 2l9 5v10l-9 5 -9 -5V7zM3 7l9 5 9 -5M12 12v10";
            case "Discover": return "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0 -14zM16 16l5 5";
            case "Skins": return "M8 3h8v8H8zM4 21v-3a4 4 0 0 1 4 -4h8a4 4 0 0 1 4 4v3";
            case "Screenshots": return "M3 8h4l2 -3h6l2 3h4v11H3zM12 10a3 3 0 1 0 0 6 3 3 0 0 0 0 -6z";
            case "Folders": return "M3 6a2 2 0 0 1 2 -2h4l3 3h7a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2z";
            case "Settings": return "M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M16 4v4M10 10v4M18 16v4";
            case "Controls": return "M7 7h10a5 5 0 0 1 0 10c-2 0 -3 -2 -5 -2s-3 2 -5 2A5 5 0 0 1 7 7zM8 10v4M6 12h4M16 12h.01";
            case "Run .jar": return "M12 16V4M7 9l5 -5 5 5M5 20h14";
            case "Share logs": return "M6 3h8l4 4v14H6zM14 3v4h4M9 12h6M9 16h6";
            default: return null;
        }
    }

    public static void icon(Button button, String label) {
        String data = path(label);
        if (data == null) return;
        float d = button.getResources().getDisplayMetrics().density;
        Path shape = PathParser.createPathFromPathData(data);
        Matrix m = new Matrix();
        m.setScale(18 * d / 24, 18 * d / 24);
        shape.transform(m);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * d);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(Ui.TEXT);
        Drawable icon = new Simple() {
            @Override public void draw(Canvas canvas) {
                canvas.save();
                canvas.translate(getBounds().left, getBounds().top);
                canvas.drawPath(shape, paint);
                canvas.restore();
            }
        };
        icon.setBounds(0, 0, (int) (18 * d), (int) (18 * d));
        button.setCompoundDrawables(icon, null, null, null);
        button.setCompoundDrawablePadding((int) (6 * d));
    }

    public static void shine(View view) {
        if (Build.VERSION.SDK_INT < 23) return;
        final float[] at = {0};
        Paint paint = new Paint();
        Drawable shine = new Simple() {
            @Override public void draw(Canvas canvas) {
                float w = getBounds().width(), h = getBounds().height(), band = w * 0.18f;
                float x = at[0] * (w + 2 * band) * 1.6f - band;
                paint.setShader(new LinearGradient(x - band, 0, x + band, h,
                        new int[]{0x00FFFFFF, 0x66FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
                canvas.drawRect(getBounds(), paint);
            }
        };
        view.setForeground(shine);
        ValueAnimator loop = ValueAnimator.ofFloat(0, 1);
        loop.setDuration(2600);
        loop.setRepeatCount(ValueAnimator.INFINITE);
        loop.setInterpolator(new LinearInterpolator());
        loop.addUpdateListener(a -> { at[0] = (float) a.getAnimatedValue(); shine.invalidateSelf(); });
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { loop.start(); }
            @Override public void onViewDetachedFromWindow(View v) { loop.cancel(); }
        });
        if (view.isAttachedToWindow()) loop.start();
    }

    /** The desktop's blue and white light circling the Extra button. */
    public static void glow(View view) {
        if (Build.VERSION.SDK_INT < 23) return;
        float d = view.getResources().getDisplayMetrics().density;
        final float[] angle = {0};
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.5f * d);
        Matrix turn = new Matrix();
        Drawable ring = new Simple() {
            @Override public void draw(Canvas canvas) {
                RectF r = new RectF(getBounds());
                r.inset(2 * d, 2 * d);
                SweepGradient light = new SweepGradient(r.centerX(), r.centerY(),
                        new int[]{0xFF1D4ED8, 0xFF3B82F6, Color.WHITE, 0xFF3B82F6, 0xFF1D4ED8, 0xFF3B82F6, Color.WHITE, 0xFF3B82F6, 0xFF1D4ED8}, null);
                turn.setRotate(angle[0], r.centerX(), r.centerY());
                light.setLocalMatrix(turn);
                paint.setShader(light);
                canvas.drawRoundRect(r, 11 * d, 11 * d, paint);
            }
        };
        view.setForeground(ring);
        ValueAnimator spin = ValueAnimator.ofFloat(0, 360);
        spin.setDuration(2400);
        spin.setRepeatCount(ValueAnimator.INFINITE);
        spin.setInterpolator(new LinearInterpolator());
        spin.addUpdateListener(a -> { angle[0] = (float) a.getAnimatedValue(); ring.invalidateSelf(); });
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { spin.start(); }
            @Override public void onViewDetachedFromWindow(View v) { spin.cancel(); }
        });
        if (view.isAttachedToWindow()) spin.start();
    }

    private abstract static class Simple extends Drawable {
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
