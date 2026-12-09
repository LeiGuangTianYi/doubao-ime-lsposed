package com.lead.doubaoswipe;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * 只读配置提供者：豆包输入法进程内的模块代码通过它读取当前映射 JSON。
 * 导出且无权限要求（内容只是按键符号表，不涉及隐私）。
 */
public class ConfigProvider extends ContentProvider {

    public static final String AUTHORITY = "com.lead.doubaoswipe.config";
    public static final String PATH_MAP = "map";
    public static final String PREF_FILE = "config";
    public static final String PREF_KEY_MAP = "map";

    public static Uri mapUri() {
        return Uri.parse("content://" + AUTHORITY + "/" + PATH_MAP);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        String json = MapDefaults.defaultJson();
        Context ctx = getContext();
        if (ctx != null) {
            SharedPreferences sp = ctx.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
            String saved = sp.getString(PREF_KEY_MAP, null);
            if (saved != null && saved.length() > 0) {
                json = saved;
            }
        }
        MatrixCursor c = new MatrixCursor(new String[]{"map"});
        c.addRow(new Object[]{json});
        return c;
    }

    @Override
    public String getType(Uri uri) {
        return "text/plain";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("read only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read only");
    }
}
