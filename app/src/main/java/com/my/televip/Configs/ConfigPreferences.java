package com.my.televip.Configs;

import android.app.Activity;
import android.content.SharedPreferences;

import com.my.televip.application.ApplicationLoaderHook;
import com.my.televip.logging.Logger;

public class ConfigPreferences {

    private static SharedPreferences sharedPreferences;


    public static void init(){
        sharedPreferences = ApplicationLoaderHook.getApplicationContext().getSharedPreferences("TeleVip", Activity.MODE_PRIVATE);
    }

    public static boolean getBoolean(String key) {
        return getBoolean(key, false);
    }

    /** The switch's setting, or {@code byDefault} until the user has set it. */
    public static boolean getBoolean(String key, boolean byDefault) {
        if (sharedPreferences == null || key == null) return byDefault;
        try {
            return sharedPreferences.getBoolean(key, byDefault);
        } catch (ClassCastException e) {
            sharedPreferences.edit().remove(key).apply();
            return byDefault;
        }
    }

    public static boolean contains(String key) {
        return sharedPreferences != null && key != null && sharedPreferences.contains(key);
    }

    public static void putBoolean(String key, boolean b) {
        if (sharedPreferences == null || key == null) return;
        try {
            sharedPreferences.edit().putBoolean(key, b).apply();
        } catch (ClassCastException e) {
            sharedPreferences.edit().remove(key).apply();
        }
    }
    public static int getInt(String key) {
        return getInt(key, 0);
    }

    public static int getInt(String key, int byDefault) {
        if (sharedPreferences == null || key == null) return byDefault;
        try {
            return sharedPreferences.getInt(key, byDefault);
        } catch (ClassCastException e) {
            sharedPreferences.edit().remove(key).apply();
            return byDefault;
        }
    }

    public static void putInt(String key, int var) {
        if (sharedPreferences == null || key == null) return;
        try {
            sharedPreferences.edit().putInt(key, var).apply();
        } catch (ClassCastException e) {
            sharedPreferences.edit().remove(key).apply();
        }
    }

    public static long getLong(String key) {
        if (sharedPreferences == null || key == null) return 0;
        try {
            return sharedPreferences.getLong(key, 0);
        } catch (ClassCastException e) {
            sharedPreferences.edit().remove(key).apply();
            return 0;
        }
    }

    public static void putLong(String key, long var) {
        if (sharedPreferences == null || key == null) return;
        try {
            sharedPreferences.edit().putLong(key, var).apply();
        } catch (ClassCastException e) {
            sharedPreferences.edit().remove(key).apply();
        }
    }

    public static String getString(String key) {
        if (sharedPreferences == null || key == null) return null;
        try {
            return sharedPreferences.getString(key, null);
        } catch (ClassCastException e) {

            sharedPreferences.edit().remove(key).apply();
            return null;
        }
    }

    public static void putString(String key, String v) {
        if (sharedPreferences == null || key == null) return;
        try {
            sharedPreferences.edit().putString(key, v).apply();
        } catch (ClassCastException e) {
            sharedPreferences.edit().remove(key).apply();
        }
    }

    public static void remove(String key){
        if (sharedPreferences == null || key == null) return;
        try {
            sharedPreferences.edit().remove(key).apply();
        } catch (Throwable t){
            Logger.e(t);
        }
    }

}
