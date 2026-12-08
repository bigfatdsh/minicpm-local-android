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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** 设置 + 多会话落盘（files/sessions/<id>.json）。 */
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
    public static final class Session {
        public String id;
        public String title;
        public long ts;
    }

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "sessions");
        if (!d.exists()) //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        return d;
    }

    private static File file(Context c, String id) {
        return new File(dir(c), id + ".json");
    }

    public static String currentId(Context c) {
        String id = prefs(c).getString("sessionId", null);
        if (id == null || !file(c, id).exists()) {
            id = createSession(c);
        }
        return id;
    }

    public static String createSession(Context c) {
        String id = UUID.randomUUID().toString().substring(0, 8);
        try (FileOutputStream out = new FileOutputStream(file(c, id))) {
            out.write("[]".getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString("sessionId", id).apply();
        return id;
    }

    public static void switchTo(Context c, String id) {
        prefs(c).edit().putString("sessionId", id).apply();
    }

    public static List<Session> list(Context c) {
        List<Session> out = new ArrayList<>();
        File[] fs = dir(c).listFiles();
        if (fs == null) return out;
        for (File f : fs) {
            if (!f.getName().endsWith(".json")) continue;
            Session s = new Session();
            s.id = f.getName().substring(0, f.getName().length() - 5);
            s.ts = f.lastModified();
            s.title = "新对话";
            try (FileInputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[(int) f.length()];
                int n = in.read(buf);
                JSONArray arr = new JSONArray(new String(buf, 0, Math.max(n, 0), StandardCharsets.UTF_8));
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    if (o.optInt("role") == Msg.USER) {
                        String t = o.optString("text", "").replace('\n', ' ').trim();
                        if (!t.isEmpty()) {
                            s.title = t.length() > 18 ? t.substring(0, 18) + "…" : t;
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            out.add(s);
        }
        Collections.sort(out, new Comparator<Session>() {
            @Override
            public int compare(Session a, Session b) {
                return Long.compare(b.ts, a.ts);
            }
        });
        return out;
    }

    public static List<Msg> load(Context c, String id) {
        List<Msg> out = new ArrayList<>();
        File f = file(c, id);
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

    public static void save(Context c, String id, List<Msg> msgs) {
        JSONArray arr = new JSONArray();
        for (Msg m : msgs) {
            if (m.streaming) continue;
            try {
                arr.put(m.toJson());
            } catch (Exception ignored) {
            }
        }
        try (FileOutputStream out = new FileOutputStream(file(c, id))) {
            out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    public static void delete(Context c, String id) {
        File f = file(c, id);
        if (f.exists()) //noinspection ResultOfMethodCallIgnored
            f.delete();
        if (id.equals(prefs(c).getString("sessionId", ""))) {
            prefs(c).edit().remove("sessionId").apply();
        }
    }
}
