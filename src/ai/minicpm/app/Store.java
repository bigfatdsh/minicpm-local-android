package ai.minicpm.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 设置 + 会话落盘。 */
public final class Store {
    private static final String PREF = "minicpm";

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    // ---- 设置 ----
    public static String baseUrl(Context c) {
        return prefs(c).getString("baseUrl", "http://127.0.0.1:8080/v1");
    }

    public static String apiKey(Context c) {
        return prefs(c).getString("apiKey", "sk-local-minicpm5");
    }

    public static String model(Context c) {
        return prefs(c).getString("model", "MiniCPM5-15B-A2.5B");
    }

    public static boolean isQ4(Context c) {
        return model(c).endsWith("-Q4");
    }

    public static float temp(Context c) { return prefs(c).getFloat("temp", 0.7f); }

    public static float topP(Context c) { return prefs(c).getFloat("topP", 0.8f); }

    public static int maxTokens(Context c) { return prefs(c).getInt("maxTokens", 512); }

    public static String system(Context c) {
        return prefs(c).getString("system", "你是运行在手机上的 MiniCPM5，回答简洁、直接、有用。");
    }

    // ---- 会话 ----
    private static File chatFile(Context c) {
        return new File(c.getFilesDir(), "chat.json");
    }

    public static List<Msg> loadChat(Context c) {
        List<Msg> out = new ArrayList<>();
        File f = chatFile(c);
        if (!f.exists()) return out;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[(int) f.length()];
            int n = in.read(buf);
            JSONArray arr = new JSONArray(new String(buf, 0, Math.max(n, 0), StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) out.add(Msg.fromJson(arr.getJSONObject(i)));
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void saveChat(Context c, List<Msg> msgs) {
        JSONArray arr = new JSONArray();
        for (Msg m : msgs) {
            if (m.streaming) continue;
            try {
                arr.put(m.toJson());
            } catch (Exception ignored) {
            }
        }
        try (FileOutputStream out = new FileOutputStream(chatFile(c))) {
            out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    public static void clearChat(Context c) {
        File f = chatFile(c);
        if (f.exists()) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }
}
