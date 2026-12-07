package com.campusscheduler.ai.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;

import com.campusscheduler.ai.models.User;

import java.util.HashMap;
import java.util.Map;

/**
 * Centralized Three-Theme manager supporting Light, Dark, and System Default
 * across all Android Activities, Dialogs, and Menus.
 */
public class ThemeHelper {

    public static final String MODE_LIGHT = "light";
    public static final String MODE_DARK = "dark";
    public static final String MODE_SYSTEM = "system";

    private static final String PREF_NAME = "campus_theme_prefs";
    private static final String KEY_THEME_MODE = "theme_mode";

    public static String normalizeMode(String raw) {
        if (raw == null) return MODE_SYSTEM;
        String lower = raw.trim().toLowerCase();
        if (MODE_DARK.equals(lower) || MODE_LIGHT.equals(lower) || MODE_SYSTEM.equals(lower)) {
            return lower;
        }
        return MODE_SYSTEM;
    }

    public static String getSavedThemeMode(Context ctx) {
        if (ctx == null) return MODE_SYSTEM;
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return normalizeMode(prefs.getString(KEY_THEME_MODE, MODE_SYSTEM));
    }

    public static void saveThemeModeLocal(Context ctx, String mode) {
        if (ctx == null) return;
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_THEME_MODE, normalizeMode(mode)).apply();
    }

    public static void applySavedTheme(Context ctx) {
        applyMode(getSavedThemeMode(ctx));
    }

    public static void applyMode(String mode) {
        String clean = normalizeMode(mode);
        if (MODE_DARK.equals(clean)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else if (MODE_LIGHT.equals(clean)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        }
    }

    public static boolean isCurrentlyNight(Context ctx) {
        if (ctx == null) return false;
        int flags = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return flags == Configuration.UI_MODE_NIGHT_YES;
    }

    public static String getDisplayLabel(Context ctx, String mode) {
        String clean = normalizeMode(mode);
        if (MODE_DARK.equals(clean)) return "Dark Theme";
        if (MODE_LIGHT.equals(clean)) return "White / Light Theme";
        boolean sysNight = isCurrentlyNight(ctx);
        return "System Default (" + (sysNight ? "Dark" : "Light") + ")";
    }

    public static void setThemeAndSync(Context ctx, String mode, User currentUser) {
        String clean = normalizeMode(mode);
        saveThemeModeLocal(ctx, clean);
        applyMode(clean);

        if (currentUser != null && currentUser.getUid() != null && !currentUser.getUid().trim().isEmpty()) {
            currentUser.setThemePreference(clean);
            Map<String, Object> upd = new HashMap<>();
            upd.put("themePreference", clean);
            upd.put("themeUpdatedAt", System.currentTimeMillis());
            FirebaseHelper.getUsersRef().document(currentUser.getUid())
                    .set(upd, com.google.firebase.firestore.SetOptions.merge());
        }
    }

    public static void syncFromUserProfileOnLogin(Context ctx, User user) {
        if (user == null || user.getThemePreference() == null) return;
        String pref = normalizeMode(user.getThemePreference());
        if (MODE_DARK.equals(pref) || MODE_LIGHT.equals(pref)) {
            saveThemeModeLocal(ctx, pref);
            applyMode(pref);
        }
    }

    public static void showThemePickerDialog(Activity activity, User currentUser, Runnable onChanged) {
        String current = getSavedThemeMode(activity);
        final String[] modes = {MODE_LIGHT, MODE_DARK, MODE_SYSTEM};
        String[] labels = {
                "☀  White / Light Theme",
                "🌙  Dark Theme",
                "📱  System Default Theme (" + (isCurrentlyNight(activity) ? "Dark" : "Light") + ")"
        };
        int checked = 2;
        if (MODE_LIGHT.equals(current)) checked = 0;
        else if (MODE_DARK.equals(current)) checked = 1;

        new AlertDialog.Builder(activity)
                .setTitle("Select App Theme")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    String chosen = modes[which];
                    setThemeAndSync(activity, chosen, currentUser);
                    dialog.dismiss();
                    if (onChanged != null) onChanged.run();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
