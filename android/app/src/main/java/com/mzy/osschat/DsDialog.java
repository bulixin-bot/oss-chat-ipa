package com.mzy.osschat;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.function.IntConsumer;

/**
 * 深色、圆角的 DeepSeek 风格底部弹层，替代系统 AlertDialog。
 * 系统 AlertDialog 的直角灰底、青色 RadioButton 在不同 ROM 上差异很大。
 */
public class DsDialog {
    private static final int COLOR_BG = 0xFF1B1B1E;
    private static final int COLOR_TEXT = 0xFFF2F3F5;
    private static final int COLOR_SUB = 0xFF9A9FA8;
    private static final int COLOR_LINE = 0xFF303034;
    private static final int COLOR_BLUE = 0xFF4D6BFE;
    private static final int COLOR_DANGER = 0xFFFF7676;

    public interface OnTextAction {
        void run(Dialog dialog);
    }

    public interface FormAction {
        /** 返回 false 可以阻止弹层关闭，用于表单校验失败。 */
        boolean run(Dialog dialog);
    }

    public static Dialog message(Activity activity, String title, String message,
                                 String positiveText, OnTextAction action, boolean danger) {
        TextView body = body(activity, message);
        return base(activity, title, body, positiveText, action, activity.getString(R.string.settings_cancel), danger);
    }

    public static Dialog list(Activity activity, String title, String[] items,
                              IntConsumer onSelect, int dangerIndex) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            TextView row = new TextView(activity);
            row.setText(items[i]);
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            row.setTextColor(i == dangerIndex ? COLOR_DANGER : COLOR_TEXT);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
            row.setBackgroundResource(R.drawable.bg_ds_option);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(activity, 4);
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (onSelect != null) onSelect.accept(index);
            });
            box.addView(row);
        }
        Dialog dialog = base(activity, title, box, null, null, activity.getString(R.string.settings_cancel), false);
        holder[0] = dialog;
        return dialog;
    }

    public static Dialog singleChoice(Activity activity, String title, String[] options,
                                      int checked, IntConsumer onSelect) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            boolean selected = i == checked;
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));
            row.setBackgroundResource(R.drawable.bg_ds_option);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 50));
            lp.bottomMargin = dp(activity, 2);
            row.setLayoutParams(lp);
            row.addView(radio(activity, selected));
            TextView text = new TextView(activity);
            text.setText(options[i]);
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            text.setTextColor(selected ? COLOR_TEXT : 0xFFE8E8EA);
            LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            textLp.leftMargin = dp(activity, 12);
            text.setLayoutParams(textLp);
            row.addView(text);
            row.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (onSelect != null) onSelect.accept(index);
            });
            box.addView(row);
        }
        Dialog dialog = base(activity, title, box, null, null, activity.getString(R.string.settings_cancel), false);
        holder[0] = dialog;
        return dialog;
    }

    public static Dialog custom(Activity activity, String title, View body,
                                String positiveText, OnTextAction action, boolean danger) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(body);
        return base(activity, title, scroll, positiveText, action, activity.getString(R.string.settings_cancel), danger);
    }

    public static Dialog form(Activity activity, String title, View body,
                              String positiveText, FormAction action) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(body);
        Dialog dialog = baseInternal(activity, title, scroll, positiveText, action, activity.getString(R.string.settings_cancel), false);
        Window window = dialog.getWindow();
        if (window != null) {
            // 表单弹层跟随键盘整体上移，避免保存按钮被输入法盖住；内容超出时仍可在 ScrollView 内滚动。
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
        }
        return dialog;
    }

    public static Dialog base(Activity activity, String title, View body,
                              String positiveText, OnTextAction action,
                              String negativeText, boolean danger) {
        FormAction wrapped = action == null ? null : dialog -> {
            action.run(dialog);
            return true;
        };
        return baseInternal(activity, title, body, positiveText, wrapped, negativeText, danger);
    }

    private static Dialog baseInternal(Activity activity, String title, View body,
                                       String positiveText, FormAction action,
                                       String negativeText, boolean danger) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_ds_sheet);
        root.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 20));

        View handle = new View(activity);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.topMargin = dp(activity, 2);
        handleLp.bottomMargin = dp(activity, 14);
        handle.setLayoutParams(handleLp);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setColor(0xFF3E4045);
        handleBg.setCornerRadius(dp(activity, 2));
        handle.setBackground(handleBg);
        root.addView(handle);

        if (!TextUtils.isEmpty(title)) {
            TextView titleView = new TextView(activity);
            titleView.setText(title);
            titleView.setTextColor(COLOR_TEXT);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            titleView.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            titleLp.bottomMargin = dp(activity, 12);
            titleView.setLayoutParams(titleLp);
            root.addView(titleView);
        }

        if (body != null) root.addView(body);

        if (!TextUtils.isEmpty(negativeText) || !TextUtils.isEmpty(positiveText)) {
            LinearLayout actions = new LinearLayout(activity);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            actionsLp.topMargin = dp(activity, 12);
            actions.setLayoutParams(actionsLp);

            if (!TextUtils.isEmpty(negativeText)) {
                TextView cancel = actionText(activity, negativeText, 0xFF9A9FA8);
                cancel.setOnClickListener(v -> dialog.dismiss());
                actions.addView(cancel);
            }
            if (!TextUtils.isEmpty(positiveText)) {
                TextView confirm = actionText(activity, positiveText, danger ? COLOR_DANGER : COLOR_BLUE);
                confirm.setOnClickListener(v -> {
                    boolean close = true;
                    if (action != null) close = action.run(dialog);
                    if (close) dialog.dismiss();
                });
                actions.addView(confirm);
            }
            root.addView(actions);
        }

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.62f);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
        if (window != null) {
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(window.getAttributes());
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.gravity = Gravity.BOTTOM;
            window.setAttributes(lp);
        }
        return dialog;
    }

    private static TextView body(Activity activity, String text) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextColor(COLOR_SUB);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setLineSpacing(dp(activity, 4), 1f);
        return view;
    }

    private static TextView actionText(Activity activity, String text, int color) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));
        view.setMinWidth(dp(activity, 72));
        view.setBackgroundResource(R.drawable.bg_ds_option);
        return view;
    }

    private static View radio(Activity activity, boolean selected) {
        FrameLayout holder = new FrameLayout(activity);
        LinearLayout.LayoutParams holderLp = new LinearLayout.LayoutParams(dp(activity, 22), dp(activity, 22));
        holder.setLayoutParams(holderLp);

        View ring = new View(activity);
        FrameLayout.LayoutParams ringLp = new FrameLayout.LayoutParams(dp(activity, 22), dp(activity, 22));
        ring.setLayoutParams(ringLp);
        GradientDrawable ringBg = new GradientDrawable();
        ringBg.setShape(GradientDrawable.OVAL);
        ringBg.setColor(Color.TRANSPARENT);
        ringBg.setStroke(dp(activity, 2), selected ? COLOR_BLUE : 0xFF585D66);
        ring.setBackground(ringBg);
        holder.addView(ring);

        if (selected) {
            View dot = new View(activity);
            FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dp(activity, 8), dp(activity, 8));
            dotLp.gravity = Gravity.CENTER;
            dot.setLayoutParams(dotLp);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(COLOR_BLUE);
            dot.setBackground(dotBg);
            holder.addView(dot);
        }
        return holder;
    }

    private static int dp(Activity activity, int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density);
    }
}
