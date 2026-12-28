package net.kdt.pojavlaunch.ruby;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;

import java.io.File;

/** A scrolling page with a title and a status line. */
public abstract class Page extends Fragment {
    protected LinearLayout content;
    private TextView status;

    protected abstract String title();

    protected abstract void build(Context context);

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        Context c = inflater.getContext();
        ScrollView scroll = new ScrollView(c);
        scroll.setBackgroundColor(Ui.BG);
        content = Ui.column(c);
        int pad = Ui.dp(c, 12);
        content.setPadding(pad, pad, pad, pad);
        scroll.addView(content);
        Ui.add(content, Ui.text(c, title(), 22, Ui.TEXT));
        status = Ui.text(c, "", 12, Ui.MUTED);
        Ui.add(content, status);
        build(c);
        return scroll;
    }

    protected void status(String text) {
        status.setText(text == null ? "" : text);
    }

    /** The signed in Microsoft account, or null. */
    static MinecraftAccount account(Context context) {
        MinecraftAccount a = PojavProfile.getCurrentProfileContent(context, null);
        return a == null || a.isLocal() || a.isDemo() ? null : a;
    }

    static File gameDir() {
        try {
            LauncherProfiles.load();
            return Tools.getGameDirPath(LauncherProfiles.getCurrentProfile());
        } catch (RuntimeException e) {
            return new File(Tools.DIR_GAME_NEW);
        }
    }
}
