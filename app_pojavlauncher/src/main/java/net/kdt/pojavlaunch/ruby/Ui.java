package net.kdt.pojavlaunch.ruby;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The colors and pieces of the desktop launcher. */
public final class Ui {
    public static final int BG = 0xFF131114;
    public static final int PANEL = 0xFF1B181D;
    public static final int LINE = 0xFF2C2830;
    public static final int TEXT = 0xFFF2EFF3;
    public static final int MUTED = 0xFF98919E;
    public static final int ACCENT = 0xFFF52E50;

    private static final ExecutorService WORK = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    interface Job<T> { T run() throws Exception; }
    interface Done<T> { void done(T result, String error); }

    static <T> void run(Job<T> job, Done<T> done) {
        WORK.execute(() -> {
            T result = null;
            String error = null;
            try {
                result = job.run();
            } catch (Exception e) {
                error = e.getMessage() == null ? "Something went wrong" : e.getMessage();
            }
            T value = result;
            String problem = error;
            MAIN.post(() -> done.done(value, problem));
        });
    }

    static int dp(Context c, int value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable box(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    public static void style(Button button, boolean primary) {
        Context c = button.getContext();
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, box(c, primary ? 0xFFBD1538 : LINE, 10));
        states.addState(new int[]{}, primary ? raised(c) : box(c, PANEL, 10));
        button.setBackground(states);
        button.setTextColor(TEXT);
        button.setAllCaps(false);
        button.setMinHeight(dp(c, 40));
        button.setMinimumHeight(dp(c, 40));
        button.setPadding(dp(c, 14), 0, dp(c, 14), 0);
    }

    /** The desktop's ruby button with its darker bottom edge. */
    private static android.graphics.drawable.Drawable raised(Context c) {
        android.graphics.drawable.LayerDrawable d = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{box(c, 0xFF9E1233, 10), box(c, 0xFFE0184A, 10)});
        d.setLayerInset(1, 0, 0, 0, dp(c, 3));
        return d;
    }

    static Button button(Context c, String label, boolean primary, View.OnClickListener click) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextSize(13);
        style(b, primary);
        b.setOnClickListener(click);
        return b;
    }

    static TextView text(Context c, String value, int size, int color) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    /** Adds a view with a margin around it. */
    static void add(LinearLayout parent, View child, int width, int height, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height, weight);
        int m = dp(parent.getContext(), 4);
        p.setMargins(m, m, m, m);
        parent.addView(child, p);
    }

    static void add(LinearLayout parent, View child) {
        add(parent, child, parent.getOrientation() == LinearLayout.VERTICAL ? ViewGroup.LayoutParams.MATCH_PARENT
                : ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0);
    }

    /** The front of a player, drawn from a skin file. */
    static Bitmap body(byte[] png, boolean slim) {
        Bitmap skin = BitmapFactory.decodeByteArray(png, 0, png.length);
        if (skin == null || skin.getWidth() < 64 || skin.getHeight() < 32) return null;
        boolean modern = skin.getHeight() >= skin.getWidth();
        int s = skin.getWidth() / 64;
        int arm = slim ? 3 : 4;
        Bitmap out = Bitmap.createBitmap(16, 32, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        part(canvas, skin, s, 8, 8, 8, 8, 4, 0);
        part(canvas, skin, s, 20, 20, 8, 12, 4, 8);
        part(canvas, skin, s, 44, 20, arm, 12, 4 - arm, 8);
        part(canvas, skin, s, modern ? 36 : 44, modern ? 52 : 20, arm, 12, 12, 8);
        part(canvas, skin, s, 4, 20, 4, 12, 4, 20);
        part(canvas, skin, s, modern ? 20 : 4, modern ? 52 : 20, 4, 12, 8, 20);
        part(canvas, skin, s, 40, 8, 8, 8, 4, 0);
        if (modern) {
            part(canvas, skin, s, 20, 36, 8, 12, 4, 8);
            part(canvas, skin, s, 44, 36, arm, 12, 4 - arm, 8);
            part(canvas, skin, s, 52, 52, arm, 12, 12, 8);
            part(canvas, skin, s, 4, 36, 4, 12, 4, 20);
            part(canvas, skin, s, 4, 52, 4, 12, 8, 20);
        }
        // Scaled here without smoothing, so the pixels stay sharp
        return Bitmap.createScaledBitmap(out, 256, 512, false);
    }

    private static void part(Canvas canvas, Bitmap skin, int s, int x, int y, int w, int h, int toX, int toY) {
        canvas.drawBitmap(skin, new Rect(x * s, y * s, (x + w) * s, (y + h) * s), new Rect(toX, toY, toX + w, toY + h), new Paint());
    }
}
