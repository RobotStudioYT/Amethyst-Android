package net.kdt.pojavlaunch.ruby;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Base64;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import net.kdt.pojavlaunch.value.MinecraftAccount;

/** 3D player wearing the chosen cape. */
public final class CapeView extends WebView {
    private String skin, cape;
    private boolean ready;

    public CapeView(Context c, MinecraftAccount account) {
        super(c);
        getSettings().setJavaScriptEnabled(true);
        setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) { ready = true; draw(); }
        });
        loadUrl("file:///android_asset/ruby/cape.html");
        Ui.run(() -> Home.skin(account), (String data, String error) -> {
            skin = data == null ? Home.fallback() : data;
            draw();
        });
    }

    void show(String id) {
        if (id == null || id.isEmpty()) { cape = null; draw(); return; }
        Ui.run(() -> "data:image/png;base64," + Base64.encodeToString(
                Net.bytes(Site.URL + "/cosmetics/preview/" + id + ".png"), Base64.NO_WRAP), (String data, String error) -> {
            cape = data;
            draw();
        });
    }

    private void draw() {
        if (ready && skin != null && isAttachedToWindow())
            evaluateJavascript("cape('" + skin + "'," + (cape == null ? "null" : "'" + cape + "'") + ")", null);
    }

    /** The visible side of a cape texture, for the pick list. */
    static Bitmap front(Bitmap full) {
        if (full == null || full.getWidth() % 64 != 0) return full;
        int u = full.getWidth() / 64;
        return Bitmap.createScaledBitmap(Bitmap.createBitmap(full, u, u, 10 * u, 16 * u), 100, 160, false);
    }
}
