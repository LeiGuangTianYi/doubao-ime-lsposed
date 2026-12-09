package com.lead.doubaoswipe;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import java.util.Map;

/**
 * 键帽右上角的自定义符号提示。
 *
 * 豆包键帽角标由 native 绘制，关掉原生 fusiyin 后就不显示；这里在 KeyboardView 的
 * dispatchDraw 之后直接画一层，避免插入子 View 带来的布局时序问题。
 */
public final class KeyHintsOverlay {

    private static final float BASE_W = 1080f;

    // 四行键位相对键盘视图高度的比例（1080x791 与 1200x874 实测基本一致）。
    private static final float ROW1_TOP = 0.223f;
    private static final float ROW2_TOP = 0.416f;
    private static final float ROW3_TOP = 0.616f;

    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);

    static {
        PAINT.setColor(0xC8B6BEC6);
        PAINT.setTextAlign(Paint.Align.RIGHT);
    }

    private KeyHintsOverlay() {
    }

    public static void draw(Canvas canvas, View host) {
        int w = host.getWidth();
        int h = host.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        // 只画竖屏标准键盘高度；横屏/九宫格/手写等布局不显示，避免错位。
        if (h < 700 || h > 1000) {
            return;
        }
        Context ctx = host.getContext();
        Map<Character, String> map = ModuleHook.hintMap(ctx);
        if (map == null) {
            return; // 九宫格/手写等非 26 键布局不画提示
        }
        float sw = w / BASE_W;
        PAINT.setTextSize(24f * sw);
        drawRow(canvas, map, "QWERTYUIOP", ModuleHook.ROW1_X0, ROW1_TOP * h, sw);
        drawRow(canvas, map, "ASDFGHJKL", ModuleHook.ROW2_X0, ROW2_TOP * h, sw);
        drawRow(canvas, map, "ZXCVBNM", ModuleHook.ROW3_X0, ROW3_TOP * h, sw);
    }

    private static void drawRow(Canvas canvas, Map<Character, String> map, String letters,
                                float x0, float top, float sw) {
        for (int i = 0; i < letters.length(); i++) {
            String sym = map.get(letters.charAt(i));
            if (sym == null || sym.isEmpty()) {
                continue;
            }
            float cx = (x0 + i * ModuleHook.PITCH) * sw;
            float baseline = top + 34f * sw;
            canvas.drawText(sym, cx + 38f * sw, baseline, PAINT);
        }
    }
}
