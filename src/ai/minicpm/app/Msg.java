package ai.minicpm.app;

import org.json.JSONException;
import org.json.JSONObject;

/** 一条消息。 */
public class Msg {
    public static final int USER = 0, BOT = 1, SYS = 2;
    public int role;
    public String text = "";
    public long ts = System.currentTimeMillis();
    public boolean error;
    public boolean streaming;

    public Msg(int role, String text) { this.role = role; this.text = text; }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("role", role);
        o.put("text", text);
        o.put("ts", ts);
        o.put("error", error);
        return o;
    }

    public static Msg fromJson(JSONObject o) {
        Msg m = new Msg(o.optInt("role", BOT), o.optString("text", ""));
        m.ts = o.optLong("ts", System.currentTimeMillis());
        m.error = o.optBoolean("error", false);
        return m;
    }
}
