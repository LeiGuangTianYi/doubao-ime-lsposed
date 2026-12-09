package com.lead.doubaoswipe;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 豆包输入法（com.bytedance.android.doubaoime）LSPosed 模块：
 * 26 字母键上滑 -> 弹出符号气泡 -> 松手提交自定义符号。
 * 中文键盘提交全角符号，英文键盘提交半角符号。
 * 作者：雷光天翼。
 */
public class ModuleHook implements IXposedHookLoadPackage {

    private static final String TAG = "DoubaoSwipe";
    private static final String TARGET_PKG = "com.bytedance.android.doubaoime";
    private static final String PREF_FILE = "com.bytedance.android.doubaoime_preferences";
    private static final String PREF_KEY_FUSIYIN = "enable_key_fusiyin";
    private static final String ACTION_CONFIG = "com.lead.doubaoswipe.CONFIG";
    private static final String CONFIG_SP = "doubaoswipe";
    private static final String CONFIG_KEY = "map";

    private static final String KB_VIEW_CLASS = "com.bytedance.android.input.keyboard.KeyboardView";
    private static final String KJNI_CLASS = "com.bytedance.android.doubaoime.KeyboardJni";
    private static final String MODE_CLASS = "ya.a"; // 豆包的当前输入方式（KeyboardInputMode）

    // —— 键位几何（基于本机 1080x791 的 26 键渲染实测，按视图尺寸等比缩放）——
    private static final float BASE_W = 1080f;
    private static final float BASE_H = 791f;
    static final float PITCH = 106.4f;
    static final float ROW1_X0 = 60.5f;    // Q 键中心
    static final float ROW2_X0 = 114f;     // A 键中心
    static final float ROW3_X0 = 220.5f;   // Z 键中心
    private static final float ROW3_LEFT = 170f;   // 分词键右缘
    private static final float ROW3_RIGHT = 912f;  // 退格键左缘
    static final float[] ROW1_Y = {169f, 301f};
    static final float[] ROW2_Y = {326f, 458f};
    static final float[] ROW3_Y = {484f, 614f};
    private static final String ROW1 = "QWERTYUIOP";
    private static final String ROW2 = "ASDFGHJKL";
    private static final String ROW3 = "ZXCVBNM";

    private static volatile Class<?> sKbViewClass;
    private static volatile Class<?> sKJniClass;
    private static volatile Class<?> sModeClass;
    private static volatile boolean sPrefChecked;
    private static volatile boolean sBubbleShowing;
    private static volatile boolean sReceiverRegistered;
    private static volatile WeakReference<View> sHintHost;
    private static volatile Cfg sCfg;
    private static volatile String sModeName;
    private static volatile boolean sModeEnglish;
    private static volatile boolean sMode26 = true;
    private static volatile long sModeTs;
    private static volatile long sHintLogTs;
    private static Gesture sGesture;
    private static Runnable sHideTask;

    private static class Gesture {
        float downX;
        float downY;
        String symbol;
        boolean triggered;
        boolean english;
    }

    private static class Cfg {
        HashMap<Character, String> zh = new HashMap<>();
        HashMap<Character, String> en = new HashMap<>();
        int bubbleMs = MapDefaults.DEFAULT_BUBBLE_MS;
        long ts;
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (!TARGET_PKG.equals(lpparam.packageName)) {
            return;
        }
        XposedBridge.log(TAG + ": loaded in process=" + lpparam.processName);
        final ClassLoader cl = lpparam.classLoader;

