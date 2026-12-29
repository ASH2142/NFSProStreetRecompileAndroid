package dev.ash.ruboot;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/** One private report, independent of device.log which the renderer truncates at launch. */
final class CrashLog {
    private static boolean installed;
    private static SharedPreferences session;
    private static AtomicFile report;
    private static File runtime;
    private static volatile String info;

    static synchronized void install(Context context) {
        if (installed) return;
        installed = true;
        Context app = context.getApplicationContext();
        report = new AtomicFile(new File(app.getFilesDir(), "last-error.log"));
        runtime = new File(app.getFilesDir(), "device.log");
        session = app.getSharedPreferences("crash-session", 0);
        int pid = session.getInt("pid", 0);
        long since = session.getLong("start", 0);
        if (pid > 0 && !session.getBoolean("java", false)) {
            try {
                if (Build.VERSION.SDK_INT >= 30) recover(app, pid, since);
                else {
                    String trace = crashBuffer(pid, since);
                    if (trace.contains("Fatal signal")) previous(System.currentTimeMillis(), trace);
                }
            } catch (Exception e) { android.util.Log.w("ProStreet", "Crash history unavailable", e); }
        }
        String version = "?";
        try { version = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName; }
        catch (Exception ignored) {}
        info = "ProStreet " + version + " | " + Build.MODEL + " | Android " + Build.VERSION.RELEASE;
        session.edit().clear().putInt("pid", Process.myPid()).putLong("start", System.currentTimeMillis())
                .putString("info", info).commit();
        Thread.UncaughtExceptionHandler original = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                StringWriter stack = new StringWriter();
                error.printStackTrace(new PrintWriter(stack));
                if (save(new Date() + "\n" + info + "\nJava / " + thread.getName() + "\n" + stack))
                    session.edit().putBoolean("java", true).commit();
            } catch (Throwable ignored) {
            } finally {
                if (original != null) original.uncaughtException(thread, error);
                else Process.killProcess(Process.myPid());
            }
        });
    }

    static void game(Edition edition, String driver) {
        info += " | " + edition + " | driver=" + driver;
        session.edit().putString("info", info).putLong("game", System.currentTimeMillis()).commit();
    }

    @android.annotation.TargetApi(30)
    private static void recover(Context app, int pid, long since) {
        for (ApplicationExitInfo exit : app.getSystemService(ActivityManager.class)
                .getHistoricalProcessExitReasons(app.getPackageName(), pid, 1)) {
            if (exit.getTimestamp() < since || exit.getPid() != pid) return;
            int status = exit.getStatus();
            String type;
            switch (exit.getReason()) {
                case ApplicationExitInfo.REASON_CRASH_NATIVE: type = "Native crash"; break;
                case ApplicationExitInfo.REASON_CRASH: type = "Java crash"; break;
                case ApplicationExitInfo.REASON_ANR: type = "ANR"; break;
                case ApplicationExitInfo.REASON_EXIT_SELF:
                    if (status == 0) return;
                    type = "EXIT_SELF"; break;
                case ApplicationExitInfo.REASON_SIGNALED:
                    if (status != 4 && status != 6 && status != 7 && status != 8 && status != 11) return;
                    type = "Signal"; break;
                default: return;
            }
            String signal = status == 11 ? " SIGSEGV" : status == 6 ? " SIGABRT" : "";
            previous(exit.getTimestamp(), type + " / status=" + status
                    + (exit.getReason() == ApplicationExitInfo.REASON_EXIT_SELF ? "" : signal)
                    + "\n" + (exit.getDescription() == null ? "" : exit.getDescription())
                    + "\n" + crashBuffer(pid, since));
        }
    }

    private static String crashBuffer(int pid, long since) {
        java.lang.Process reader = null;
        try {
            reader = new ProcessBuilder("/system/bin/logcat", "-d", "-b", "main", "-b", "crash", "-v", "epoch",
                    "--pid=" + pid, "-t", "100", "*:W").start();
            java.lang.Process child = reader;
            StringBuffer lines = new StringBuffer();
            Thread drain = new Thread(() -> {
                readLines(child, since, lines);
            }, "CrashBuffer");
            drain.start();
            drain.join(500);
            return lines.toString();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "";
        } catch (IOException | SecurityException ignored) { return ""; }
        finally { if (reader != null) reader.destroy(); }
    }

    private static void readLines(java.lang.Process reader, long since, StringBuffer lines) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(reader.getInputStream()))) {
            String line;
            while ((line = in.readLine()) != null && lines.length() < 12000) {
                line = line.trim();
                int space = line.indexOf(' ');
                if (space < 1) continue;
                try {
                    if (Double.parseDouble(line.substring(0, space)) * 1000 >= since)
                        lines.append(line).append('\n');
                } catch (NumberFormatException ignored) {}
            }
        } catch (IOException ignored) {}
    }

    private static void previous(long time, String failure) {
        String text = new Date(time) + "\n" + session.getString("info", "") + "\n" + failure;
        long game = session.getLong("game", 0);
        if (game > 0 && runtime.lastModified() >= game) {
            try (RandomAccessFile log = new RandomAccessFile(runtime, "r")) {
                byte[] bytes = new byte[(int)Math.min(8192, log.length())];
                log.seek(log.length() - bytes.length);
                log.readFully(bytes);
                text += "\n--- device.log ---\n" + new String(bytes, StandardCharsets.UTF_8);
            } catch (IOException ignored) {}
        }
        save(text);
    }

    private static synchronized boolean save(String text) {
        FileOutputStream out = null;
        try {
            out = report.startWrite();
            out.write(text.substring(0, Math.min(text.length(), 24000)).getBytes(StandardCharsets.UTF_8));
            report.finishWrite(out);
            return true;
        } catch (IOException e) { report.failWrite(out); return false; }
    }

    static synchronized String read() {
        try { return new String(report.readFully(), StandardCharsets.UTF_8); }
        catch (IOException ignored) { return ""; }
    }
}
