package com.liujin.remote;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Diagnostic logs for the hidden date on the settings page. Only messages
 * produced by this app are collected; the requested window is the most recent
 * 1.5 minutes. A small in-memory event ring is kept as well so the menu still
 * works on devices whose logcat daemon refuses reads from app processes.
 */
final class DiagLog {
    static final long WINDOW_MS = 90_000L;
    private static final String TAG = "LiujinDiag";
    private static final int MAX_EVENTS = 600;
    private static final int MAX_LOGCAT_CHARS = 180_000;
    private static final ArrayDeque<Event> EVENTS = new ArrayDeque<>();

    private static final class Event {
        final long time;
        final String line;

        Event(long time, String line) {
            this.time = time;
            this.line = line;
        }
    }

    private DiagLog() {
    }

    /** Records one app action in both logcat and the in-memory fallback. */
    static void event(String message) {
        if (message == null) {
            return;
        }
        long now = System.currentTimeMillis();
        String line = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
                .format(new Date(now)) + "  " + message;
        synchronized (EVENTS) {
            EVENTS.addLast(new Event(now, line));
            while (EVENTS.size() > MAX_EVENTS) {
                EVENTS.removeFirst();
            }
        }
        try {
            Log.i(TAG, message);
        } catch (RuntimeException ignored) {
            // Logging must never interrupt a user action.
        }
    }

    /** A compact recent-event list for the execution-page log card. */
    static String recentEventsText(int maxEvents) {
        if (maxEvents <= 0) {
            return "";
        }
        long from = System.currentTimeMillis() - WINDOW_MS;
        StringBuilder out = new StringBuilder();
        synchronized (EVENTS) {
            int eligible = 0;
            for (Event event : EVENTS) {
                if (event.time >= from) {
                    eligible++;
                }
            }
            int skip = Math.max(0, eligible - maxEvents);
            for (Event event : EVENTS) {
                if (event.time < from) {
                    continue;
                }
                if (skip > 0) {
                    skip--;
                    continue;
                }
                if (out.length() > 0) {
                    out.append('\n');
                }
                out.append(event.line);
            }
        }
        return out.toString();
    }

