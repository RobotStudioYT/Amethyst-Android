package net.kdt.pojavlaunch.fragments;

import static net.kdt.pojavlaunch.Tools.dialogOnUiThread;
import static net.kdt.pojavlaunch.Tools.hasMods;
import static net.kdt.pojavlaunch.Tools.hasNoOnlineProfileDialog;
import static net.kdt.pojavlaunch.Tools.hasOnlineProfile;
import static net.kdt.pojavlaunch.Tools.openPath;
import static net.kdt.pojavlaunch.Tools.runOnUiThread;
import static net.kdt.pojavlaunch.Tools.shareLog;

import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageButton;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.kdt.mcgui.mcVersionSpinner;

import net.kdt.pojavlaunch.CustomControlsActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.modloaders.LWJGL3ifyUtils;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.ruby.Home;
import net.kdt.pojavlaunch.ruby.ModsPage;
import net.kdt.pojavlaunch.ruby.ShotsPage;
import net.kdt.pojavlaunch.ruby.SkinsPage;
import net.kdt.pojavlaunch.ruby.Ui;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.util.List;

public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";

    private mcVersionSpinner mVersionSpinner;
    private FrameLayout mBanner;

    public MainMenuFragment(){
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        LinearLayout rail = (LinearLayout) view.findViewById(R.id.ruby_rail);
        mBanner = (FrameLayout) view.findViewById(R.id.ruby_banner);
        net.kdt.pojavlaunch.ruby.Fx.glow(item(rail, "Extra", v -> Tools.swapFragment(requireActivity(), net.kdt.pojavlaunch.ruby.ExtraPage.class, "ExtraPage", null)));
        item(rail, "Library", v -> Tools.swapFragment(requireActivity(), ProfileTypeSelectFragment.class, ProfileTypeSelectFragment.TAG, null));
        item(rail, "Versions", v -> mVersionSpinner.openProfileEditor(requireActivity()));
        item(rail, "Folders", v -> folders());
        item(rail, "Settings", v -> Tools.swapFragment(requireActivity(), net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceFragment.class, "SETTINGS_FRAGMENT", null));
        page(rail, "Skins", SkinsPage.class);
        page(rail, "Discover", ModsPage.class);
        page(rail, "Screenshots", ShotsPage.class);
        item(rail, "Game folder", v -> {
            if (Tools.isDemoProfile(v.getContext())){ // Say a different message when on demo profile since they might see the hidden demo folder
                hasNoOnlineProfileDialog(getActivity(), getString(R.string.demo_unsupported), getString(R.string.change_account));
            } else if (!hasOnlineProfile()) { // Otherwise display the generic pop-up to log in
                hasNoOnlineProfileDialog(requireActivity());
            } else openPath(v.getContext(), getCurrentProfileDirectory(), false);
        });
        item(rail, "Controls", v -> startActivity(new Intent(requireContext(), CustomControlsActivity.class)));
        Button jar = item(rail, "Run .jar", v -> {
            if (hasOnlineProfile()) runInstallerWithConfirmation(false);
            else hasNoOnlineProfileDialog(requireActivity());
        });
        jar.setOnLongClickListener(v -> {
            if (hasOnlineProfile()) runInstallerWithConfirmation(true);
            return true;
        });
        item(rail, "Share logs", v -> shareLog(requireContext()));

        ImageButton mEditProfileButton = (ImageButton) view.findViewById(R.id.edit_profile_button);
        Button mPlayButton = (Button) view.findViewById(R.id.play_button);
        mVersionSpinner = (mcVersionSpinner) view.findViewById(R.id.mc_version_spinner);

        mEditProfileButton.setOnClickListener(v -> mVersionSpinner.openProfileEditor(requireActivity()));

        mPlayButton.setOnClickListener(v -> {
            if (Tools.hasMods("sodium") && !(LauncherPreferences.DEFAULT_PREF.getBoolean("sodium_override", false))) {
                AlertDialog sodiumWarningDialog = new AlertDialog.Builder(requireContext())
                        .setTitle(R.string.sodium_warning_title)
                        .setMessage(R.string.sodium_warning_message)
                        .setNeutralButton(R.string.delete_sodium, (d,w)-> {
                            Tools.deleteSodiumMods();
                            ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
                        })
                        .create();
                sodiumWarningDialog.show();
            } else ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
        });

        Ui.style(mPlayButton, true);
        net.kdt.pojavlaunch.ruby.Fx.shine(mPlayButton);
    }

    private void folders() {
        String[] names = {"Mods", "Resource packs", "Shader packs", "Screenshots", "Worlds", "Logs"};
        String[] dirs = {"mods", "resourcepacks", "shaderpacks", "screenshots", "saves", "logs"};
        new AlertDialog.Builder(requireContext()).setTitle("Folders").setItems(names, (dialog, i) -> {
            java.io.File folder = new java.io.File(getCurrentProfileDirectory(), dirs[i]);
            folder.mkdirs();
            openPath(requireContext(), folder, false);
        }).show();
    }

    private Button item(LinearLayout rail, String label, View.OnClickListener click) {
        Button button = new Button(rail.getContext());
        button.setText(label);
        button.setTextSize(12);
        Ui.style(button, !"Extra".equals(label));
        net.kdt.pojavlaunch.ruby.Fx.icon(button, label);
        button.setOnClickListener(click);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.rightMargin = 8;
        rail.addView(button, params);
        return button;
    }

    private void page(LinearLayout rail, String label, Class<? extends Fragment> page) {
        item(rail, label, v -> Tools.swapFragment(requireActivity(), page, page.getSimpleName(), null));
    }

    private File getCurrentProfileDirectory() {
        String currentProfile = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, null);
        if(!Tools.isValidString(currentProfile)) return new File(Tools.DIR_GAME_NEW);
        LauncherProfiles.load();
        MinecraftProfile profileObject = LauncherProfiles.mainProfileJson.profiles.get(currentProfile);
        if(profileObject == null) return new File(Tools.DIR_GAME_NEW);
        return Tools.getGameDirPath(profileObject);
    }

    @Override
    public void onResume() {
        super.onResume();
        mVersionSpinner.reloadProfiles();
        Home.banner(mBanner);
    }

    private void runInstallerWithConfirmation(boolean isCustomArgs) {
        if (ProgressKeeper.getTaskCount() == 0)
            Tools.installMod(requireActivity(), isCustomArgs);
        else
            Toast.makeText(requireContext(), R.string.tasks_ongoing, Toast.LENGTH_LONG).show();
    }
}
