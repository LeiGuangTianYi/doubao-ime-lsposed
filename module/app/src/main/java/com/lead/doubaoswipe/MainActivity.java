package com.lead.doubaoswipe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class MainActivity extends Activity {

    private final Map<String, String> zhMap = new LinkedHashMap<>();
    private final Map<String, String> enMap = new LinkedHashMap<>();
    private boolean english;
    private int bubbleMs = MapDefaults.DEFAULT_BUBBLE_MS;

    private LinearLayout grid;
    private Button tabZh;
    private Button tabEn;
    private TextView durLabel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        load();

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("豆包输入法 · 字母键上滑符号");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setPadding(0, 0, 0, dp(4));
        root.addView(title);

        TextView author = new TextView(this);
        author.setText("作者：雷光天翼");
        author.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        author.setTextColor(0xFF607D8B);
        author.setPadding(0, 0, 0, dp(10));
        root.addView(author);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabZh = tabButton("中文符号（全角）");
        tabEn = tabButton("英文符号（半角）");
        tabZh.setOnClickListener(v -> switchTab(false));
        tabEn.setOnClickListener(v -> switchTab(true));
        tabs.addView(tabZh, weightParams());
        tabs.addView(tabEn, weightParams());
        root.addView(tabs);

        TextView tip = new TextView(this);
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tip.setText("用法：在豆包输入法的 26 字母键上快速上滑，会出现符号气泡，松手后输入当前键配置的符号。\n"
                + "中文键盘使用「中文符号（全角）」表，英文键盘使用「英文符号（半角）」表；两套表可以分别自定义。\n"
                + "保存后会立即推送给正在运行的豆包键盘；若键盘当时没在运行，重新调出一次键盘后再次保存即可。\n\n"
                + "首次使用：在 LSPosed 管理器中启用本模块并勾选「豆包输入法」作用域，然后强行停止豆包输入法，重新调出键盘。");
        tip.setPadding(0, dp(8), 0, dp(10));
        root.addView(tip);

        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        root.addView(grid);

        durLabel = new TextView(this);
        durLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        durLabel.setPadding(0, dp(12), 0, 0);
        root.addView(durLabel);

        SeekBar durBar = new SeekBar(this);
        durBar.setMax(1000);
        durBar.setProgress(bubbleMs);
        durBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                bubbleMs = progress;
                updateDurLabel();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                persist();
                pushConfig();
                toast("气泡停留时长已保存：" + bubbleMs + " ms");
            }
        });
        root.addView(durBar);
        updateDurLabel();

        Button restore = new Button(this);
        restore.setText("恢复当前语言默认");
        restore.setOnClickListener(v -> {
            activeMap().clear();
            activeMap().putAll(MapDefaults.copyFor(english));
            persist();
            pushConfig();
            rebuildGrid();
            toast(english ? "已恢复英文默认" : "已恢复中文默认");
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        root.addView(restore, lp);

        Button restoreAll = new Button(this);
        restoreAll.setText("恢复中英文全部默认");
        restoreAll.setOnClickListener(v -> {
            zhMap.clear();
            zhMap.putAll(MapDefaults.copyChinese());
            enMap.clear();
            enMap.putAll(MapDefaults.copyEnglish());
            bubbleMs = MapDefaults.DEFAULT_BUBBLE_MS;
            persist();
            pushConfig();
            rebuildGrid();
            toast("已恢复中英文全部默认");
        });
        root.addView(restoreAll);

        TextView footer = new TextView(this);
        footer.setText("作者：雷光天翼 ｜ 豆包输入法上滑符号模块 v0.6");
        footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        footer.setTextColor(0xFF9E9E9E);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(16), 0, 0);
        root.addView(footer);

        updateTabs();
        rebuildGrid();
        setContentView(scroll);
    }

    private Button tabButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setAllCaps(false);
        return b;
    }

    private void switchTab(boolean toEnglish) {
        if (english == toEnglish) {
            return;
        }
        english = toEnglish;
        updateTabs();
        rebuildGrid();
    }

    private void updateTabs() {
        tabZh.setAlpha(english ? 0.55f : 1f);
        tabEn.setAlpha(english ? 1f : 0.55f);
    }

    private Map<String, String> activeMap() {
        return english ? enMap : zhMap;
    }

    private void rebuildGrid() {
        grid.removeAllViews();
        Map<String, String> map = activeMap();
        for (String row : MapDefaults.ROWS) {
            LinearLayout rowView = new LinearLayout(this);
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < row.length(); i++) {
                String key = String.valueOf(row.charAt(i));
                rowView.addView(keyButton(key, map), weightParams());
            }
            grid.addView(rowView);
        }
    }

    private ViewGroup.LayoutParams weightParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        return lp;
    }

    private Button keyButton(String key, Map<String, String> map) {
        Button b = new Button(this);
        String sym = map.get(key);
        if (sym == null || sym.isEmpty()) {
            sym = "（无）";
        }
        b.setText(key + "\n" + sym);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(v -> editKey(key));
        return b;
    }

    private void editKey(String key) {
        Map<String, String> map = activeMap();
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setText(map.containsKey(key) ? map.get(key) : "");
        et.setHint("输入上滑时要插入的符号（可留空禁用）");
        new AlertDialog.Builder(this)
                .setTitle("设置 " + (english ? "英文" : "中文") + " " + key + " 键上滑符号")
                .setView(et)
                .setPositiveButton("保存", (d, w) -> {
                    String s = et.getText().toString();
                    if (s.isEmpty()) {
                        map.remove(key);
                    } else {
                        map.put(key, s);
                    }
                    persist();
                    pushConfig();
                    rebuildGrid();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void load() {
        zhMap.putAll(MapDefaults.copyChinese());
        enMap.putAll(MapDefaults.copyEnglish());
        SharedPreferences sp = getSharedPreferences(ConfigProvider.PREF_FILE, MODE_PRIVATE);
        String json = sp.getString(ConfigProvider.PREF_KEY_MAP, null);
        if (json == null || json.isEmpty()) {
            return;
        }
        try {
            JSONObject o = new JSONObject(json);
            if (o.has("zh") || o.has("en")) {
                bubbleMs = o.optInt("bubbleMs", MapDefaults.DEFAULT_BUBBLE_MS);
                zhMap.clear();
                fill(zhMap, o.optJSONObject("zh"));
                enMap.clear();
                fill(enMap, o.optJSONObject("en"));
            } else {
                // 兼容 v1 配置：旧版只有一套半角表，归入英文表；中文表保留全角默认。
                fill(enMap, o);
            }
        } catch (Throwable ignored) {
        }
    }

    private void fill(Map<String, String> out, JSONObject obj) {
        if (obj == null) {
            return;
        }
        Iterator<String> it = obj.keys();
        while (it.hasNext()) {
            String k = it.next();
            out.put(k, obj.optString(k, ""));
        }
    }

    private void persist() {
        SharedPreferences sp = getSharedPreferences(ConfigProvider.PREF_FILE, MODE_PRIVATE);
        sp.edit().putString(ConfigProvider.PREF_KEY_MAP,
                MapDefaults.buildJson(zhMap, enMap, bubbleMs)).apply();
    }

    private void updateDurLabel() {
        durLabel.setText("气泡停留时长：" + bubbleMs + " ms"
                + (bubbleMs == 0 ? "（松手立即消失）" : "（松手后保留的时间）"));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    /** 把当前配置推送给正在运行的豆包输入法进程（其数据目录与 App 隔离，只能走广播）。 */
    private void pushConfig() {
        try {
            Intent i = new Intent("com.lead.doubaoswipe.CONFIG");
            i.setPackage("com.bytedance.android.doubaoime");
            i.putExtra("map", MapDefaults.buildJson(zhMap, enMap, bubbleMs));
            sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        pushConfig();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
