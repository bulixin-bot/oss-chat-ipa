package com.mzy.osschat;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/** 应用内全屏图片预览：不跳浏览器，支持保存到系统相册。 */
public final class ImagePreviewDialog {
    private ImagePreviewDialog() {
    }

    public static void show(Activity activity, Msg msg) {
        if (activity == null || msg == null) return;
        String url = msg.imageUrl == null ? "" : msg.imageUrl.trim();
        Bitmap bitmap = msg.imageBitmap;
        if (url.isEmpty() && bitmap == null) return;

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0B0C0F);
        int pad = dp(activity, 14);
        root.setPadding(pad, dp(activity, 8), pad, dp(activity, 10));

        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 48));
        root.addView(bar, barLp);

        TextView title = new TextView(activity);
        title.setText("图片预览");
        title.setTextColor(0xFFF2F3F5);
        title.setTextSize(16);
        title.getPaint().setFakeBoldText(true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bar.addView(title, titleLp);

        TextView save = action(activity, "保存到相册", 0xFF4D6BFE);
        bar.addView(save);
        TextView close = action(activity, activity.getString(R.string.dialog_close), 0xFF9A9FA8);
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.leftMargin = dp(activity, 4);
        bar.addView(close, closeLp);

        FrameLayout stage = new FrameLayout(activity);
        stage.setBackgroundColor(Color.BLACK);
        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        stageLp.topMargin = dp(activity, 6);
        stageLp.bottomMargin = dp(activity, 6);
        root.addView(stage, stageLp);

        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(Color.BLACK);
        image.setContentDescription("生成的图片");
        stage.addView(image, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ProgressBar progress = new ProgressBar(activity);
        FrameLayout.LayoutParams progressLp = new FrameLayout.LayoutParams(
                dp(activity, 36), dp(activity, 36));
        progressLp.gravity = Gravity.CENTER;
        stage.addView(progress, progressLp);

        TextView hint = new TextView(activity);
        hint.setText("点击图片关闭 · 可保存到系统相册");
        hint.setTextColor(0xFF6E747D);
        hint.setTextSize(11);
        hint.setGravity(Gravity.CENTER);
        root.addView(hint, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (bitmap != null) {
            image.setImageBitmap(bitmap);
            progress.setVisibility(View.GONE);
        } else {
            ImageLoader.load(url, image, success -> {
                progress.setVisibility(View.GONE);
                if (!success) {
                    hint.setText("图片加载失败，可返回聊天页重试");
                    hint.setTextColor(0xFFFF7676);
                }
            });
        }

        close.setOnClickListener(v -> dialog.dismiss());
        image.setOnClickListener(v -> dialog.dismiss());
        save.setOnClickListener(v -> {
            save.setEnabled(false);
            save.setText("保存中…");
            ImageSaver.Callback callback = (ok, message) -> {
                save.setEnabled(true);
                save.setText("保存到相册");
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
            };
            Bitmap current = msg.imageBitmap;
            if (current != null) {
                ImageSaver.saveBitmap(activity, current, callback);
            } else {
                ImageSaver.saveUrl(activity, url, callback);
            }
        });

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.92f);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(Color.BLACK);
            window.setNavigationBarColor(Color.BLACK);
        }
        dialog.show();
        if (window != null) {
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(window.getAttributes());
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            lp.gravity = Gravity.TOP;
            window.setAttributes(lp);
        }
    }

    private static TextView action(Activity activity, String text, int color) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(13);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(activity, 11), dp(activity, 8), dp(activity, 11), dp(activity, 8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1B1B1E);
        bg.setCornerRadius(dp(activity, 18));
        view.setBackground(bg);
        return view;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
