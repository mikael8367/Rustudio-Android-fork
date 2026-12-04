package com.logosforgestudios.rustudio;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Background, process-scoped logcat capture. No access to other apps' logs. */
final class SessionLog {
    private static final long MAX_BYTES = 16L * 1024L * 1024L;
    private static boolean started;

    static synchronized void start(Context context) {
        if (started || context == null) return;
        started = true;
        Context app = context.getApplicationContext();
        Thread worker = new Thread(() -> capture(app != null ? app : context), "rustudio-session-log");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    private static OutputStream open(Context context, String name) throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, name);
            values.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
            values.put(MediaStore.Downloads.RELATIVE_PATH, "Download/rustudio/");
            Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new java.io.IOException("Could not create session log");
            OutputStream stream = context.getContentResolver().openOutputStream(uri, "w");
            if (stream == null) throw new java.io.IOException("Could not open session log");
            return stream;
        }
        // Older Android uses the app's existing storage permission if granted.
        File directory = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "rustudio");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new java.io.IOException("Could not create Downloads/rustudio");
        return new FileOutputStream(new File(directory, name));
    }

    private static void capture(Context context) {
        Process logcat = null;
        try {
            String name = "rustudio-session-" + System.currentTimeMillis() + "-" + android.os.Process.myPid() + ".txt";
            try (OutputStream out = open(context, name)) {
                byte[] header = "Rustudio session log. May contain private information.\n".getBytes(StandardCharsets.UTF_8);
                out.write(header);
                out.flush();
                logcat = new ProcessBuilder("logcat", "-v", "threadtime", "--pid=" + android.os.Process.myPid(), "-T", "1000")
                        .redirectErrorStream(true).start();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(logcat.getInputStream(), StandardCharsets.UTF_8))) {
                    long written = header.length;
                    String line;
                    while ((line = reader.readLine()) != null) {
                        byte[] bytes = (line + "\n").getBytes(StandardCharsets.UTF_8);
                        if (written + bytes.length > MAX_BYTES) {
                            out.write("\nSession log limit reached; further lines not recorded.\n".getBytes(StandardCharsets.UTF_8));
                            out.flush();
                            break;
                        }
                        out.write(bytes);
                        out.flush();
                        written += bytes.length;
                    }
                }
            }
        } catch (Exception error) {
            android.util.Log.e("rustudio", "Session log unavailable", error);
        } finally {
            if (logcat != null) logcat.destroy();
        }
    }

    private SessionLog() {}
}
