package org.linote.mu300controller;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.Button;

/** Small native-View design system; intentionally has no Compose or external UI dependency. */
final class Ui {
    static final int BUTTON_SECONDARY = 0;
    static final int BUTTON_PRIMARY = 1;
    static final int BUTTON_DANGER = 2;

    static final int ACCENT = Color.rgb(0, 121, 255);
    static final int SUCCESS = Color.rgb(36, 145, 88);
    static final int WARNING = Color.rgb(190, 120, 0);
    static int DANGER;

    static boolean DARK;
    static int BG;
    static int SURFACE;
    static int SURFACE_HIGH;
    static int BORDER;
    static int TEXT;
    static int MUTED;

    private Ui() { }

    static void applyTheme(Context context) {
        int mask = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        DARK = mask == Configuration.UI_MODE_NIGHT_YES;
        if (DARK) {
            BG = Color.rgb(16, 17, 20);
            SURFACE = Color.rgb(28, 29, 33);
            SURFACE_HIGH = Color.rgb(41, 43, 48);
            BORDER = Color.rgb(54, 57, 64);
            TEXT = Color.rgb(245, 246, 248);
            MUTED = Color.rgb(169, 173, 183);
            DANGER = Color.rgb(255, 115, 120);
        } else {
            BG = Color.rgb(245, 245, 247);
            SURFACE = Color.WHITE;
            SURFACE_HIGH = Color.rgb(242, 242, 247);
            BORDER = Color.rgb(229, 229, 234);
            TEXT = Color.rgb(28, 29, 33);
            MUTED = Color.rgb(111, 119, 128);
            DANGER = Color.rgb(190, 48, 55);
        }
    }

    static void applySystemBarTheme(Activity activity) {
        try {
            Window window = activity.getWindow();
            window.setStatusBarColor(BG);
            window.setNavigationBarColor(BG);
            View decor = window.getDecorView();
            int flags = decor.getSystemUiVisibility();
            int lightBars = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility(DARK ? flags & ~lightBars : flags | lightBars);
        } catch (RuntimeException ignored) {
            // Keep the app usable on vendor builds with incomplete system-bar implementations.
        }
    }

    /** Android 15 enforces edge-to-edge for target SDK 35; keep content clear of cutouts and system bars. */
    static void applySystemBars(Activity activity, View root) {
        if (Build.VERSION.SDK_INT < 35) return;
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets safe = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    static GradientDrawable rounded(int fill, int radiusPx, int stroke, int strokePx) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(radiusPx);
        if (stroke != Color.TRANSPARENT && strokePx > 0) drawable.setStroke(strokePx, stroke);
        return drawable;
    }

    static void styleButton(Context context, Button button, int role) {
        boolean primary = role == BUTTON_PRIMARY;
        boolean danger = role == BUTTON_DANGER;
        int fill = primary ? ACCENT : SURFACE_HIGH;
        int foreground = primary ? Color.WHITE : danger ? DANGER : TEXT;
        int stroke = primary ? Color.TRANSPARENT : BORDER;
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(new ColorStateList(
                new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}},
                new int[]{SURFACE_HIGH, fill}));
        shape.setCornerRadius(dp(context, 15));
        if (stroke != Color.TRANSPARENT) shape.setStroke(dp(context, 1), stroke);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTextColor(new ColorStateList(
                new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}},
                new int[]{MUTED, foreground}));
        button.setTypeface(null, primary || danger ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        button.setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10));
        button.setMinimumHeight(dp(context, 46));
        button.setStateListAnimator(null);
        button.setElevation(0f);
        button.setTranslationZ(0f);
        int ripple = DARK ? Color.rgb(74, 78, 88) : Color.rgb(214, 224, 238);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, null));
    }

    private static int dp(Context context, int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }
}
