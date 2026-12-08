package ai.minicpm.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Scroller;

import java.util.ArrayList;
import java.util.List;

/** 自绘聊天面板：气泡、Markdown 精简渲染、流式光标、惯性滚动。 */
public class ChatView extends View {

    public interface Host {
        void onLongPress(Msg m);

        void onSuggestion(String s);
    }

    private static final class Block {
        Msg msg;
        StaticLayout layout;
        final RectF rect = new RectF();
        boolean user;
        int top;
        int height;
    }

    private final List<Msg> msgs = new ArrayList<>();
    private final List<Block> blocks = new ArrayList<>();
    private final Paint pBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pShine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Scroller scroller;
    private final GestureDetector gd;
    private VelocityTracker vt;
    private final int touchSlop;
    private int scrollY = 0;
    private int contentH = 0;
    private int widthPx = 1;
    private float downY;
    private boolean dragging;
    private boolean pinned = true;
    private Host host;
    private String[] chips = new String[]{
            "用一句话解释 MoE 是什么",
            "把这句话译成英文：今天下雨了",
            "写一个 Python 判断 2 的幂",
    };
    private final RectF[] chipRects = new RectF[3];

    public ChatView(Context c) {
        super(c);
        scroller = new Scroller(c);
        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public void onLongPress(MotionEvent e) {
                if (msgs.isEmpty()) return;
                Msg m = hit(e.getY() + scrollY);
                if (m != null && host != null) {
                    Ui.haptic(ChatView.this, true);
                    host.onLongPress(m);
                }
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                if (msgs.isEmpty()) {
                    for (int i = 0; i < chipRects.length; i++) {
                        if (chipRects[i] != null && chipRects[i].contains(e.getX(), e.getY()) && host != null) {
                            Ui.haptic(ChatView.this, false);
                            host.onSuggestion(chips[i]);
                            return true;
                        }
                    }
                }
                return false;
            }
        });
        touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
        tp.setTypeface(Ui.sans);
        pBorder.setStyle(Paint.Style.STROKE);
        pBorder.setStrokeWidth(Ui.dp(1));
        pBorder.setColor(Ui.LINE);
    }

    public void setHost(Host h) {
        host = h;
    }

    public List<Msg> messages() {
        return msgs;
    }

    public void setMessages(List<Msg> list) {
        msgs.clear();
        msgs.addAll(list);
        relayout(true);
    }

    public void add(Msg m) {
        msgs.add(m);
        pinned = true;
        relayout(true);
    }

    public void refresh(boolean toBottom) {
        relayout(toBottom);
    }

    private void relayout(boolean toBottom) {
        blocks.clear();
        if (widthPx <= 1) return;
        float density = Ui.d;
        int side = Ui.dp(16);
        int gap = Ui.dp(14);
        int inner = Ui.dp(14);
        float maxW = widthPx * 0.86f;
        int y = Ui.dp(18);

        for (Msg m : msgs) {
            if (m.role == Msg.SYS) continue;
            Block b = new Block();
            b.msg = m;
            b.user = m.role == Msg.USER;
            CharSequence cs = build(m);
            float textSize = Ui.sp(getContext(), m.error ? 14f : 15.5f);
            tp.setTextSize(textSize);
            tp.setColor(m.error ? Ui.WARN : (b.user ? 0xFFFFFFFF : Ui.TEXT));
            tp.setTypeface(Ui.sans);

            int avail = (int) maxW - inner * 2;
            StaticLayout sl = StaticLayout.Builder
                    .obtain(cs, 0, cs.length(), tp, Math.max(avail, Ui.dp(120)))
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.12f)
                    .setIncludePad(false)
                    .build();
            int tw = 0;
            for (int i = 0; i < sl.getLineCount(); i++) {
                tw = Math.max(tw, (int) Math.ceil(sl.getLineWidth(i)));
            }
            int minW = Ui.dp(m.role == Msg.USER ? 84 : 150);
            int bw = Math.min((int) maxW, Math.max(minW, tw + inner * 2 + Ui.dp(2)));
            b.layout = StaticLayout.Builder
                    .obtain(cs, 0, cs.length(), tp, Math.max(bw - inner * 2, Ui.dp(100)))
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.12f)
                    .setIncludePad(false)
                    .build();
            int bh = b.layout.getHeight() + inner * 2;
            b.height = bh;
            b.top = y;
            float left = b.user ? widthPx - side - bw : side;
            b.rect.set(left, y, left + bw, y + bh);
            y += bh + gap;
            blocks.add(b);
        }
        contentH = y + Ui.dp(16);
        scrollY = clamp(scrollY);
        if (toBottom && pinned) scrollY = maxScroll();
        invalidate();
    }

    private int clamp(int v) {
        return Math.max(0, Math.min(v, maxScroll()));
    }

    private int maxScroll() {
        return Math.max(0, contentH - getHeight());
    }

    private Msg hit(float yy) {
        for (Block b : blocks) {
            if (yy >= b.rect.top && yy <= b.rect.bottom) return b.msg;
        }
        return null;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        widthPx = w;
        relayout(true);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        gd.onTouchEvent(e);   // 只用来识别长按/单击，不吞滚动
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getY();
                dragging = false;
                if (vt == null) vt = VelocityTracker.obtain();
                vt.clear();
                vt.addMovement(e);
                scroller.forceFinished(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (vt != null) vt.addMovement(e);
                float dy = downY - e.getY();
                if (!dragging && Math.abs(dy) > touchSlop) dragging = true;
                if (dragging) {
                    scrollY = clamp((int) (scrollY + (e.getY() - downY)));
                    downY = e.getY();
                    pinned = scrollY >= maxScroll() - 2;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging && vt != null) {
                    vt.computeCurrentVelocity(1000);
                    int vy = (int) vt.getYVelocity();
                    scroller.fling(0, scrollY, 0, vy, 0, 0, 0, Math.max(0, maxScroll()));
                    postInvalidateOnAnimation();
                }
                if (vt != null) {
                    vt.recycle();
                    vt = null;
                }
                dragging = false;
                return true;
        }
        return true;
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollY = clamp(scroller.getCurrY());
            pinned = scrollY >= maxScroll() - 2;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        if (msgs.isEmpty()) {
            drawEmpty(c);
            return;
        }
        c.save();
        c.translate(0, -scrollY);

        long now = SystemClock.uptimeMillis();
        float blink = (now % 1100) < 620 ? 1f : 0.15f;

        for (Block b : blocks) {
            RectF r = b.rect;
            float rad = Ui.dp(20);
            if (b.user) {
                pBg.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                        Ui.ACCENT, Ui.mix(Ui.ACCENT, Ui.ACCENT_2, 0.55f), Shader.TileMode.CLAMP));
                pBg.setAlpha(255);
                c.drawRoundRect(r, rad, rad, pBg);
                pBg.setShader(null);
            } else {
                pBg.setColor(b.msg.error ? 0x14FF6B6B : Ui.CARD);
                c.drawRoundRect(r, rad, rad, pBg);
                c.drawRoundRect(r, rad, rad, pBorder);
            }

            c.save();
            c.translate(r.left + Ui.dp(14), r.top + Ui.dp(14));
            b.layout.draw(c);
            if (b.msg.streaming) {
                int last = b.layout.getLineCount() - 1;
                float x = b.layout.getLineRight(last);
                float y = b.layout.getLineBottom(last);
                pShine.setColor(Ui.alpha(b.user ? 0xFFFFFFFF : Ui.ACCENT_2, blink));
                c.drawRoundRect(x + Ui.dp(2), y - b.layout.getLineBottom(last) + b.layout.getLineTop(last) + Ui.dp(3),
                        x + Ui.dp(5), y + Ui.dp(1), Ui.dp(1), Ui.dp(1), pShine);
            }
            c.restore();
        }
        c.restore();

        // 顶部/底部渐隐
        pShine.setShader(new LinearGradient(0, 0, 0, Ui.dp(28),
                Ui.INK, Ui.alpha(Ui.INK, 0f), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, getWidth(), Ui.dp(28), pShine);
        pShine.setShader(null);
    }

    private void drawEmpty(Canvas c) {
        int w = getWidth(), hgt = getHeight();
        float cx = w / 2f;
        float cy = hgt * 0.30f;
        long t = SystemClock.uptimeMillis();
        float pulse = 1f + 0.03f * (float) Math.sin(t / 900.0);

        pShine.setShader(new android.graphics.RadialGradient(cx, cy, Ui.dp(120) * pulse,
                Ui.alpha(Ui.ACCENT, 0.40f), Ui.alpha(Ui.ACCENT, 0f), Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, Ui.dp(120) * pulse, pShine);
        pShine.setShader(null);
        pBg.setColor(Ui.alpha(0xFFFFFFFF, 0.06f));
        c.drawCircle(cx, cy, Ui.dp(44), pBg);
        pBg.setColor(Ui.ACCENT);
        c.drawCircle(cx, cy, Ui.dp(26), pBg);

        tp.setColor(Ui.TEXT);
        tp.setTextSize(Ui.sp(getContext(), 19f));
        tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tp.setTextAlign(Paint.Align.CENTER);
        c.drawText("本机 MiniCPM5", cx, cy + Ui.dp(92), tp);

        tp.setColor(Ui.TEXT_DIM);
        tp.setTextSize(Ui.sp(getContext(), 13f));
        tp.setTypeface(Ui.sans);
        c.drawText("离线 · 不上传 · 3.9 t/s", cx, cy + Ui.dp(114), tp);

        float y = cy + Ui.dp(160);
        for (int i = 0; i < chips.length; i++) {
            String s = chips[i];
            tp.setTextSize(Ui.sp(getContext(), 13.5f));
            float tw = tp.measureText(s);
            float bw = tw + Ui.dp(34);
            float left = cx - bw / 2f;
            RectF r = new RectF(left, y, left + bw, y + Ui.dp(44));
            chipRects[i] = r;
            pBg.setColor(Ui.alpha(0xFFFFFFFF, 0.05f));
            c.drawRoundRect(r, Ui.dp(22), Ui.dp(22), pBg);
            c.drawRoundRect(r, Ui.dp(22), Ui.dp(22), pBorder);
            tp.setColor(Ui.TEXT);
            c.drawText(s, cx, y + Ui.dp(27), tp);
            y += Ui.dp(56);
        }
        tp.setTextAlign(Paint.Align.LEFT);
        postInvalidateDelayed(120);
    }

    // ---------- Markdown 精简渲染 ----------
    private CharSequence build(Msg m) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        String s = m.text == null ? "" : m.text;
        String[] lines = s.split("\n", -1);
        boolean code = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.startsWith("```")) {
                code = !code;
                continue;
            }
            int start = sb.length();
            if (code) {
                String t = "  " + line + "\n";
                sb.append(t);
                sb.setSpan(new TypefaceSpan("monospace"), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new BackgroundColorSpan(0x33101620), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new ForegroundColorSpan(0xFFB9F5DF), start, start + Math.max(0, t.length() - 1), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }
            String body = line;
            if (body.startsWith("# ")) {
                body = body.substring(2);
                int a = sb.length();
                sb.append(body).append('\n');
                sb.setSpan(new StyleSpan(Typeface.BOLD), a, sb.length() - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }
            if (body.startsWith("- ") || body.startsWith("* ")) body = "•  " + body.substring(2);
            inline(sb, body);
            sb.append('\n');
        }
        if (sb.length() > 0 && sb.charAt(sb.length() - 1) == '\n') sb.delete(sb.length() - 1, sb.length());
        if (m.streaming) sb.append(" ");
        return sb;
    }

    private void inline(SpannableStringBuilder sb, String line) {
        int i = 0;
        while (i < line.length()) {
            int b = line.indexOf("**", i);
            int c = line.indexOf('`', i);
            boolean boldFirst = b >= 0 && (c < 0 || b <= c);
            if (boldFirst) {
                int end = line.indexOf("**", b + 2);
                if (end > b) {
                    sb.append(line, i, b);
                    int st = sb.length();
                    sb.append(line, b + 2, end);
                    sb.setSpan(new StyleSpan(Typeface.BOLD), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 2;
                    continue;
                }
            } else if (c >= 0) {
                int end = line.indexOf('`', c + 1);
                if (end > c) {
                    sb.append(line, i, c);
                    int st = sb.length();
                    sb.append(line, c + 1, end);
                    sb.setSpan(new TypefaceSpan("monospace"), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new BackgroundColorSpan(0x33FFFFFF), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = end + 1;
                    continue;
                }
            }
            sb.append(line, i, line.length());
            return;
        }
    }
}
