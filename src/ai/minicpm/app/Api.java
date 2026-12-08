package ai.minicpm.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** OpenAI 兼容流式客户端（本机 MiniCPM5）。 */
public final class Api {

    public interface Sink {
        void onDelta(String text);

        void onReasoning(String text);

        void onDone(String error);
    }

    private static volatile HttpURLConnection live;
    private static volatile boolean cancelled;

    public static void cancel() {
        cancelled = true;
        HttpURLConnection c = live;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Exception ignored) {
            }
        }
    }

    public static boolean busy() {
        return live != null;
    }

    public static void send(Context ctx, List<Msg> history, Sink sink) {
        cancelled = false;
        final Handler main = new Handler(Looper.getMainLooper());
        final String base = Store.baseUrl(ctx).replaceAll("/+$", "");
        final String key = Store.apiKey(ctx);
        final String model = Store.model(ctx);
        final float temp = Store.temp(ctx);
        final float topP = Store.topP(ctx);
        final int maxTok = Store.maxTokens(ctx);
        final String sys = Store.system(ctx);

        final JSONArray msgs = new JSONArray();
        try {
            if (sys != null && !sys.isEmpty()) {
                msgs.put(new JSONObject().put("role", "system").put("content", sys));
            }
            int from = Math.max(0, history.size() - 10);   // 只带最近 10 条，避免预填充过长
            for (int i = from; i < history.size(); i++) {
                Msg m = history.get(i);
                if (m.streaming || m.error || m.role == Msg.SYS) continue;
                String txt = m.text == null ? "" : m.text;
                if (txt.length() > 3000) txt = txt.substring(0, 3000);   // 单条上限 3k 字符
                if (txt.isEmpty()) continue;
                msgs.put(new JSONObject()
                        .put("role", m.role == Msg.USER ? "user" : "assistant")
                        .put("content", txt));
            }
        } catch (Exception ignored) {
        }

        new Thread(() -> {
            String error = null;
            HttpURLConnection conn = null;
            try {
                JSONObject body = new JSONObject()
                        .put("model", model)
                        .put("messages", msgs)
                        .put("stream", true)
                        .put("temperature", temp)
                        .put("top_p", topP)
                        .put("max_tokens", maxTok);
                conn = (HttpURLConnection) new URL(base + "/chat/completions").openConnection();
                live = conn;
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(600000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Accept", "text/event-stream");
                if (key != null && !key.isEmpty())
                    conn.setRequestProperty("Authorization", "Bearer " + key);

                OutputStream os = conn.getOutputStream();
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                os.flush();
                os.close();

                int code = conn.getResponseCode();
                InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
                if (code >= 400) {
                    error = readError(in);
                } else {
                    BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                    String line;
                    StringBuilder think = new StringBuilder();
                    while (!cancelled && (line = r.readLine()) != null) {
                        if (!line.startsWith("data:")) continue;
                        String payload = line.substring(5).trim();
                        if (payload.isEmpty() || "[DONE]".equals(payload)) continue;
                        try {
                            JSONObject o = new JSONObject(payload);
                            if (o.has("error")) {
                                error = o.optJSONObject("error") != null
                                        ? o.optJSONObject("error").optString("message", "请求失败")
                                        : o.optString("error");
                                break;
                            }
                            JSONArray ch = o.optJSONArray("choices");
                            if (ch == null || ch.length() == 0) continue;
                            JSONObject d = ch.getJSONObject(0).optJSONObject("delta");
                            if (d == null) continue;
                            String c = d.optString("content", "");
                            String rc = d.optString("reasoning_content", "");
                            if (!rc.isEmpty()) {
                                think.append(rc);
                                final String t = rc;
                                main.post(() -> sink.onReasoning(t));
                            }
                            if (!c.isEmpty()) {
                                final String t = c;
                                main.post(() -> sink.onDelta(t));
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            } catch (Exception e) {
                if (!cancelled) error = friendly(e);
            } finally {
                if (conn != null) {
                    try {
                        conn.disconnect();
                    } catch (Exception ignored) {
                    }
                }
                live = null;
                final String err = cancelled ? "已停止" : error;
                main.post(() -> sink.onDone(err));
            }
        }, "minicpm-chat").start();
    }

    private static String readError(InputStream in) {
        try {
            if (in == null) return "服务未返回内容";
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null && sb.length() < 4000) sb.append(line);
            try {
                JSONObject o = new JSONObject(sb.toString());
                JSONObject e = o.optJSONObject("error");
                if (e != null) return e.optString("message", sb.toString());
            } catch (Exception ignored) {
            }
            return sb.length() > 0 ? sb.toString() : "请求失败";
        } catch (Exception e) {
            return "请求失败";
        }
    }

    private static String friendly(Exception e) {
        String s = e.toString();
        if (s.contains("ECONNREFUSED") || s.contains("Connection refused")) {
            return "连不上本机推理服务。请先启动 /root/llm/start-local-server.sh";
        }
        if (s.contains("timed out") || s.contains("timeout")) {
            return "等待超时：本机模型较慢，可减少上下文或稍后重试";
        }
        return "网络错误：" + s;
    }
}
