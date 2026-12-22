package com.iriver.ak.music;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

/** Read existing choices until the user saves an app-local override. */
public final class QueuePreferences {
    private QueuePreferences() {}

    private static SharedPreferences prefs(Context context) {
        Context app = context.getApplicationContext();
        return (app != null ? app : context).getSharedPreferences("akq_queue_v3", Context.MODE_PRIVATE);
    }

    public static int getInt(Context context, String key, int fallback) {
        SharedPreferences local = prefs(context);
        if (local.contains(key)) return local.getInt(key, fallback);
        return Settings.System.getInt(context.getContentResolver(), key, fallback);
    }

    public static int getInt(Context context, String key) throws Settings.SettingNotFoundException {
        SharedPreferences local = prefs(context);
        if (local.contains(key)) return local.getInt(key, 0);
        return Settings.System.getInt(context.getContentResolver(), key);
    }

    public static boolean putInt(Context context, String key, int value) {
        prefs(context).edit().putInt(key, value).apply();
        return true; // All five call sites discard the result.
    }
}
