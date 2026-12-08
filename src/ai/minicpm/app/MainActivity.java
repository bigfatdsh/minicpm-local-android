package ai.minicpm.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 单 Activity：极光 + 自绘聊天 + 会话管理。 */
public class MainActivity extends Activity implements ChatView.Host {

    private ChatView chat;
    private EditText input;
    private TextView send, modelChip, titleView;
    private View dot;
    private List<Msg> msgs = new ArrayList<>();
    private Msg live;
    private final StringBuilder liveBuf = new StringBuilder();
    private String sessionId;
    private int waitSec = 0;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Runnable ticker;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        getWindow().setStatusBarColor(Ui.INK);
        getWindow().setNavigationBarColor(Ui.INK);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.INK);

        View top = buildTopBar();
        root.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout content = new FrameLayout(this);
        content.addView(new AuroraView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        chat = new ChatView(this);
        chat.setHost(this);
        content.addView(chat, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(buildInputBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final int baseTop = top.getPaddingTop();
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            int topIn, bottomIn;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = ins.getInsets(WindowInsets.Type.systemBars());
                Insets ime = ins.getInsets(WindowInsets.Type.ime());
                topIn = bars.top;
                bottomIn = Math.max(bars.bottom, ime.bottom);
            } else {
                topIn = ins.getSystemWindowInsetTop();
                bottomIn = ins.getSystemWindowInsetBottom();
            }
            v.setPadding(0, topIn, 0, bottomIn);
            return ins;
        });

        setContentView(root);

        sessionId = Store.currentId(this);
        msgs = Store.load(this, sessionId);
        chat.setMessages(msgs);
        refreshTitle();
        updateDot(false);
    }

    private void refreshTitle() {
        List<Store.Session> ss = Store.list(this);
        String t = "新对话";
        for (Store.Session s : ss) {
            if (s.id.equals(sessionId)) {
                t = s.title;
                break;
            }
        }
        titleView.setText(t);
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(10), Ui.dp(10));

        dot = new View(this);
        setDot(false);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(7), Ui.dp(7));
        dlp.rightMargin = Ui.dp(8);
        bar.addView(dot, dlp);

        titleView = new TextView(this);
        titleView.setText("MiniCPM");
        titleView.setTextColor(Ui.TEXT);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleView.setOnClickListener(v -> {
            Ui.haptic(v, false);
            showSessions();
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, Ui.dp(40), 1f);
        tlp.rightMargin = Ui.dp(6);
        bar.addView(titleView, tlp);

        modelChip = pill(Store.isQ4(this) ? "Q4 稳" : "Q3 快", Ui.alpha(0xFFFFFFFF, 0.07f), Ui.TEXT);
        modelChip.setOnClickListener(v -> toggleModel());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(40));
        clp.rightMargin = Ui.dp(6);
        bar.addView(modelChip, clp);

        TextView add = pill("＋", Ui.alpha(0xFFFFFFFF, 0.07f), Ui.TEXT);
        add.setOnClickListener(v -> {
            Ui.haptic(v, false);
            newSession();
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(44), Ui.dp(40));
        alp.rightMargin = Ui.dp(6);
        bar.addView(add, alp);

        TextView more = pill("⋯", Ui.alpha(0xFFFFFFFF, 0.07f), Ui.TEXT);
        more.setOnClickListener(this::showMenu);
        bar.addView(more, new LinearLayout.LayoutParams(Ui.dp(44), Ui.dp(40)));
        return bar;
    }

    private View buildInputBar() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(Ui.dp(14), Ui.dp(6), Ui.dp(14), Ui.dp(6));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0161A24);
        bg.setCornerRadius(Ui.dp(26));
        bg.setStroke(Ui.dp(1), Ui.LINE);
        row.setBackground(bg);
        row.setPadding(Ui.dp(16), Ui.dp(4), Ui.dp(4), Ui.dp(4));

        input = new EditText(this);
        input.setHint("问点什么…");
        input.setHintTextColor(Ui.TEXT_DIM);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        input.setBackground(null);
        input.setMaxLines(5);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setPadding(0, Ui.dp(12), 0, Ui.dp(12));
        input.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage();
                return true;
            }
            return false;
        });
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (send != null) setSendEnabled(!s.toString().trim().isEmpty());
            }

            public void afterTextChanged(Editable s) { }
        });
        row.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        send = new TextView(this);
        send.setText("↑");
        send.setGravity(Gravity.CENTER);
        send.setTextColor(Color.WHITE);
        send.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        send.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        GradientDrawable sbg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Ui.ACCENT, Ui.mix(Ui.ACCENT, Ui.ACCENT_2, 0.6f)});
        sbg.setShape(GradientDrawable.OVAL);
        send.setBackground(sbg);
        setSendEnabled(false);
        send.setOnClickListener(v -> {
            Ui.haptic(v, false);
            if (Api.busy()) stopGeneration();
            else sendMessage();
        });
        row.addView(send, new LinearLayout.LayoutParams(Ui.dp(46), Ui.dp(46)));

        wrap.addView(row);
        return wrap;
    }

    private void setSendEnabled(boolean on) {
        send.setAlpha(on || Api.busy() ? 1f : 0.4f);
    }

    private TextView pill(String text, int bgColor, int fg) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(fg);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bgColor);
        g.setCornerRadius(Ui.dp(20));
        g.setStroke(Ui.dp(1), Ui.LINE);
        t.setBackground(g);
        t.setPadding(Ui.dp(12), 0, Ui.dp(12), 0);
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    // ---------------- 发送 ----------------

    private void sendMessage() {
        String text = input.getText().toString().trim();
        if (text.isEmpty() || Api.busy()) return;
        input.setText("");
        Msg u = new Msg(Msg.USER, text);
        msgs.add(u);
        chat.add(u);
        refreshTitle();

        final Msg bot = new Msg(Msg.BOT, "");
        bot.streaming = true;
        live = bot;
        liveBuf.setLength(0);
        chat.add(bot);

        send.setText("■");
        setSendEnabled(true);
        updateDot(true);
        startTicker(bot);

        Api.send(this, msgs, new Api.Sink() {
            @Override
            public void onDelta(String t) {
                stopTicker();
                liveBuf.append(t);
                bot.text = liveBuf.toString();
                chat.refresh(true);
            }

            @Override
            public void onReasoning(String t) {
            }

            @Override
            public void onDone(String error) {
                stopTicker();
                bot.streaming = false;
                if (error != null && !"已停止".equals(error)) {
                    bot.error = true;
                    bot.text = (liveBuf.length() > 0 ? liveBuf + "\n\n" : "") + "⚠ " + error;
                    chat.setMessages(msgs);
                } else if (liveBuf.length() == 0) {
                    if ("已停止".equals(error)) {
                        msgs.remove(bot);
                        chat.setMessages(msgs);
                    } else {
                        bot.error = true;
                        bot.text = "⚠ 没有收到内容，请确认本机推理服务在运行（127.0.0.1:8080）";
                        chat.setMessages(msgs);
                    }
                } else {
                    chat.refresh(true);
                }
                send.setText("↑");
                setSendEnabled(!input.getText().toString().trim().isEmpty());
                updateDot(false);
                Store.save(MainActivity.this, sessionId, msgs);
                refreshTitle();
            }
        });
    }

    private void startTicker(final Msg bot) {
        stopTicker();
        waitSec = 0;
        ticker = new Runnable() {
            @Override
            public void run() {
                if (!bot.streaming || liveBuf.length() > 0) return;
                waitSec++;
                bot.text = "▍ 思考中 " + waitSec + "s";
                chat.refresh(true);
                ui.postDelayed(this, 1000);
            }
        };
        ui.postDelayed(ticker, 800);
    }

    private void stopTicker() {
        if (ticker != null) {
            ui.removeCallbacks(ticker);
            ticker = null;
        }
    }

    private void stopGeneration() {
        Api.cancel();
    }

    private void newSession() {
        if (Api.busy()) Api.cancel();
        Store.save(this, sessionId, msgs);
        sessionId = Store.createSession(this);
        msgs = new ArrayList<>();
        chat.setMessages(msgs);
        refreshTitle();
        Toast.makeText(this, "新对话", Toast.LENGTH_SHORT).show();
    }

    private void showSessions() {
        final List<Store.Session> ss = Store.list(this);
        String[] names = new String[ss.size()];
        for (int i = 0; i < ss.size(); i++) {
            names[i] = (ss.get(i).id.equals(sessionId) ? "●  " : "    ") + ss.get(i).title;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("会话")
                .setItems(names, (d, which) -> {
                    if (Api.busy()) Api.cancel();
                    Store.save(this, sessionId, msgs);
                    sessionId = ss.get(which).id;
                    Store.switchTo(this, sessionId);
                    msgs = Store.load(this, sessionId);
                    chat.setMessages(msgs);
                    refreshTitle();
                })
                .setPositiveButton("新建", (d, w) -> newSession())
                .setNeutralButton("删除当前", (d, w) -> confirmDelete())
                .setNegativeButton("关闭", null)
                .show();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setMessage("删除当前会话？不可恢复。")
                .setPositiveButton("删除", (d, w) -> {
                    Store.delete(this, sessionId);
                    sessionId = Store.currentId(this);
                    msgs = Store.load(this, sessionId);
                    chat.setMessages(msgs);
                    refreshTitle();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void toggleModel() {
        boolean q4 = Store.isQ4(this);
        String next = q4 ? "MiniCPM5-15B-A2.5B" : "MiniCPM5-15B-A2.5B-Q4";
        Store.prefs(this).edit().putString("model", next).apply();
        modelChip.setText(q4 ? "Q3 快" : "Q4 稳");
        Toast.makeText(this, q4 ? "已切到 Q3（快）" : "已切到 Q4（稳，首次需加载约 15 秒）",
                Toast.LENGTH_SHORT).show();
    }

    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add(0, 1, 0, "采样参数");
        pm.getMenu().add(0, 2, 1, "连接设置");
        pm.getMenu().add(0, 3, 2, "复制上次回答");
        pm.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) showParams();
            else if (id == 2) showSettings();
            else copyLast();
            return true;
        });
        pm.show();
    }

    private void showParams() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(22);
        box.setPadding(pad, Ui.dp(8), pad, 0);

        final TextView tempVal = label("温度  " + fmt(Store.temp(this)));
        SeekBar temp = bar((int) (Store.temp(this) * 100), 150);
        temp.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) {
                float v = p / 100f;
                Store.prefs(MainActivity.this).edit().putFloat("temp", v).apply();
                tempVal.setText("温度  " + fmt(v));
            }

            public void onStartTrackingTouch(SeekBar sb) { }

            public void onStopTrackingTouch(SeekBar sb) { }
        });

        final TextView topVal = label("Top-P  " + fmt(Store.topP(this)));
        SeekBar top = bar((int) (Store.topP(this) * 100), 100);
        top.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) {
                float v = Math.max(0.2f, p / 100f);
                Store.prefs(MainActivity.this).edit().putFloat("topP", v).apply();
                topVal.setText("Top-P  " + fmt(v));
            }

            public void onStartTrackingTouch(SeekBar sb) { }

            public void onStopTrackingTouch(SeekBar sb) { }
        });

        final TextView maxVal = label("最大生成长度  " + Store.maxTokens(this));
        SeekBar max = bar(Store.maxTokens(this), 2048);
        max.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) {
                int v = Math.max(64, p);
                Store.prefs(MainActivity.this).edit().putInt("maxTokens", v).apply();
                maxVal.setText("最大生成长度  " + v);
            }

            public void onStartTrackingTouch(SeekBar sb) { }

            public void onStopTrackingTouch(SeekBar sb) { }
        });

        box.addView(tempVal);
        box.addView(temp);
        box.addView(topVal);
        box.addView(top);
        box.addView(maxVal);
        box.addView(max);

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("采样参数")
                .setView(box)
                .setPositiveButton("完成", null)
                .show();
    }

    private void showSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(22);
        box.setPadding(pad, Ui.dp(8), pad, 0);

        EditText url = field("服务地址", Store.baseUrl(this));
        EditText key = field("API Key", Store.apiKey(this));
        EditText sys = field("系统提示词", Store.system(this));
        sys.setMaxLines(4);

        box.addView(label("服务地址"));
        box.addView(url);
        box.addView(label("API Key"));
        box.addView(key);
        box.addView(label("系统提示词"));
        box.addView(sys);

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("连接设置")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> {
                    Store.prefs(this).edit()
                            .putString("baseUrl", url.getText().toString().trim())
                            .putString("apiKey", key.getText().toString().trim())
                            .putString("system", sys.getText().toString().trim())
                            .apply();
                    Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void copyLast() {
        for (int i = msgs.size() - 1; i >= 0; i--) {
            if (msgs.get(i).role == Msg.BOT) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("minicpm", msgs.get(i).text));
                Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
                return;
            }
        }
    }

    @Override
    public void onLongPress(Msg m) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("minicpm", m.text));
        Toast.makeText(this, "已复制这条消息", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onSuggestion(String s) {
        input.setText(s);
        input.setSelection(s.length());
        sendMessage();
    }

    private void setDot(boolean busy) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(busy ? 0xFFFFC36B : Ui.ACCENT_2);
        dot.setBackground(g);
    }

    private void updateDot(boolean busy) {
        setDot(busy);
    }

    @Override
    protected void onPause() {
        super.onPause();
        Store.save(this, sessionId, msgs);
    }

    // ---------- 小工具 ----------

    private static String fmt(float v) {
        return String.format(java.util.Locale.US, "%.2f", v);
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Ui.TEXT_DIM);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setPadding(0, Ui.dp(12), 0, Ui.dp(2));
        return t;
    }

    private SeekBar bar(int progress, int max) {
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(Math.max(0, Math.min(max, progress)));
        s.setPadding(0, Ui.dp(6), 0, Ui.dp(6));
        return s;
    }

    private EditText field(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.TEXT_DIM);
        e.setSingleLine(!hint.equals("系统提示词"));
        return e;
    }
}
