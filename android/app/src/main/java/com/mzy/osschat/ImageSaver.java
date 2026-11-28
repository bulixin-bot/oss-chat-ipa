package com.mzy.osschat;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** 把聊天里生成的图片保存到系统相册，不依赖第三方库。 */
public final class ImageSaver {
    public interface Callback {
        void onResult(boolean ok, String message);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build();

    private ImageSaver() {
    }

    public static void saveBitmap(Activity activity, Bitmap bitmap, Callback callback) {
        if (activity == null || bitmap == null) {
            post(callback, false, "没有可保存的图片");
            return;
        }
        new Thread(() -> {
            try {
                String path = saveNow(activity, bitmap);
                post(callback, true, "已保存到相册：" + path);
            } catch (Exception e) {
                post(callback, false, "保存失败：" + safeMessage(e));
            }
        }).start();
    }

    public static void saveUrl(Activity activity, String url, Callback callback) {
        if (activity == null || url == null || url.trim().isEmpty()) {
            post(callback, false, "没有可保存的图片");
            return;
        }
        new Thread(() -> {
            try {
                byte[] data;
                if (url.startsWith("file://")) {
                    data = readFile(new File(Uri.parse(url).getPath()));
                } else {
                    Request request = new Request.Builder()
                            .url(url)
                            .header("User-Agent", "OSS-Chat/1.9.17 Android")
                            .header("Referer", "https://oss-chat.app/")
                            .build();
                    try (Response response = CLIENT.newCall(request).execute()) {
                        if (!response.isSuccessful() || response.body() == null) {
                            throw new IOException("下载图片失败（HTTP " + response.code() + "）");
                        }
                        data = response.body().bytes();
                    }
                }
                Bitmap bitmap = decode(data, 2048);
                if (bitmap == null) throw new IOException("图片解码失败");
                String path = saveNow(activity, bitmap);
                post(callback, true, "已保存到相册：" + path);
            } catch (Exception e) {
                post(callback, false, "保存失败：" + safeMessage(e));
            }
        }).start();
    }

    private static String saveNow(Activity activity, Bitmap bitmap) throws Exception {
        String name = "OSS_Chat_" + System.currentTimeMillis() + ".jpg";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            values.put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/OSS Chat");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
            Uri uri = activity.getContentResolver()
                    .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IOException("无法创建相册文件");
            try (OutputStream out = activity.getContentResolver().openOutputStream(uri)) {
                if (out == null || !bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) {
                    throw new IOException("图片写入失败");
                }
            }
            values.clear();
            values.put(MediaStore.Images.Media.IS_PENDING, 0);
            activity.getContentResolver().update(uri, values, null, null);
            return "Pictures/OSS Chat/" + name;
        }

        if (activity.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("请允许存储权限后再保存");
        }
        String result = MediaStore.Images.Media.insertImage(
                activity.getContentResolver(), bitmap, name, "OSS Chat 生成图片");
        if (result == null) throw new IOException("无法写入系统相册");
        return "系统相册";
    }

    private static byte[] readFile(File file) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("图片文件不存在");
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }

    private static Bitmap decode(byte[] data, int maxSide) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        int sample = 1;
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        while (longest / sample > maxSide) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(data, 0, data.length, options);
    }

    private static void post(Callback callback, boolean ok, String message) {
        MAIN.post(() -> {
            if (callback != null) callback.onResult(ok, message);
        });
    }

    private static String safeMessage(Exception e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }
}
