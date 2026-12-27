package com.chiragwastaken.activeduels.update;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * Standalone installer process launched by {@link UpdateManager} right before the server stops.
 *
 * <p>It waits for the old server process to exit, replaces the running plugin JAR with the
 * downloaded and verified JAR, and (when requested) starts the server again using the same Java
 * executable, JVM arguments and working directory. It uses only JDK classes so it can be extracted
 * and run without loading the plugin JAR, which stays locked on Windows until the server exits.</p>
 */
public final class UpdateInstaller {
    private UpdateInstaller() {
    }

    public static void main(String[] args) {
        if (args == null || args.length < 1) {
            System.err.println("[ActiveDuels Updater] Missing state file argument.");
            return;
        }
        File stateFile = new File(args[0]);
        Properties state = new Properties();
        Reader reader = null;
        try {
            reader = new InputStreamReader(new FileInputStream(stateFile), StandardCharsets.UTF_8);
            state.load(reader);
        } catch (Throwable ex) {
            System.err.println("[ActiveDuels Updater] Could not read " + stateFile + ": " + ex);
            return;
        } finally {
            closeQuietly(reader);
        }

        File updateDir = stateFile.getAbsoluteFile().getParentFile();
        File logFile = new File(updateDir, "installer.log");
        String version = state.getProperty("version", "?");
        String oldVersion = state.getProperty("oldVersion", "?");
        boolean relaunch = "true".equalsIgnoreCase(state.getProperty("relaunch", "false"));
        log(logFile, "Starting install of ActiveDuels v" + version + " over v" + oldVersion);

        boolean installed = false;
        String error = null;
        try {
            long pid = parseLong(state.getProperty("pid"), -1L);
            if (pid > 0L) {
                waitForExit(pid, 240000L, logFile);
            }
            File staged = new File(state.getProperty("staged", ""));
            File target = new File(state.getProperty("target", ""));
            String expected = state.getProperty("sha256", "").toLowerCase(Locale.ROOT);
            if (!staged.isFile()) {
                throw new IOException("Staged JAR is missing: " + staged);
            }
            if (!sha256(staged).equals(expected)) {
                throw new IOException("Staged JAR failed its SHA-256 check");
            }
            File backup = new File(state.getProperty("backup", ""));
            if (backup.getParentFile() != null) {
                backup.getParentFile().mkdirs();
            }
            replaceWithRetry(staged, target, backup, 240000L, logFile);
            String actual = sha256(target);
            if (!actual.equals(expected)) {
                restoreBackup(backup, target);
                throw new IOException("Installed JAR failed its SHA-256 check; restored the previous JAR");
            }
            installed = true;
            log(logFile, "Installed ActiveDuels v" + version + " at " + target.getAbsolutePath()
                    + " (SHA-256 verified). Previous JAR saved at " + backup.getAbsolutePath());
        } catch (Throwable ex) {
            error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
            log(logFile, "Install failed: " + error);
        }

        writeSummary(updateDir, oldVersion, version, installed, error, relaunch);
        if (installed) {
            if (!stateFile.delete()) {
                log(logFile, "Note: could not delete " + stateFile.getName() + " after install.");
            }
        }

        if (relaunch) {
            try {
                List<String> command = launchCommand(state);
                if (command.isEmpty()) {
                    throw new IOException("No server launch command was recorded");
                }
                log(logFile, "Starting server again: " + join(command));
                ProcessBuilder builder = new ProcessBuilder(command);
                String cwd = state.getProperty("cwd", "");
                if (!cwd.isEmpty()) {
                    builder.directory(new File(cwd));
                }
                builder.inheritIO();
                Process child = builder.start();
                log(logFile, "Server restart requested (PID " + processId(child) + ").");
            } catch (Throwable ex) {
                log(logFile, "Could not restart the server automatically: " + ex);
            }
        }
    }

