package com.mzy.osschat;

import android.content.Context;
import android.graphics.Color;
import android.view.View;

/** Applies the optional Liquid Glass surface treatment to classic Android views. */
public final class GlassUi {
    private GlassUi() { }

    public static boolean enabled(Context c) {
        return Prefs.glassEnabled(c);
    }

    public static void applyScreen(View root) {
        if (root == null) return;
        if (enabled(root.getContext())) {
            root.setBackground(new LiquidGlassDrawable());
        } else {
            root.setBackgroundColor(0xFF0F0F10);
        }
    }

    public static int cardRes(Context c) {
        return enabled(c) ? R.drawable.bg_glass_card : R.drawable.bg_settings_card;
    }

    public static void applyChat(View root, View content, View toolbar, View inputCapsule,
                                 View drawer, View welcome) {
        if (root == null) return;
        boolean glass = enabled(root.getContext());
        if (glass) {
            root.setBackground(new LiquidGlassDrawable());
            if (content != null) content.setBackgroundColor(Color.TRANSPARENT);
            if (toolbar != null) toolbar.setBackgroundColor(Color.TRANSPARENT);
            if (welcome != null) welcome.setBackgroundColor(Color.TRANSPARENT);
            if (inputCapsule != null) inputCapsule.setBackgroundResource(R.drawable.bg_glass_input);
            if (drawer != null) drawer.setBackgroundResource(R.drawable.bg_glass_drawer);
        } else {
            root.setBackgroundColor(0xFF0F0F10);
            if (content != null) content.setBackgroundColor(0xFF0F0F10);
            if (toolbar != null) toolbar.setBackgroundColor(0xFF0F0F10);
            if (inputCapsule != null) inputCapsule.setBackgroundResource(R.drawable.bg_input);
            if (drawer != null) drawer.setBackgroundColor(0xFF171719);
        }
    }

    public static void applyLoginFields(View root) {
        if (root == null) return;
        boolean glass = enabled(root.getContext());
        int res = glass ? R.drawable.bg_glass_login_field : R.drawable.bg_login_field;
        View email = root.findViewById(R.id.emailField);
        View password = root.findViewById(R.id.passwordField);
        if (email != null) email.setBackgroundResource(res);
        if (password != null) password.setBackgroundResource(res);
    }
}