    /** Absolute directory used by the one-tap save option. */
    static String defaultSaveDirectory() {
        return new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), "LiujinRemote").getAbsolutePath();
    }

    static String suggestedFilename() {
        return "LiujinRemote_log_" + new SimpleDateFormat(
                "yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".txt";
    }

    /** Writes to a user-picked Storage Access Framework document. */
    static boolean writeToUri(Context context, Uri uri, String content) {
        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            if (out == null) {
                return false;
            }
            out.write(content.getBytes(StandardCharsets.UTF_8));
            out.flush();
            return true;
        } catch (Exception error) {
            Log.w(TAG, "Log export to document failed: " + error);
            return false;
        }
    }

    /** Resolves the MediaStore URI of a log just saved to the default folder. */
    static Uri uriForDefaultFile(Context context, String path) {
        if (path == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null;
        }
        Cursor cursor = null;
        try {
            String name = new File(path).getName();
            cursor = context.getContentResolver().query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.MediaColumns._ID},
                    MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                            + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?",
                    new String[]{name, Environment.DIRECTORY_DOWNLOADS
                            + "/LiujinRemote%"},
                    null);
            if (cursor != null && cursor.moveToFirst()) {
                return ContentUris.withAppendedId(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        cursor.getLong(0));
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "Log URI lookup failed: " + error);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return null;
    }

    /**
     * Deletes only logs saved by the default-path option. Other folders
     * chosen through the system picker are left untouched.
     *
     * @return number of files removed
     */
    static int deleteDefaultLogs(Context context) {
        int deleted = 0;
        String relativeDir = Environment.DIRECTORY_DOWNLOADS + "/LiujinRemote";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Cursor cursor = null;
            try {
                ContentResolver resolver = context.getContentResolver();
                Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                String[] projection = {
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.RELATIVE_PATH
                };
                String selection = MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?";
                String[] arguments = {"LiujinRemote_log_%.txt"};
                cursor = resolver.query(collection, projection, selection,
                        arguments, null);
                if (cursor != null) {
                    while (cursor.moveToNext()) {
                        String name = cursor.getString(1);
                        String relative = cursor.getString(2);
                        if (name == null || !name.startsWith("LiujinRemote_log_")
                                || !name.endsWith(".txt") || relative == null) {
                            continue;
                        }
                        String normalized = relative.endsWith("/")
                                ? relative.substring(0, relative.length() - 1)
                                : relative;
                        if (!normalized.equals(relativeDir)) {
                            continue;
                        }
                        try {
                            Uri item = ContentUris.withAppendedId(collection,
                                    cursor.getLong(0));
                            if (resolver.delete(item, null, null) > 0) {
                                deleted++;
                            }
                        } catch (RuntimeException ignored) {
                            // The direct file pass below gets another chance.
                        }
                    }
                }
            } catch (RuntimeException error) {
                Log.w(TAG, "MediaStore log delete failed: " + error);
            } finally {
                if (cursor != null) {
                    cursor.close();
                }
            }
        }

        deleted += deleteMatchingFiles(new File(defaultSaveDirectory()));
        deleted += deleteMatchingFiles(context.getExternalFilesDir(
                Environment.DIRECTORY_DOCUMENTS));
        deleted += deleteMatchingFiles(new File(context.getFilesDir(), "logs"));
        return deleted;
    }

    private static int deleteMatchingFiles(File directory) {
        if (directory == null) {
            return 0;
        }
        File[] files = directory.listFiles();
        if (files == null) {
            return 0;
        }
        int deleted = 0;
        for (File file : files) {
            String name = file.getName();
            if (file.isFile() && name.startsWith("LiujinRemote_log_")
                    && name.endsWith(".txt") && file.delete()) {
                deleted++;
            }
        }
        return deleted;
    }

    /**
     * Returns a self-contained text snapshot whose entries are all inside the
     * last 1.5 minutes. Call this off the UI thread: logcat is read from a
     * short-lived child process.
     */
    static String snapshot(Context context) {
        long now = System.currentTimeMillis();
        long from = now - WINDOW_MS;
        SimpleDateFormat full = new SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
        StringBuilder out = new StringBuilder(4096);
        out.append("Liujin Remote diagnostic logs\n");
        out.append("Version: ").append(AppInfo.versionName(context)).append('\n');
        out.append("Device: ").append(Build.MANUFACTURER).append(' ')
                .append(Build.MODEL).append(" / Android ")
                .append(Build.VERSION.RELEASE).append(" (API ")
                .append(Build.VERSION.SDK_INT).append(")\n");
        out.append("Window: last 1.5 minutes (90 seconds)\n");
        out.append("From: ").append(full.format(new Date(from))).append('\n');
        out.append("To:   ").append(full.format(new Date(now))).append('\n');
        out.append("Filter: this app only\n\n");
        out.append("=== App events ===\n");
        int count = 0;
        synchronized (EVENTS) {
            for (Event event : EVENTS) {
                if (event.time < from) {
                    continue;
                }
                out.append(event.line).append('\n');
                count++;
            }
        }
        if (count == 0) {
            out.append("(no app events in this window)\n");
        }
        out.append("\n=== App process logcat ===\n");
        String logcat = captureOwnLogcat(from);
        if (logcat.length() == 0) {
            out.append("(no additional logcat lines captured for this app)\n");
        } else {
            out.append(logcat).append('\n');
        }
        return out.toString();
    }

    /**
     * Best-effort read of this process's logcat. App processes may read logs
     * carrying their own UID without READ_LOGS; pid filtering keeps the output
     * scoped to this app even if the permission is ever granted.
     */
    private static String captureOwnLogcat(long from) {
        Process process = null;
        try {
            String start = String.format(Locale.US, "%d.000", from / 1000L);
            ProcessBuilder builder = new ProcessBuilder(
                    "/system/bin/logcat", "-d", "-v", "threadtime",
                    "-t", start, "--pid",
                    String.valueOf(android.os.Process.myPid()));
            builder.redirectErrorStream(true);
            process = builder.start();
            StringBuilder out = new StringBuilder();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(),
                            StandardCharsets.UTF_8));
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    // The in-memory events above are emitted under this tag;
                    // leave them out here so the snapshot has no duplicates.
                    if (line.contains(" LiujinDiag:")) {
                        continue;
                    }
                    if (out.length() + line.length() + 1 > MAX_LOGCAT_CHARS) {
                        out.append("\n...(logcat truncated)");
                        break;
                    }
                    if (line.length() > 0 && Character.isDigit(line.charAt(0))) {
                        if (out.length() > 0) {
                            out.append('\n');
                        }
                        out.append(line);
                    }
                }
            } finally {
                reader.close();
            }
            process.waitFor(500L, TimeUnit.MILLISECONDS);
            return out.toString().trim();
        } catch (Exception error) {
            return "";
        } finally {
            if (process != null) {
                try {
                    process.destroy();
                } catch (RuntimeException ignored) {
                    // Already gone.
                }
            }
        }
    }

    /**
     * Saves the snapshot as UTF-8 text. Android 10+ writes through MediaStore
     * into Download/LiujinRemote without needing a storage permission. Older
     * releases try the same public folder and fall back to the app's external
     * files directory when the permission is unavailable.
     *
     * @return a user-visible destination or null on failure
     */
    static String export(Context context, String content) {
        String filename = suggestedFilename();
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Uri uri = null;
            try {
                ContentResolver resolver = context.getContentResolver();
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/LiujinRemote");
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        values);
                if (uri != null) {
                    try (OutputStream stream = resolver.openOutputStream(uri)) {
                        if (stream != null) {
                            stream.write(bytes);
                            stream.flush();
                        }
                    }
                    ContentValues done = new ContentValues();
                    done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    resolver.update(uri, done, null, null);
                    return defaultSaveDirectory() + "/" + filename;
                }
            } catch (Exception error) {
                Log.w(TAG, "MediaStore log export failed: " + error);
                if (uri != null) {
                    try {
                        context.getContentResolver().delete(uri, null, null);
                    } catch (RuntimeException ignored) {
                        // Nothing to clean up.
                    }
                }
            }
        }

        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), "LiujinRemote");
            if (dir.exists() || dir.mkdirs()) {
                File file = new File(dir, filename);
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(bytes);
                }
                return file.getAbsolutePath();
            }
        } catch (Exception error) {
            Log.w(TAG, "Public log export failed: " + error);
        }

        try {
            File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (dir == null) {
                dir = new File(context.getFilesDir(), "logs");
            }
            if (dir.exists() || dir.mkdirs()) {
                File file = new File(dir, filename);
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(bytes);
                }
                return file.getAbsolutePath();
            }
        } catch (Exception error) {
            Log.w(TAG, "Fallback log export failed: " + error);
        }
        return null;
    }
}
