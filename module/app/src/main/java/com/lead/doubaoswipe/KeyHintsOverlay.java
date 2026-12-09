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
    private static final float BASE_H = 791f;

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
        // 只画标准 26 键高度；九宫格/手写等布局不显示，避免错位。
        if (Math.abs(h - BASE_H) > 40) {
            return;
        }
        Context ctx = host.getContext();
        Map<Character, String> map = ModuleHook.hintMap(ctx);
        if (map == null) {
            return; // 九宫格/手写等非 26 键布局不画提示
        }
        float sw = w / BASE_W;
        float dy = h - BASE_H;
        PAINT.setTextSize(24f * sw);
        drawRow(canvas, map, "QWERTYUIOP", ModuleHook.ROW1_X0, ModuleHook.ROW1_Y[0], sw, dy);
        drawRow(canvas, map, "ASDFGHJKL", ModuleHook.ROW2_X0, ModuleHook.ROW2_Y[0], sw, dy);
        drawRow(canvas, map, "ZXCVBNM", ModuleHook.ROW3_X0, ModuleHook.ROW3_Y[0], sw, dy);
    }

    private static void drawRow(Canvas canvas, Map<Character, String> map, String letters,
                                float x0, float top, float sw, float dy) {
        for (int i = 0; i < letters.length(); i++) {
            String sym = map.get(letters.charAt(i));
            if (sym == null || sym.isEmpty()) {
                continue;
            }
            float cx = (x0 + i * ModuleHook.PITCH) * sw;
            float baseline = (top + dy) + 34f * sw;
            canvas.drawText(sym, cx + 38f * sw, baseline, PAINT);
        }
    }
}
