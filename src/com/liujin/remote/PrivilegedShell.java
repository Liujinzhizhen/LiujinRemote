package com.liujin.remote;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.ShizukuRemoteProcess;
import rikka.shizuku.Shizuku;

/** Runs a remote-requested command only through an already-granted backend. */
final class PrivilegedShell {
    private static final int OUTPUT_LIMIT = 2 * 1024 * 1024;
    private static final int JOIN_WAIT_MS = 1500;

    static final class Result {
        final String backend;
        final int exitCode;
        final boolean timedOut;
        final boolean truncated;
        final String stdout;
        final String stderr;

        Result(String backend, int exitCode, boolean timedOut, boolean truncated,
               String stdout, String stderr) {
            this.backend = backend;
            this.exitCode = exitCode;
            this.timedOut = timedOut;
            this.truncated = truncated;
            this.stdout = stdout;
            this.stderr = stderr;
        }
    }

    private static final class Capture implements Runnable {
        private final InputStream input;
        private final ByteArrayOutputStream output = new ByteArrayOutputStream();
        private boolean truncated;

        Capture(InputStream input) {
            this.input = input;
        }

        @Override
        public void run() {
            byte[] buffer = new byte[8192];
            try {
                int count;
                while ((count = input.read(buffer)) != -1) {
                    int room = OUTPUT_LIMIT - output.size();
                    if (room > 0) {
                        output.write(buffer, 0, Math.min(room, count));
                    }
                    if (count > room) {
                        truncated = true;
                    }
                }
            } catch (IOException ignored) {
                // The process may have been stopped on timeout.
            }
        }

        String text() {
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }

        boolean truncated() {
            return truncated;
        }
    }

    private PrivilegedShell() {
    }

    static boolean shizukuAvailable() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission()
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean rootRecorded(Context context) {
        return context.getSharedPreferences("liujin_root", Context.MODE_PRIVATE)
                .getBoolean("granted", false);
    }

    static String availableBackend(Context context) {
        if (WirelessAdb.isLocalAdbReady(context)) {
            return "local_adb";
        }
        if (shizukuAvailable()) {
            return "shizuku";
        }
        if (rootRecorded(context)) {
            return "root";
        }
        return "none";
    }

    static Result run(Context context, String command, long timeoutMs) throws IOException {
        if (command == null || command.isEmpty()) {
            throw new IOException("empty command");
        }
        Exception localError = null;
        if (WirelessAdb.isLocalAdbReady(context)) {
            try {
                WirelessAdb.LocalShellResult local =
                        WirelessAdb.execLocalShell(context, command, timeoutMs);
                DiagLog.event("shell backend selected: local_adb");
                return new Result("local_adb", local.exitCode, local.timedOut, false,
                        local.output, "");
            } catch (Exception error) {
                localError = error;
                DiagLog.event("local_adb shell failed: " + error.getMessage());
            }
        }
        Process process;
        String backend;
        if (shizukuAvailable()) {
            try {
                process = PrivilegedGrant.startShizukuWatchdog(command);
                backend = "shizuku";
            } catch (Throwable error) {
                throw new IOException("Shizuku shell start failed: " + error.getMessage(),
                        error);
            }
        } else if (rootRecorded(context)) {
            try {
                process = Runtime.getRuntime().exec(new String[]{"su", "-c", command});
                backend = "root";
            } catch (Exception error) {
                throw new IOException("Root shell start failed: " + error.getMessage(),
                        error);
            }
        } else {
            if (localError != null) {
                throw new IOException("Built-in Shizuku shell failed: " + localError.getMessage(),
                        localError);
            }
            throw new IOException("No authorized local ADB, Shizuku or Root backend");
        }
        DiagLog.event("shell backend selected: " + backend);

        Capture stdout = new Capture(process.getInputStream());
        Capture stderr = new Capture(process.getErrorStream());
        Thread outThread = new Thread(stdout, "liujin-shell-stdout");
        Thread errThread = new Thread(stderr, "liujin-shell-stderr");
        outThread.start();
        errThread.start();

        boolean finished;
        try {
            finished = await(process, timeoutMs);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            finished = false;
        } catch (RuntimeException error) {
            DiagLog.event("shell wait error: " + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : ": " + error.getMessage()));
            throw new IOException("waitFor failed", error);
        }
        boolean timedOut = !finished;
        if (timedOut) {
            try {
                process.destroy();
            } catch (RuntimeException ignored) {
                // Already gone.
            }
            try {
                process.waitFor(JOIN_WAIT_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            try {
                process.getInputStream().close();
                process.getErrorStream().close();
            } catch (IOException ignored) {
                // Best effort to release the capture threads.
            }
        }
        try {
            outThread.join(JOIN_WAIT_MS);
            errThread.join(JOIN_WAIT_MS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }

        int exitCode = -1;
        if (!timedOut) {
            try {
                exitCode = process.exitValue();
            } catch (IllegalThreadStateException ignored) {
                // Still running even though waitFor returned.
            }
        }
        DiagLog.event("shell finished exit=" + exitCode + " timedOut=" + timedOut);
        return new Result(backend, exitCode, timedOut,
                stdout.truncated() || stderr.truncated(),
                stdout.text(), stderr.text());
    }

    /**
     * ShizukuRemoteProcess inherits Process.waitFor(timeout, unit), which calls
     * the remote exitValue too early and throws "process hasn't exited". Its own
     * waitForTimeout method is the supported timed wait for that process type.
     * Ordinary Root processes keep using the standard Process implementation.
     */
    static boolean await(Process process, long timeoutMs)
            throws InterruptedException {
        if (process instanceof ShizukuRemoteProcess) {
            return ((ShizukuRemoteProcess) process).waitForTimeout(
                    timeoutMs, TimeUnit.MILLISECONDS);
        }
        return process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
    }
}
