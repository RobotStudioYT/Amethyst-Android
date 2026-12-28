package net.kdt.pojavlaunch.fragments;

import static net.kdt.pojavlaunch.Tools.hasNoOnlineProfileDialog;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

public class SelectAuthFragment extends Fragment {
    public static final String TAG = "AUTH_SELECT_FRAGMENT";

    public SelectAuthFragment(){
        super(R.layout.fragment_select_auth_method);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Button mMicrosoftButton = view.findViewById(R.id.button_microsoft_authentication);
        Button mLocalButton = view.findViewById(R.id.button_local_authentication);

        view.findViewById(R.id.button_ely_authentication).setOnClickListener(v -> Tools.swapFragment(requireActivity(), net.kdt.pojavlaunch.ruby.ElyLoginPage.class, "ElyLoginPage", null));
        logo(mMicrosoftButton, R.drawable.ruby_microsoft);
        logo(view.<android.widget.Button>findViewById(R.id.button_ely_authentication), R.drawable.ruby_ely);
        mMicrosoftButton.setOnClickListener(v -> Tools.swapFragment(requireActivity(), MicrosoftLoginFragment.class, MicrosoftLoginFragment.TAG, null));
        mLocalButton.setOnClickListener(v -> hasNoOnlineProfileDialog(requireActivity(), () -> Tools.swapFragment(requireActivity(), LocalLoginFragment.class, LocalLoginFragment.TAG, null)));
    }

    private void logo(android.widget.Button button, int res) {
        android.graphics.drawable.Drawable icon = androidx.core.content.ContextCompat.getDrawable(button.getContext(), res);
        int size = (int) (24 * getResources().getDisplayMetrics().density);
        icon.setBounds(0, 0, size, size);
        button.setCompoundDrawables(icon, null, null, null);
        button.setPadding(size, button.getPaddingTop(), size, button.getPaddingBottom());
    }
}
