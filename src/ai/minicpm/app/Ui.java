package ai.minicpm.app;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** 颜色、尺寸、字体的唯一出口。 */
public final class Ui {
    public static final int INK = 0xFF0B0D12;
    public static final int INK_2 = 0xFF11141C;
    public static final int CARD = 0xFF161A24;
    public static final int LINE = 0x22FFFFFF;
    public static final int TEXT = 0xFFEDEFF7;
    public static final int TEXT_DIM = 0xFF8C93A8;
    public static final int ACCENT = 0xFF7C5CFF;
    public static final int ACCENT_2 = 0xFF2EE6A8;
    public static final int WARN = 0xFFFF6B6B;

    public static float d;
    public static Typeface sans, mono;

    public static void init(Context c) {
        d = c.getResources().getDisplayMetrics().density;
        sans = Typeface.create("sans-serif", Typeface.NORMAL);
        mono = Typeface.create("monospace", Typeface.NORMAL);
    }

    public static int dp(float v) { return Math.round(v * d); }

    public static float sp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().scaledDensity;
    }

    public static int alpha(int color, float a) {
        return (color & 0x00FFFFFF) | (Math.round(255 * Math.max(0f, Math.min(1f, a))) << 24);
    }

    public static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return Color.rgb((int) (ar + (br - ar) * t), (int) (ag + (bg - ag) * t), (int) (ab + (bb - ab) * t));
    }

    public static Shader gradient(float w, int c1, int c2) {
        return new LinearGradient(0, 0, w, w, new int[]{c1, c2}, null, Shader.TileMode.CLAMP);
    }

    public static void haptic(View v, boolean heavy) {
        try {
            v.performHapticFeedback(heavy
                    ? HapticFeedbackConstants.LONG_PRESS
                    : HapticFeedbackConstants.KEYBOARD_TAP);
        } catch (Throwable ignored) {
        }
    }
}
