package com.lead.doubaoswipe;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 默认映射：中文用全角符号，英文用半角 ASCII 符号。
 * 作者：雷光天翼。
 */
public final class MapDefaults {

    public static final String[] ROWS = {"QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM"};

    /** 默认气泡停留时长（毫秒），0 表示松手立即消失。 */
    public static final int DEFAULT_BUBBLE_MS = 120;

    private MapDefaults() {
    }

    /** 中文（全角）默认表：搜狗风格。 */
    public static Map<String, String> copyChinese() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("Q", "１"); m.put("W", "２"); m.put("E", "３"); m.put("R", "４");
        m.put("T", "５"); m.put("Y", "６"); m.put("U", "７"); m.put("I", "８");
        m.put("O", "９"); m.put("P", "０");
        m.put("A", "～"); m.put("S", "！"); m.put("D", "＠"); m.put("F", "＃");
        m.put("G", "％"); m.put("H", "＂"); m.put("J", "＇"); m.put("K", "＊");
        m.put("L", "？");
        m.put("Z", "（"); m.put("X", "）"); m.put("C", "－"); m.put("V", "＋");
        m.put("B", "＝"); m.put("N", "／"); m.put("M", "、");
        return m;
    }

    /** 英文（半角）默认表：与搜狗对照表一一对应，但使用 ASCII 字符。 */
    public static Map<String, String> copyEnglish() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("Q", "1"); m.put("W", "2"); m.put("E", "3"); m.put("R", "4");
        m.put("T", "5"); m.put("Y", "6"); m.put("U", "7"); m.put("I", "8");
        m.put("O", "9"); m.put("P", "0");
        m.put("A", "~"); m.put("S", "!"); m.put("D", "@"); m.put("F", "#");
        m.put("G", "%"); m.put("H", "\""); m.put("J", "'"); m.put("K", "*");
        m.put("L", "?");
        m.put("Z", "("); m.put("X", ")"); m.put("C", "-"); m.put("V", "+");
        m.put("B", "="); m.put("N", "/"); m.put("M", "\\");
        return m;
    }

    public static Map<String, String> copyFor(boolean english) {
        return english ? copyEnglish() : copyChinese();
    }

    /** v2 配置 JSON：{"v":2,"bubbleMs":120,"zh":{…},"en":{…}} */
    public static String buildJson(Map<String, String> zh, Map<String, String> en, int bubbleMs) {
        try {
            JSONObject o = new JSONObject();
            o.put("v", 2);
            o.put("bubbleMs", bubbleMs);
            o.put("zh", toJson(zh));
            o.put("en", toJson(en));
            return o.toString();
        } catch (Throwable t) {
            return "{\"v\":2,\"bubbleMs\":120}";
        }
    }

    public static String defaultJson() {
        return buildJson(copyChinese(), copyEnglish(), DEFAULT_BUBBLE_MS);
    }

    private static JSONObject toJson(Map<String, String> map) throws Exception {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, String> e : map.entrySet()) {
            o.put(e.getKey(), e.getValue() == null ? "" : e.getValue());
        }
        return o;
    }
}
