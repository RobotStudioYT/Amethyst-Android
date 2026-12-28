package net.kdt.pojavlaunch.ruby;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;

import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Modrinth search and install for the selected profile. */
public class ModsPage extends Page {
    private static final String API = "https://api.modrinth.com/v2";

    private String version, versionId, kind = "mod";
    private File home;
    private EditText query;
    private LinearLayout results;
    private int search;

    @Override
    protected String title() { return "Discover"; }

    @Override
    protected void build(Context c) {
        home = gameDir();
        try {
            versionId = LauncherProfiles.getCurrentProfile().lastVersionId;
        } catch (RuntimeException e) {
            versionId = null;
        }
        version = RubyGame.gameVersion(versionId);
        if (version == null) {
            status("Pick a profile with a specific version on the home page first.");
            return;
        }
        LinearLayout kinds = Ui.row(c);
        Ui.add(content, kinds);
        String[][] all = {{"mod", "Mods"}, {"resourcepack", "Resource packs"}, {"shader", "Shaders"}};
        Button[] buttons = new Button[all.length];
        for (int i = 0; i < all.length; i++) {
            String id = all[i][0];
            buttons[i] = Ui.button(c, all[i][1], id.equals(kind), v -> {
                kind = id;
                for (int j = 0; j < all.length; j++) Ui.style(buttons[j], all[j][0].equals(kind));
                search();
            });
            Ui.add(kinds, buttons[i]);
        }
        LinearLayout bar = Ui.row(c);
        Ui.add(content, bar);
        query = new EditText(c);
        query.setHint("Search Modrinth");
        query.setHintTextColor(Ui.MUTED);
        query.setTextColor(Ui.TEXT);
        query.setInputType(InputType.TYPE_CLASS_TEXT);
        Ui.add(bar, query, 0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        Ui.add(bar, Ui.button(c, "Search", true, v -> search()));
        results = Ui.column(c);
        Ui.add(content, results);
        search();
    }

    private void search() {
        int current = ++search;
        String type = kind;
        String text = query.getText().toString();
        status("Searching for Minecraft " + version + "...");
        results.removeAllViews();
        Ui.run(() -> {
            JSONArray facets = new JSONArray()
                    .put(new JSONArray().put("project_type:" + type))
                    .put(new JSONArray().put("versions:" + version));
            if (type.equals("mod")) facets.put(new JSONArray().put("categories:fabric"));
            return Net.json(API + "/search?limit=20&query=" + URLEncoder.encode(text, "UTF-8")
                    + "&facets=" + URLEncoder.encode(facets.toString(), "UTF-8")).getJSONArray("hits");
        }, (hits, error) -> {
            if (!isAdded() || current != search) return;
            status(error != null ? error : hits.length() == 0 ? "Nothing found" : "Minecraft " + version);
            for (int i = 0; hits != null && i < hits.length(); i++) row(hits.optJSONObject(i), type);
        });
    }

    private void row(JSONObject hit, String type) {
        Context c = results.getContext();
        LinearLayout row = Ui.row(c);
        row.setBackground(Ui.box(c, Ui.PANEL, 12));
        Ui.add(results, row);
        ImageView icon = new ImageView(c);
        Ui.add(row, icon, Ui.dp(c, 44), Ui.dp(c, 44), 0);
        String url = hit.optString("icon_url");
        if (url.startsWith("https://")) Ui.run(() -> {
            byte[] data = Net.bytes(url);
            return BitmapFactory.decodeByteArray(data, 0, data.length);
        }, (image, error) -> icon.setImageBitmap(image));
        LinearLayout words = Ui.column(c);
        Ui.add(row, words, 0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        words.addView(Ui.text(c, hit.optString("title"), 14, Ui.TEXT));
        words.addView(Ui.text(c, hit.optString("description"), 11, Ui.MUTED));
        Button get = Ui.button(c, "Install", true, null);
        get.setOnClickListener(v -> {
            get.setEnabled(false);
            get.setText("...");
            Ui.run(() -> install(hit.getString("project_id"), type), (count, error) -> {
                if (!isAdded()) return;
                get.setText(count == null ? "Install" : "Installed");
                get.setEnabled(count == null);
                boolean needsFabric = type.equals("mod") && !versionId.toLowerCase(Locale.ROOT).contains("fabric");
                status(count == null ? error : needsFabric ? "Installed. Play a Fabric profile to use mods." : "Installed");
            });
        });
        Ui.add(row, get);
    }

    /** Installs a project and everything it requires. */
    private int install(String first, String firstKind) throws Exception {
        ArrayDeque<String[]> queue = new ArrayDeque<>();
        queue.add(new String[]{first, firstKind});
        Set<String> seen = new HashSet<>();
        int count = 0;
        while (!queue.isEmpty()) {
            String[] next = queue.poll();
            if (!seen.add(next[0]) || !next[0].matches("[A-Za-z0-9_-]+")) continue;
            String url = API + "/project/" + next[0] + "/version?game_versions=" + URLEncoder.encode("[\"" + version + "\"]", "UTF-8");
            if (!next[1].equals("shader"))
                url += "&loaders=" + URLEncoder.encode("[\"" + (next[1].equals("mod") ? "fabric" : "minecraft") + "\"]", "UTF-8");
            JSONArray list = new JSONArray(Net.text(url));
            if (list.length() == 0) throw new IOException("No file for Minecraft " + version);
            JSONObject latest = list.getJSONObject(0);
            JSONArray files = latest.getJSONArray("files");
            JSONObject file = files.getJSONObject(0);
            for (int i = 0; i < files.length(); i++)
                if (files.getJSONObject(i).optBoolean("primary")) file = files.getJSONObject(i);
            String name = new File(file.getString("filename")).getName();
            String dir = next[1].equals("shader") ? "shaderpacks" : next[1].equals("resourcepack") ? "resourcepacks" : "mods";
            Net.download(file.getString("url"), file.getJSONObject("hashes").optString("sha1"), new File(home, dir + "/" + name));
            count++;
            JSONArray needs = latest.optJSONArray("dependencies");
            for (int i = 0; needs != null && i < needs.length(); i++) {
                JSONObject d = needs.getJSONObject(i);
                if ("required".equals(d.optString("dependency_type")) && !d.isNull("project_id"))
                    queue.add(new String[]{d.getString("project_id"), "mod"});
            }
        }
        return count;
    }
}
