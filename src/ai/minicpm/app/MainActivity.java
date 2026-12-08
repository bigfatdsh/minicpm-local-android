package ai.minicpm.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 单 Activity：极光背景 + 自绘聊天 + 悬浮输入条。 */
public class MainActivity extends Activity implements ChatView.Host {

    private ChatView chat;
    private EditText input;
    private TextView send, modelChip, title;
    private View dot;
    private List<Msg> msgs = new ArrayList<>();
    private Msg live;
    private StringBuilder liveBuf = new StringBuilder();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        getWindow().setStatusBarColor(Ui.INK);
        getWindow().setNavigationBarColor(Ui.INK);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.INK);

        root.addView(new AuroraView(this), match());
        chat = new ChatView(this);
        chat.setHost(this);
        root.addView(chat, match());

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, match());

        column.addView(buildTopBar());
        column.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        column.addView(buildInputBar());

        setContentView(root);

        msgs = Store.loadChat(this);
        chat.setMessages(msgs);
        updateDot(false);
    }

    private void applyInsets(final FrameLayout root, final LinearLayout column) {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            View topBar = column.getChildAt(0);
            topBar.setPadding(topBar.getPaddingLeft(), top + Ui.dp(8),
                    topBar.getPaddingRight(), topBar.getPaddingBottom());
            View inputBar = column.getChildAt(2);
            inputBar.setPadding(inputBar.getPaddingLeft(), inputBar.getPaddingTop(),
                    inputBar.getPaddingRight(), bottom + Ui.dp(10));
            return insets;
        });
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(18), 0, Ui.dp(12), Ui.dp(4));

        dot = new View(this);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(Ui.ACCENT_2);
        dot.setBackground(gd);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(7), Ui.dp(7));
        dlp.rightMargin = Ui.dp(8);
        bar.addView(dot, dlp);

        title = new TextView(this);
        title.setText("MiniCPM");
        title.setTextColor(Ui.TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        modelChip = pill(Store.isQ4(this) ? "Q4 稳" : "Q3 快", Ui.alpha(0xFFFFFFFF, 0.07f), Ui.TEXT);
        modelChip.setOnClickListener(v -> toggleModel());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(34));
        clp.rightMargin = Ui.dp(8);
        bar.addView(modelChip, clp);

        TextView add = pill("＋", Ui.alpha(0xFFFFFFFF, 0.07f), Ui.TEXT);
        add.setOnClickListener(v -> {
            Ui.haptic(v, false);
            newChat();
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(38), Ui.dp(34));
        alp.rightMargin = Ui.dp(8);
        bar.addView(add, alp);

        TextView more = pill("⋯", Ui.alpha(0xFFFFFFFF, 0.07f), Ui.TEXT);
        more.setOnClickListener(this::showMenu);
        bar.addView(more, new LinearLayout.LayoutParams(Ui.dp(38), Ui.dp(34)));
        return bar;
    }

    private View buildInputBar() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(Ui.dp(14), Ui.dp(6), Ui.dp(14), 0);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0161A24);
        bg.setCornerRadius(Ui.dp(24));
        bg.setStroke(Ui.dp(1), Ui.LINE);
        row.setBackground(bg);
        row.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(6), Ui.dp(6));

        input = new EditText(this);
        input.setHint("问点什么…");
        input.setHintTextColor(Ui.TEXT_DIM);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        input.setBackground(null);
        input.setMaxLines(5);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setPadding(0, Ui.dp(10), 0, Ui.dp(10));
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
                send.setAlpha(s.toString().trim().isEmpty() ? 0.45f : 1f);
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
        send.setAlpha(0.45f);
        send.setOnClickListener(v -> {
            Ui.haptic(v, false);
            if (Api.busy()) stopGeneration();
            else sendMessage();
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(44), Ui.dp(44));
        row.addView(send, slp);

        wrap.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView note = new TextView(this);
        note.setText("本机推理 · 数据不出手机");
        note.setTextColor(Ui.alpha(Ui.TEXT_DIM, 0.8f));
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        note.setGravity(Gravity.CENTER);
        note.setPadding(0, Ui.dp(7), 0, 0);
        wrap.addView(note);
        return wrap;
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
        g.setCornerRadius(Ui.dp(17));
        g.setStroke(Ui.dp(1), Ui.LINE);
        t.setBackground(g);
        t.setPadding(Ui.dp(12), 0, Ui.dp(12), 0);
        return t;
    }

    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    // ---------------- 行为 ----------------

    private void sendMessage() {
        String text = input.getText().toString().trim();
        if (text.isEmpty() || Api.busy()) return;
        input.setText("");
        Msg u = new Msg(Msg.USER, text);
        msgs.add(u);
        chat.add(u);

        Msg bot = new Msg(Msg.BOT, "");
        bot.streaming = true;
        live = bot;
        liveBuf.setLength(0);
        chat.add(bot);

        send.setText("■");
        updateDot(true);
        Api.send(this, msgs, new Api.Sink() {
            @Override
            public void onDelta(String t) {
                liveBuf.append(t);
                bot.text = liveBuf.toString();
                chat.refresh(true);
            }

            @Override
            public void onReasoning(String t) {
            }

            @Override
            public void onDone(String error) {
                bot.streaming = false;
                if (error != null && !"已停止".equals(error)) {
                    bot.error = true;
                    bot.text = (liveBuf.length() > 0 ? liveBuf + "\n\n" : "") + "⚠ " + error;
                } else if (liveBuf.length() == 0) {
                    bot.error = true;
                    bot.text = "⚠ 没有收到内容，请检查本机推理服务是否在运行";
                }
                if (liveBuf.length() == 0 && "已停止".equals(error)) {
                    msgs.remove(bot);
                    chat.setMessages(msgs);   // 同步移除空气泡
                } else {
                    chat.refresh(true);
                }
                send.setText("↑");
                send.setAlpha(input.getText().toString().trim().isEmpty() ? 0.45f : 1f);
                updateDot(false);
                Store.saveChat(MainActivity.this, msgs);
            }
        });
    }

    private void stopGeneration() {
        Api.cancel();
    }

    private void newChat() {
        if (Api.busy()) Api.cancel();
        msgs.clear();
        chat.setMessages(msgs);
        Store.clearChat(this);
        input.setText("");
        title.setText("MiniCPM");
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
            if (item.getItemId() == 1) showParams();
            else if (item.getItemId() == 2) showSettings();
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

    private void updateDot(boolean busy) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(busy ? 0xFFFFC36B : Ui.ACCENT_2);
        dot.setBackground(g);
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
