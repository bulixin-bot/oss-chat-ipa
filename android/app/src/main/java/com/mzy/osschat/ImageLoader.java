package com.mzy.osschat;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** 很小的异步图片加载器，只用于聊天里的生图结果。 */
public final class ImageLoader {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(90, java.util.concurrent.TimeUnit.SECONDS)
            .build();
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) {
            return value == null ? 0 : value.getByteCount();
        }
    };

    private ImageLoader() {
    }

    public interface OnLoad {
        void onLoad(boolean success);
    }

    public static void load(String url, ImageView view) {
        load(url, view, null);
    }

    public static void load(String url, ImageView view, OnLoad callback) {
        if (view == null) return;
        if (url == null || url.trim().isEmpty()) {
            view.setTag(null);
            view.setImageDrawable(null);
            view.setVisibility(android.view.View.GONE);
            if (callback != null) callback.onLoad(false);
            return;
        }
        view.setTag(url);
        view.setVisibility(android.view.View.VISIBLE);
        Bitmap cached = CACHE.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            if (callback != null) callback.onLoad(true);
            return;
        }
        view.setImageDrawable(null);
        EXECUTOR.execute(() -> {
            Bitmap bitmap = null;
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
                        data = response.isSuccessful() && response.body() != null
                                ? response.body().bytes() : null;
                    }
                }
                bitmap = data == null ? null : decode(data, 1024);
            } catch (Exception ignored) {
            }
            final Bitmap result = bitmap;
            if (result != null) CACHE.put(url, result);
            MAIN.post(() -> {
                boolean shown = result != null && url.equals(view.getTag());
                if (shown) {
                    view.setImageBitmap(result);
                    view.setVisibility(android.view.View.VISIBLE);
                }
                if (callback != null) callback.onLoad(shown);
            });
        });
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
}
