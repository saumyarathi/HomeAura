package com.example.homeaura;

import android.app.Activity;
import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/**
 * AdminUi — Shared edge-to-edge handling for the internal admin screens.
 *
 * These screens use a dark-purple rounded header, so the app draws behind the
 * status bar (mandatory on targetSdk 35+, opt-in here for older versions) and
 * the helper pads the header below the status bar and the scrolling content
 * above the navigation bar. Status-bar icons are forced light to stay visible
 * on the purple header.
 */
public final class AdminUi {

    private AdminUi() {}

    /**
     * @param header  the colored header view; receives status-bar height as top padding
     * @param content the main content view; receives navigation-bar height as bottom padding
     *                (added to its existing bottom padding)
     */
    public static void applyPurpleHeaderInsets(Activity activity, View header, View content) {
        WindowCompat.setDecorFitsSystemWindows(activity.getWindow(), false);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(activity.getWindow(), activity.getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);

        // Remember the layout's own bottom padding (plain view tag; these
        // screens never use tags elsewhere) so repeated insets dispatches
        // never compound it.
        content.setTag(content.getPaddingBottom());

        ViewCompat.setOnApplyWindowInsetsListener(activity.findViewById(android.R.id.content),
                (v, windowInsets) -> {
                    Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
                    header.setPadding(0, bars.top, 0, 0);
                    Object base = content.getTag();
                    int baseBottom = base instanceof Integer ? (Integer) base : 0;
                    content.setPadding(content.getPaddingLeft(), content.getPaddingTop(),
                            content.getPaddingRight(), baseBottom + bars.bottom);
                    return WindowInsetsCompat.CONSUMED;
                });
    }
}
