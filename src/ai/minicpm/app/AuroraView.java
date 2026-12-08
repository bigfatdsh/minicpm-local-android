package ai.minicpm.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** 背景：缓慢漂移的极光光斑。低帧率、低开销。 */
public class AuroraView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long t0 = SystemClock.uptimeMillis();
    private float w, h;

    public AuroraView(Context c) {
        super(c);
        p.setDither(true);
    }

    @Override
    protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        w = nw;
        h = nh;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(Ui.INK);
        float t = (SystemClock.uptimeMillis() - t0) / 1000f;

        blob(canvas, w * (0.2f + 0.06f * (float) Math.sin(t * 0.11f)),
                h * (0.16f + 0.05f * (float) Math.cos(t * 0.09f)),
                Math.max(w, h) * 0.62f, Ui.ACCENT, 0.22f);
        blob(canvas, w * (0.9f + 0.05f * (float) Math.cos(t * 0.13f + 1.7f)),
                h * (0.34f + 0.06f * (float) Math.sin(t * 0.07f + 0.6f)),
                Math.max(w, h) * 0.55f, Ui.ACCENT_2, 0.13f);
        blob(canvas, w * (0.55f + 0.09f * (float) Math.sin(t * 0.05f + 2.4f)),
                h * (0.9f + 0.04f * (float) Math.cos(t * 0.1f)),
                Math.max(w, h) * 0.7f, 0xFF2B5CFF, 0.10f);

        if (isShown()) postInvalidateDelayed(50);   // ~20fps，够用且省电
    }

    private void blob(Canvas c, float x, float y, float r, int color, float a) {
        p.setShader(new RadialGradient(x, y, r, Ui.alpha(color, a), Ui.alpha(color, 0f),
                Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
        p.setShader(null);
    }
}