    private static void waitForExit(long pid, long timeoutMs, File logFile) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            Boolean alive = processAlive(pid);
            if (alive == null) {
                log(logFile, "Process state is not observable on this Java/OS; waiting for the JAR lock to release.");
                return;
            }
            if (!alive.booleanValue()) {
                log(logFile, "Server process " + pid + " exited.");
                return;
            }
            sleep(250L);
        }
        log(logFile, "Timed out waiting for server process " + pid + " to exit.");
    }

    /**
     * Returns TRUE/FALSE when process liveness can be observed, or null when the helper should
     * fall back to retrying the JAR replacement until the lock is released.
     */
    private static Boolean processAlive(long pid) {
        try {
            Class<?> handleClass = Class.forName("java.lang.ProcessHandle");
            Object optional = handleClass.getMethod("of", long.class).invoke(null, Long.valueOf(pid));
            Object present = optional.getClass().getMethod("isPresent").invoke(optional);
            if (!Boolean.TRUE.equals(present)) {
                return Boolean.FALSE;
            }
            Object handle = optional.getClass().getMethod("get").invoke(optional);
            Object result = handleClass.getMethod("isAlive").invoke(handle);
            return Boolean.valueOf(Boolean.TRUE.equals(result));
        } catch (Throwable ignored) {
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            return null;
        }
        File proc = new File("/proc/" + pid);
        if (proc.exists()) {
            try {
                byte[] data = Files.readAllBytes(new File(proc, "stat").toPath());
                String text = new String(data, StandardCharsets.UTF_8);
                int close = text.lastIndexOf(')');
                if (close >= 0 && close + 2 < text.length()) {
                    char state = text.charAt(close + 2);
                    if (state == 'Z' || state == 'X' || state == 'x') {
                        return Boolean.FALSE;
                    }
                }
            } catch (Throwable ignored) {
            }
            return Boolean.TRUE;
        }
        try {
            Process process = new ProcessBuilder("kill", "-0", String.valueOf(pid)).redirectErrorStream(true).start();
            InputStream in = process.getInputStream();
            byte[] buffer = new byte[256];
            while (in.read(buffer) >= 0) {
                // drain
            }
            closeQuietly(in);
            int code = process.waitFor();
            return Boolean.valueOf(code == 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void replaceWithRetry(File staged, File target, File backup, long timeoutMs, File logFile) throws IOException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        IOException last = null;
        boolean backedUp = false;
        while (true) {
            try {
                if (target.exists() && !backedUp) {
                    Files.copy(target.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    backedUp = true;
                }
                try {
                    Files.move(staged.toPath(), target.toPath(),
                            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(staged.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                return;
            } catch (IOException ex) {
                last = ex;
                if (System.currentTimeMillis() >= deadline) {
                    break;
                }
                sleep(500L);
            }
        }
        StringBuilder message = new StringBuilder("Could not replace ")
                .append(target.getAbsolutePath())
                .append(" (is the server still running, or is the plugins folder read-only?)");
        if (last != null && last.getMessage() != null) {
            message.append(": ").append(last.getMessage());
        }
        log(logFile, message.toString());
        throw new IOException(message.toString());
    }

    private static void restoreBackup(File backup, File target) {
        try {
            if (backup.isFile()) {
                Files.copy(backup.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Throwable ignored) {
        }
    }

    private static List<String> launchCommand(Properties state) {
        List<String> command = new ArrayList<String>();
        int count = (int) parseLong(state.getProperty("launch.arg.count"), 0L);
        for (int i = 0; i < count; i++) {
            String arg = state.getProperty("launch.arg." + i);
            if (arg != null) {
                command.add(arg);
            }
        }
        return command;
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        InputStream in = new FileInputStream(file);
        try {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                if (read > 0) {
                    digest.update(buffer, 0, read);
                }
            }
        } finally {
            closeQuietly(in);
        }
        byte[] hash = digest.digest();
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (int i = 0; i < hash.length; i++) {
            int value = hash[i] & 0xFF;
            if (value < 16) {
                hex.append('0');
            }
            hex.append(Integer.toHexString(value));
        }
        return hex.toString();
    }

    private static void writeSummary(File updateDir, String oldVersion, String version, boolean installed,
                                     String error, boolean relaunch) {
        try {
            File file = new File(updateDir, "last-install.txt");
            Writer writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8);
            try {
                writer.write("time=" + System.currentTimeMillis() + "\n");
                writer.write("from=" + oldVersion + "\n");
                writer.write("to=" + version + "\n");
                writer.write("status=" + (installed ? "installed" : "failed") + "\n");
                writer.write("relaunch=" + relaunch + "\n");
                if (error != null) {
                    writer.write("error=" + error + "\n");
                }
            } finally {
                closeQuietly(writer);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String processId(Process process) {
        try {
            return String.valueOf(Process.class.getMethod("pid").invoke(process));
        } catch (Throwable ignored) {
            return "?";
        }
    }

    private static long parseLong(String value, long fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static String join(List<String> parts) {
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            if (part.indexOf(' ') >= 0) {
                builder.append('"').append(part).append('"');
            } else {
                builder.append(part);
            }
        }
        return builder.toString();
    }

    private static void log(File logFile, String message) {
        String line = "[ActiveDuels Updater] " + message;
        System.out.println(line);
        try {
            if (logFile.getParentFile() != null) {
                logFile.getParentFile().mkdirs();
            }
            Writer writer = new OutputStreamWriter(new FileOutputStream(logFile, true), StandardCharsets.UTF_8);
            try {
                writer.write("[" + new java.util.Date().toString() + "] " + message + "\n");
            } finally {
                closeQuietly(writer);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static void closeQuietly(java.io.Closeable closeable) {
        if (closeable != null) {
            try {
                closeable.close();
            } catch (Throwable ignored) {
            }
        }
    }
}
