package com.kumail.snapflow;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class DownloadStore {
    public static class Item {
        public String id;
        public String title;
        public String url;
        public String format;
        public String localPath;
        public long downloadedBytes;
        public long totalBytes;
        public String status; // QUEUED, DOWNLOADING, COMPLETED, FAILED, CANCELLED
        public String errorMsg;
        public boolean vaulted;
    }

    public interface Listener {
        void onUpdated();
    }

    private static final String PREF = "snapflow_downloads_v2";
    private static final String KEY = "items_json";
    private static final Gson GSON = new Gson();
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build();
    private static final ExecutorService EXEC = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final List<Item> ITEMS = new ArrayList<>();
    private static Listener listener;
    private static boolean loaded = false;

    public static void setListener(Listener l) {
        listener = l;
    }

    private static void notifyUi() {
        MAIN.post(() -> {
            if (listener != null) listener.onUpdated();
        });
    }

    public static File getOutputDir(Context ctx) {
        if (Build.VERSION.SDK_INT >= 29) {
            File dir = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "SnapFlow");
            if (!dir.exists()) dir.mkdirs();
            return dir;
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "SnapFlow");
        if (!dir.exists() && !dir.mkdirs()) {
            dir = new File(ctx.getExternalFilesDir(null), "SnapFlow");
            dir.mkdirs();
        }
        return dir;
    }

    public static synchronized List<Item> getItems(Context ctx) {
        if (!loaded) {
            loaded = true;
            SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            String raw = sp.getString(KEY, "[]");
            try {
                Type type = new TypeToken<List<Item>>(){}.getType();
                List<Item> parsed = GSON.fromJson(raw, type);
                if (parsed != null) {
                    for (Item it : parsed) {
                        if ("DOWNLOADING".equals(it.status) || "QUEUED".equals(it.status)) {
                            it.status = "CANCELLED";
                        }
                        ITEMS.add(it);
                    }
                }
            } catch (Exception ignored) {}
        }
        return new ArrayList<>(ITEMS);
    }

    public static synchronized void save(Context ctx) {
        try {
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .edit().putString(KEY, GSON.toJson(ITEMS)).apply();
        } catch (Exception ignored) {}
    }

    public static void enqueue(final Context ctx, String title, String url, String format) {
        getItems(ctx);
        final Item it = new Item();
        it.id = String.valueOf(System.currentTimeMillis());
        it.title = title;
        it.url = url;
        it.format = format;
        String ext = format.toLowerCase().contains("mp3") ? ".mp3"
                : (format.toLowerCase().contains("m4a") ? ".m4a" : ".mp4");
        String safe = title.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (safe.length() > 40) safe = safe.substring(0, 40);
        if (safe.isEmpty()) safe = "media_" + it.id;
        File out = new File(getOutputDir(ctx), safe + "_" + it.id.substring(Math.max(0, it.id.length() - 4)) + ext);
        it.localPath = out.getAbsolutePath();
        it.status = "QUEUED";

        synchronized (DownloadStore.class) {
            ITEMS.add(0, it);
            save(ctx);
        }
        notifyUi();

        EXEC.submit(() -> runDownload(ctx.getApplicationContext(), it));
    }

    public static void cancel(Context ctx, String id) {
        synchronized (DownloadStore.class) {
            for (Item it : ITEMS) {
                if (it.id.equals(id)) {
                    it.status = "CANCELLED";
                    break;
                }
            }
            save(ctx);
        }
        notifyUi();
    }

    public static void toggleVault(Context ctx, String id) {
        synchronized (DownloadStore.class) {
            for (Item it : ITEMS) {
                if (it.id.equals(id)) {
                    it.vaulted = !it.vaulted;
                    break;
                }
            }
            save(ctx);
        }
        notifyUi();
    }

    public static void deleteItem(Context ctx, String id) {
        synchronized (DownloadStore.class) {
            for (int i = 0; i < ITEMS.size(); i++) {
                Item it = ITEMS.get(i);
                if (it.id.equals(id)) {
                    if (it.localPath != null) {
                        try { new File(it.localPath).delete(); } catch (Exception ignored) {}
                    }
                    ITEMS.remove(i);
                    break;
                }
            }
            save(ctx);
        }
        notifyUi();
    }

    private static void runDownload(Context ctx, Item it) {
        it.status = "DOWNLOADING";
        notifyUi();
        Request req = new Request.Builder()
                .url(it.url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36")
                .build();
        try (Response resp = HTTP.newCall(req).execute()) {
            ResponseBody body = resp.body();
            if (!resp.isSuccessful() || body == null) {
                it.status = "FAILED";
                it.errorMsg = "HTTP " + resp.code();
                save(ctx);
                notifyUi();
                return;
            }
            it.totalBytes = body.contentLength();
            File target = new File(it.localPath);
            if (target.getParentFile() != null) target.getParentFile().mkdirs();
            try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(target)) {
                byte[] buf = new byte[16384];
                int n;
                long lastUi = 0;
                while ((n = in.read(buf)) != -1) {
                    if ("CANCELLED".equals(it.status)) {
                        target.delete();
                        save(ctx);
                        notifyUi();
                        return;
                    }
                    out.write(buf, 0, n);
                    it.downloadedBytes += n;
                    long now = System.currentTimeMillis();
                    if (now - lastUi > 300) {
                        lastUi = now;
                        notifyUi();
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 29) {
                exportToPublicDownloads(ctx, target);
            }
            it.status = "COMPLETED";
            it.errorMsg = null;
        } catch (Exception e) {
            it.status = "FAILED";
            it.errorMsg = e.getClass().getSimpleName() + ": " + e.getMessage();
        } finally {
            save(ctx);
            notifyUi();
        }
    }

    private static void exportToPublicDownloads(Context ctx, File src) {
        if (Build.VERSION.SDK_INT < 29 || !src.exists()) return;
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, src.getName());
            String low = src.getName().toLowerCase();
            String mime = low.endsWith(".mp3") ? "audio/mpeg" : (low.endsWith(".m4a") ? "audio/mp4" : "video/mp4");
            cv.put(MediaStore.Downloads.MIME_TYPE, mime);
            cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SnapFlow");
            ContentResolver cr = ctx.getContentResolver();
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri != null) {
                try (java.io.FileInputStream in = new java.io.FileInputStream(src);
                     java.io.OutputStream out = cr.openOutputStream(uri)) {
                    if (out != null) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format("%.1f KB", kb);
        return String.format("%.2f MB", kb / 1024.0);
    }
}