        try {
            sKbViewClass = XposedHelpers.findClass(KB_VIEW_CLASS, cl);
            XposedHelpers.findAndHookMethod(sKbViewClass, "onTouchEvent",
                    MotionEvent.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            handleTouch(param);
                        }
                    });
            XposedBridge.log(TAG + ": hooked KeyboardView.onTouchEvent");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook KeyboardView failed: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod(sKbViewClass, "onDraw",
                    android.graphics.Canvas.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            View host = (View) param.thisObject;
                            sHintHost = new WeakReference<>(host);
                            KeyHintsOverlay.draw((android.graphics.Canvas) param.args[0], host);
                        }
                    });
            XposedBridge.log(TAG + ": hooked KeyboardView.onDraw");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook onDraw failed: " + t);
        }

        try {
            sKJniClass = XposedHelpers.findClass(KJNI_CLASS, cl);
            XposedHelpers.findAndHookMethod(sKJniClass, "updateSettingsBooleanValue",
                    String.class, boolean.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            String key = (String) param.args[0];
                            boolean val = (Boolean) param.args[1];
                            if (PREF_KEY_FUSIYIN.equals(key) && val) {
                                XposedBridge.log(TAG + ": force " + PREF_KEY_FUSIYIN + " -> false");
                                param.args[1] = false;
                            }
                        }
                    });
            XposedBridge.log(TAG + ": hooked KeyboardJni.updateSettingsBooleanValue");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook KeyboardJni failed: " + t);
        }

        try {
            sModeClass = XposedHelpers.findClass(MODE_CLASS, cl);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": find mode helper failed: " + t);
        }

        try {
            // 输入法服务一创建就注册配置广播接收器，这样 App 在键盘隐藏时保存也能送达。
            Class<?> svc = XposedHelpers.findClass("com.bytedance.android.doubaoime.ImeService", cl);
            XposedHelpers.findAndHookMethod(svc, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    ensureConfigReceiver((Context) param.thisObject);
                }
            });
            XposedBridge.log(TAG + ": hooked ImeService.onCreate");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook ImeService failed: " + t);
        }
    }

    // ------------------------- 输入方式（中文/英文） -------------------------

    /** 读取豆包当前键盘类型；只缓存 300ms，避免 onDraw 每帧读配置。 */
    private static void refreshMode() {
        long now = SystemClock.elapsedRealtime();
        if (sModeTs != 0 && now - sModeTs < 300) {
            return;
        }
        sModeTs = now;

        // 优先用 native 的真实状态：IsEnglishKeyboard() 反映“当前是否英文键盘”。
        // 注意 ya.a.f() 返回的是设置里的默认输入方式（切到英文后仍是 PY26），不能用来判断。
        boolean en = false;
        boolean nativeOk = false;
        try {
            if (sKJniClass != null) {
                Object jni = XposedHelpers.callStaticMethod(sKJniClass, "getKeyboardJni");
                if (jni != null) {
                    Object v = XposedHelpers.callMethod(jni, "IsEnglishKeyboard");
                    if (v instanceof Boolean) {
                        en = (Boolean) v;
                        nativeOk = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        sModeEnglish = en;
        sMode26 = true;

        try {
            if (sModeClass != null) {
                Object o = XposedHelpers.callStaticMethod(sModeClass, "f");
                sModeName = (o instanceof Enum) ? ((Enum<?>) o).name() : String.valueOf(o);
            }
        } catch (Throwable t) {
            sModeName = "?";
        }
        if (!nativeOk) {
            sModeEnglish = "ENGLISH26".equals(sModeName);
            sMode26 = sModeEnglish || "PY26".equals(sModeName);
        }
    }

    // ------------------------- 触摸处理 -------------------------

    private static void handleTouch(XC_MethodHook.MethodHookParam param) {
        View view = (View) param.thisObject;
        MotionEvent ev = (MotionEvent) param.args[0];
        int action = ev.getActionMasked();

        if (ev.getPointerCount() > 1) {
            if (sGesture != null) {
                sGesture = null;
                hideBubble(view);
            }
            return;
        }

        float x = ev.getX();
        float y = ev.getY();

        if (action == MotionEvent.ACTION_DOWN) {
            forcePrefOffOnce(view.getContext());
            ensureConfigReceiver(view.getContext());
            refreshMode();
            if (sBubbleShowing) {
                hideBubble(view);
            }
            if (!sMode26) {
                sGesture = null;
                return;
            }
            Cfg cfg = loadCfg(view.getContext());
            HashMap<Character, String> map = sModeEnglish ? cfg.en : cfg.zh;
            char key = keyAt(x, y, view.getWidth(), view.getHeight());
            String sym = key == 0 ? null : map.get(key);
            Gesture g = new Gesture();
            g.downX = x;
            g.downY = y;
            g.symbol = sym;
            g.english = sModeEnglish;
            sGesture = g;
            XposedBridge.log(TAG + ": DOWN x=" + x + " y=" + y
                    + " view=" + view.getWidth() + "x" + view.getHeight()
                    + " loc=" + locOf(view)
                    + " mode=" + sModeName + " en=" + sModeEnglish
                    + " key=" + (key == 0 ? "-" : String.valueOf(key)) + " sym=" + sym);
            return;
        }

        Gesture g = sGesture;
        if (g == null) {
            return;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            if (!g.triggered && g.symbol != null && !g.symbol.isEmpty()) {
                float dy = g.downY - y;
                float dx = Math.abs(x - g.downX);
                if (dy > dp(view.getContext(), 34) && dx < dp(view.getContext(), 54)) {
                    g.triggered = true;
                    showBubble(view, g.symbol, g.downX, g.downY);
                    XposedBridge.log(TAG + ": SWIPE-UP dy=" + dy + " dx=" + dx
                            + " sym=" + g.symbol + " mode=" + (g.english ? "EN" : "ZH"));
                }
            }
            if (g.triggered) {
                param.setResult(Boolean.TRUE);
            }
            return;
        }

        if (action == MotionEvent.ACTION_UP) {
            if (g.triggered) {
                cancelNative(param, view, ev);
                commitSymbol(g.symbol, view.getContext());
                hideBubbleLater(view, loadCfg(view.getContext()).bubbleMs);
                sGesture = null;
                param.setResult(Boolean.TRUE);
                return;
            }
            sGesture = null;
            return;
        }

        if (action == MotionEvent.ACTION_CANCEL) {
            sGesture = null;
            hideBubble(view);
        }
    }

    private static void cancelNative(XC_MethodHook.MethodHookParam param, View view, MotionEvent ev) {
        try {
            MotionEvent cancel = MotionEvent.obtain(ev.getDownTime(), ev.getEventTime(),
                    MotionEvent.ACTION_CANCEL, ev.getX(), ev.getY(), ev.getMetaState());
            XposedBridge.invokeOriginalMethod(param.method, param.thisObject, new Object[]{cancel});
            cancel.recycle();
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": inject CANCEL failed: " + t);
        }
    }

    // ------------------------- 键位识别 -------------------------

    private static char keyAt(float x, float y, int w, int h) {
        if (w <= 0 || h <= 0) {
            return 0;
        }
        float px = x * (BASE_W / w);
        // 不同机型/输入状态下（候选条、语音条、深色主题等）键盘总高会变，但四行键位的相对高度
        // 基本稳定（1080x791 与 1200x874 实测都落在同一组比例内），因此按高度比例分行。
        float fy = y / h;
        if (fy < 0.21f || fy > 0.80f) {
            return 0;
        }

        if (fy < 0.395f) {
            int i = Math.round((px - ROW1_X0) / PITCH);
            if (i >= 0 && i < ROW1.length()) {
                return ROW1.charAt(i);
            }
            return 0;
        }
        if (fy < 0.597f) {
            int i = Math.round((px - ROW2_X0) / PITCH);
            if (i >= 0 && i < ROW2.length()) {
                return ROW2.charAt(i);
            }
            return 0;
        }
        if (fy <= 0.796f) {
            if (px < ROW3_LEFT || px > ROW3_RIGHT) {
                return 0;
            }
            int i = Math.round((px - ROW3_X0) / PITCH);
            if (i >= 0 && i < ROW3.length()) {
                return ROW3.charAt(i);
            }
        }
        return 0;
    }

    // ------------------------- 配置 -------------------------

    private static final BroadcastReceiver CONFIG_RECEIVER = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            try {
                String json = intent.getStringExtra(CONFIG_KEY);
                if (json == null || json.isEmpty()) {
                    return;
                }
                context.getSharedPreferences(CONFIG_SP, Context.MODE_PRIVATE)
                        .edit().putString(CONFIG_KEY, json).commit();
                sCfg = null;
                View host = sHintHost != null ? sHintHost.get() : null;
                if (host != null) {
                    host.invalidate();
                }
                XposedBridge.log(TAG + ": config pushed by app, bytes=" + json.length());
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": config receiver failed: " + t);
            }
        }
    };

    private static void ensureConfigReceiver(Context ctx) {
        if (sReceiverRegistered) {
            return;
        }
        sReceiverRegistered = true;
        try {
            Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            IntentFilter filter = new IntentFilter(ACTION_CONFIG);
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(CONFIG_RECEIVER, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(CONFIG_RECEIVER, filter);
            }
            XposedBridge.log(TAG + ": config receiver registered");
        } catch (Throwable t) {
            sReceiverRegistered = false;
            XposedBridge.log(TAG + ": register config receiver failed: " + t);
        }
    }

    static Map<Character, String> hintMap(Context ctx) {
        refreshMode();
        Map<Character, String> m = null;
        if (sMode26) {
            Cfg cfg = loadCfg(ctx);
            m = sModeEnglish ? cfg.en : cfg.zh;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - sHintLogTs > 1000) {
            sHintLogTs = now;
            XposedBridge.log(TAG + ": hintMap en=" + sModeEnglish + " mode=" + sModeName
                    + " size=" + (m == null ? 0 : m.size()));
        }
        return m;
    }

    private static Cfg loadCfg(Context ctx) {
        long now = SystemClock.elapsedRealtime();
        Cfg cached = sCfg;
        if (cached != null && now - cached.ts < 3000) {
            return cached;
        }
        Cfg cfg = defaults();
        try {
            // 模块 App 的数据目录在本机被「应用数据隔离」保护，跨应用读不到；
            // 因此配置经广播送到输入法进程，再缓存在输入法自己的私有 prefs 里。
            String saved = ctx.getSharedPreferences(CONFIG_SP, Context.MODE_PRIVATE)
                    .getString(CONFIG_KEY, null);
            if (saved != null && saved.length() > 0) {
                cfg = parse(saved);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": read cached config failed, use defaults: " + t);
        }
        cfg.ts = now;
        sCfg = cfg;
        return cfg;
    }

    private static Cfg defaults() {
        Cfg c = new Cfg();
        for (Map.Entry<String, String> e : MapDefaults.copyChinese().entrySet()) {
            c.zh.put(e.getKey().charAt(0), e.getValue());
        }
        for (Map.Entry<String, String> e : MapDefaults.copyEnglish().entrySet()) {
            c.en.put(e.getKey().charAt(0), e.getValue());
        }
        c.bubbleMs = MapDefaults.DEFAULT_BUBBLE_MS;
        return c;
    }

    private static Cfg parse(String json) throws Exception {
        JSONObject o = new JSONObject(json);
        Cfg c = new Cfg();
        if (o.has("zh") || o.has("en")) {
            c.bubbleMs = clampMs(o.optInt("bubbleMs", MapDefaults.DEFAULT_BUBBLE_MS));
            // 新格式：给出的就是完整表，缺的键视为禁用。
            fill(c.zh, o.optJSONObject("zh"));
            fill(c.en, o.optJSONObject("en"));
        } else {
            // 兼容 v1：顶层只有 26 个字母，全部按中文表处理。
            fill(c.zh, o);
            for (Map.Entry<String, String> e : MapDefaults.copyEnglish().entrySet()) {
                c.en.put(e.getKey().charAt(0), e.getValue());
            }
            c.bubbleMs = MapDefaults.DEFAULT_BUBBLE_MS;
        }
        return c;
    }

    private static void fill(HashMap<Character, String> out, JSONObject obj) {
        if (obj == null) {
            return;
        }
        Iterator<String> it = obj.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (k.length() != 1) {
                continue;
            }
            String v = obj.optString(k, "");
            if (v != null && !v.isEmpty()) {
                out.put(k.charAt(0), v);
            }
        }
    }

    private static int clampMs(int ms) {
        if (ms < 0) {
            return 0;
        }
        return Math.min(ms, 2000);
    }

    private static void forcePrefOffOnce(Context ctx) {
        if (sPrefChecked) {
            return;
        }
        sPrefChecked = true;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
            boolean cur = sp.getBoolean(PREF_KEY_FUSIYIN, false);
            XposedBridge.log(TAG + ": pref " + PREF_KEY_FUSIYIN + " at touch=" + cur);
            if (cur) {
                sp.edit().putBoolean(PREF_KEY_FUSIYIN, false).commit();
                XposedBridge.log(TAG + ": pref forced false");
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": pref access failed: " + t);
        }
        try {
            if (sKJniClass != null) {
                XposedHelpers.callStaticMethod(sKJniClass, "updateSettingsBooleanValue",
                        PREF_KEY_FUSIYIN, false);
                XposedBridge.log(TAG + ": pushed fusiyin=false to engine");
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": push fusiyin=false failed: " + t);
        }
    }

    // ------------------------- 气泡与提交 -------------------------

    private static void showBubble(View view, String symbol, float downX, float downY) {
        if (symbol == null || symbol.isEmpty()) {
            return;
        }
        try {
            Method m = sKbViewClass.getDeclaredMethod("showFusiyinSingleBubble",
                    String.class, int.class, int.class);
            m.setAccessible(true);
            float density = view.getContext().getResources().getDisplayMetrics().density;
            int halfBubble = (int) (40 * density);
            int margin = (int) (8 * density);
            int w = view.getWidth();
            int bx = (int) downX;
            if (bx < halfBubble + margin) {
                bx = halfBubble + margin;
            } else if (bx > w - halfBubble - margin) {
                bx = w - halfBubble - margin;
            }
            int by = (int) (18 * density);
            m.invoke(null, symbol, bx, by);
            sBubbleShowing = true;
            XposedBridge.log(TAG + ": bubble at " + bx + "," + by + " sym=" + symbol);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": showBubble failed: " + t);
        }
    }

    private static void hideBubbleLater(View view, int delayMs) {
        if (delayMs <= 0) {
            hideBubble(view);
            return;
        }
        final Runnable r = new Runnable() {
            @Override
            public void run() {
                hideBubbleNow();
                sBubbleShowing = false;
                sHideTask = null;
            }
        };
        sHideTask = r;
        view.postDelayed(r, delayMs);
    }

    private static void hideBubble(View view) {
        if (sHideTask != null) {
            view.removeCallbacks(sHideTask);
            sHideTask = null;
        }
        hideBubbleNow();
        sBubbleShowing = false;
    }

    private static void hideBubbleNow() {
        try {
            Method m = sKbViewClass.getDeclaredMethod("hideFusiyinSingleBubble");
            m.setAccessible(true);
            m.invoke(null);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hideBubble failed: " + t);
        }
    }

    private static void commitSymbol(String symbol, Context ctx) {
        if (symbol == null || symbol.isEmpty()) {
            return;
        }
        try {
            Object inst = XposedHelpers.callStaticMethod(sKJniClass, "getKeyboardJni");
            if (inst != null) {
                XposedHelpers.callMethod(inst, "commitSymbol", symbol, true);
                XposedBridge.log(TAG + ": commitSymbol(" + symbol + ", true) ok");
                return;
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": commitSymbol failed: " + t);
        }
        try {
            if (ctx instanceof android.inputmethodservice.InputMethodService) {
                android.view.inputmethod.InputConnection ic =
                        ((android.inputmethodservice.InputMethodService) ctx).getCurrentInputConnection();
                if (ic != null) {
                    ic.commitText(symbol, 1);
                    XposedBridge.log(TAG + ": commitText(" + symbol + ") ok");
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": commitText fallback failed: " + t);
        }
    }

    private static String locOf(View v) {
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        return loc[0] + "," + loc[1];
    }

    private static float dp(Context ctx, float v) {
        return v * ctx.getResources().getDisplayMetrics().density;
    }
}
