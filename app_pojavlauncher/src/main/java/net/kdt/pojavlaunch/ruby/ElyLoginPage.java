package net.kdt.pojavlaunch.ruby;

import android.content.Context;
import android.text.InputType;
import android.widget.EditText;

import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;

public class ElyLoginPage extends Page {
    @Override protected String title() { return "Ely.by"; }

    @Override protected void build(Context c) {
        EditText user = field(c, "Email or username", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = field(c, "Password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText code = field(c, "Two-factor code (if enabled)", InputType.TYPE_CLASS_NUMBER);
        Ui.add(content, Ui.button(c, "Sign in", true, v -> {
            status("Signing in...");
            String name = user.getText().toString().trim(), pass = password.getText().toString(), two = code.getText().toString().trim();
            Ui.run(() -> {
                return Ely.signIn(name, pass, two);
            }, (String ok, String error) -> {
                if (ok == null) { status(error); return; }
                status("Signed in");
                if (getActivity() == null) return;
                // The account spinner reloads and selects the saved account
                ExtraCore.setValue(ExtraConstants.MOJANG_LOGIN_TODO, new String[]{ok, "ely"});
                getActivity().onBackPressed();
            });
        }));
    }

    private EditText field(Context c, String hint, int type) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setInputType(type);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.MUTED);
        Ui.add(content, e);
        return e;
    }
}
