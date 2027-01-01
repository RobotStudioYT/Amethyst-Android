package net.kdt.pojavlaunch.ruby;

import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

/** The Ruby website: capes, badge and tiers. */
final class Site {
    static final String URL = "https://ruby.freesrv.com";

    /** Proves to the site that this player owns the account. The token goes to Mojang only. */
    static String prove(MinecraftAccount account, String route, JSONObject body) throws IOException, JSONException {
        String server = new JSONObject(Net.send("POST", URL + "/api/cosmetics/challenge", null, new JSONObject())).getString("serverId");
        Net.send("POST", account.isEly ? "https://authserver.ely.by/session/join" : "https://sessionserver.mojang.com/session/minecraft/join", null, new JSONObject()
                .put("accessToken", account.accessToken)
                .put("selectedProfile", account.profileId.replace("-", ""))
                .put("serverId", server));
        body.put("username", account.username).put("type", account.isEly ? "ely" : "microsoft").put("serverId", server);
        return Net.send("POST", URL + route, null, body);
    }
}
