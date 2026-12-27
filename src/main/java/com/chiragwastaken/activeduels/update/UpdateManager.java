package com.chiragwastaken.activeduels.update;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.util.Messages;
import com.chiragwastaken.activeduels.util.Settings;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Checks GitHub Releases for a newer ActiveDuels version, downloads and verifies the JAR, replaces
 * the running plugin JAR through a tiny detached helper process, and restarts the server so the
 * update takes effect.
 *
 * <p>All checks and downloads run asynchronously; state changes, broadcasts and the shutdown run
 * on the server thread. Only JDK networking APIs are used, so the plugin still has no runtime
 * dependencies.</p>
 */
public final class UpdateManager {
    private static final String DEFAULT_USER_AGENT = "ActiveDuels-UpdateChecker";
    private static final int MAX_FEED_BYTES = 2 * 1024 * 1024;
    private static final long MAX_JAR_BYTES = 64L * 1024L * 1024L;

    private final ActiveDuelsPlugin plugin;
    private final Object lock = new Object();

    private BukkitTask checkTask;
    private BukkitTask restartTask;

    private volatile boolean checking;
    private volatile boolean shuttingDown;
    private volatile boolean helperLaunched;
    private volatile boolean restartPending;
    private volatile boolean restartRelaunch = true;
    private volatile boolean waitingForDuel;
    private volatile boolean waitingForEmpty;
    private volatile int countdownSeconds = -1;

    private volatile StagedUpdate staged;
    private volatile String onStopNotifiedVersion;
    private volatile String latestVersion;
    private volatile String latestReleaseUrl;
    private volatile String lastError;
    private volatile long lastCheckAt;

    public UpdateManager(ActiveDuelsPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ lifecycle

    public void start() {
        shuttingDown = false;
        helperLaunched = false;
        cleanupStaleState();
        scheduleChecks();
    }

    public void reload() {
        cancelRestartTask();
        restartPending = false;
        onStopNotifiedVersion = null;
        scheduleChecks();
        Settings settings = plugin.getSettings();
        StagedUpdate current = staged;
        if (current != null && current.file.isFile() && settings.autoUpdateEnabled && !helperLaunched && !shuttingDown) {
            if ("on-stop".equals(settings.autoUpdateMode)) {
                plugin.getLogger().info("[Updater] ActiveDuels v" + current.version
                        + " is staged and will be installed when the server next stops (auto-update.mode=on-stop).");
            } else {
                scheduleRestart(current, !"shutdown".equals(settings.autoUpdateMode));
            }
        }
    }

    public void shutdown() {
        shuttingDown = true;
        cancelCheckTask();
        cancelRestartTask();
        // Any staged update that was not applied by the countdown (on-stop mode, disabled auto
        // apply, or a manual server stop) is still swapped in before the JVM exits so the next
        // start uses the new JAR. The helper does not restart the server here.
        StagedUpdate current = staged;
        if (current != null && current.file.isFile() && !helperLaunched) {
            plugin.getLogger().info("[Updater] Installing staged ActiveDuels v" + current.version
                    + " for the next server start.");
            applyStaged(false, false);
        }
    }

    private void cleanupStaleState() {
        File updateDir = updateDir();
        if (!updateDir.isDirectory()) {
            return;
        }
        File pending = new File(updateDir, "pending.properties");
        if (pending.isFile()) {
            plugin.getLogger().warning("[Updater] Found an unfinished installer state file from a previous run; removing it.");
            if (!pending.delete()) {
                plugin.getLogger().warning("[Updater] Could not delete " + pending.getAbsolutePath() + ".");
            }
        }
        File[] files = updateDir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isFile() && file.getName().endsWith(".part")) {
                    if (!file.delete()) {
                        plugin.getLogger().warning("[Updater] Could not delete partial download " + file.getName() + ".");
                    }
                }
            }
        }
    }

    private void scheduleChecks() {
        cancelCheckTask();
        Settings settings = plugin.getSettings();
        if (!settings.autoUpdateEnabled) {
            return;
        }
        long intervalTicks = Math.max(1, settings.autoUpdateCheckIntervalMinutes) * 60L * 20L;
        long initialTicks = settings.autoUpdateCheckOnStartup ? 100L : intervalTicks;
        checkTask = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            @Override
            public void run() {
                if (shuttingDown || helperLaunched || checking || !plugin.getSettings().autoUpdateEnabled) {
                    return;
                }
                startCheck(null, true);
            }
        }, initialTicks, intervalTicks);
    }

    private void cancelCheckTask() {
        if (checkTask != null) {
            try {
                checkTask.cancel();
            } catch (Throwable ignored) {
            }
            checkTask = null;
        }
    }

    private void cancelRestartTask() {
        if (restartTask != null) {
            try {
                restartTask.cancel();
            } catch (Throwable ignored) {
            }
            restartTask = null;
        }
        countdownSeconds = -1;
        waitingForDuel = false;
        waitingForEmpty = false;
    }

    // ------------------------------------------------------------------ public state for commands

    public boolean isChecking() {
        return checking;
    }

    public boolean isRestartPending() {
        return restartPending || helperLaunched;
    }

    public boolean isHelperLaunched() {
        return helperLaunched;
    }

    public boolean isWaitingForDuel() {
        return waitingForDuel;
    }

    public boolean isWaitingForEmpty() {
        return waitingForEmpty;
    }

    public int getCountdownSeconds() {
        return countdownSeconds;
    }

    public StagedUpdate getStagedUpdate() {
        return staged;
    }

    public String getLatestVersion() {
        return latestVersion;
    }

    public String getLatestReleaseUrl() {
        return latestReleaseUrl;
    }

    public String getLastError() {
        return lastError;
    }

    public long getLastCheckAt() {
        return lastCheckAt;
    }

    // ------------------------------------------------------------------ manual check / install

    public interface CheckCallback {
        void onResult(CheckResult result);
    }

    /** Runs a manual update check on the next tick, without auto-applying the result. */
    public void checkNow(final CheckCallback callback) {
        if (shuttingDown || helperLaunched) {
            if (callback != null) {
                callback.onResult(CheckResult.error("The server is already installing an update."));
            }
            return;
        }
        if (checking) {
            if (callback != null) {
                callback.onResult(new CheckResult("busy", "An update check is already running.", null));
            }
            return;
        }
        startCheck(callback, false);
    }

    /** Launches the installer immediately for the staged JAR. Returns false when it could not start. */
    public boolean installStagedNow(boolean relaunch) {
        StagedUpdate current = staged;
        if (current == null || !current.file.isFile()) {
            return false;
        }
        return applyStaged(relaunch, true);
    }

    private void startCheck(final CheckCallback callback, final boolean automatic) {
        checking = true;
        if (callback == null) {
            if (automatic) {
                // Keep routine checks quiet unless something is found or fails.
            }
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, new Runnable() {
            @Override
            public void run() {
                CheckResult result;
                try {
                    result = performCheck();
                } catch (Throwable ex) {
                    result = CheckResult.error(describe(ex));
                }
                checking = false;
                if (!plugin.isEnabled()) {
                    return;
                }
                final CheckResult finalResult = result;
                Bukkit.getScheduler().runTask(plugin, new Runnable() {
                    @Override
                    public void run() {
                        handleResult(finalResult, callback, automatic);
                    }
                });
            }
        });
    }

    private void handleResult(CheckResult result, CheckCallback callback, boolean automatic) {
        lastCheckAt = System.currentTimeMillis();
        if ("error".equals(result.status)) {
            lastError = result.message;
            plugin.getLogger().warning("[Updater] " + result.message);
        } else {
            lastError = null;
            if ("staged".equals(result.status) && result.update != null) {
                StagedUpdate update = result.update;
                StagedUpdate previous = staged;
                staged = update;
                if (previous != null && previous.file != null && !previous.file.equals(update.file)) {
                    if (previous.file.isFile() && !previous.file.delete()) {
                        plugin.getLogger().warning("[Updater] Could not delete older staged JAR " + previous.file.getName() + ".");
                    }
                }
                plugin.getLogger().info("[Updater] " + result.message + " (ActiveDuels v" + update.version + ").");
                if (automatic && plugin.getSettings().autoUpdateEnabled && !helperLaunched && !shuttingDown) {
                    autoApply(update);
                }
            } else if (automatic && "up-to-date".equals(result.status)) {
                // Do not spam the console every hour when nothing changed.
            }
        }
        if (callback != null) {
            callback.onResult(result);
        }
    }

    private void autoApply(StagedUpdate update) {
        Settings settings = plugin.getSettings();
        if ("on-stop".equals(settings.autoUpdateMode)) {
            if (!update.version.equals(onStopNotifiedVersion)) {
                onStopNotifiedVersion = update.version;
                plugin.getLogger().info("[Updater] auto-update.mode=on-stop: ActiveDuels v" + update.version
                        + " will replace the current JAR when the server next stops.");
                broadcastAdmins("update.staged-on-stop", update.version);
            }
            return;
        }
        scheduleRestart(update, !"shutdown".equals(settings.autoUpdateMode));
    }

    private void broadcastAdmins(String key, Object... placeholders) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission("activeduels.admin")) {
                player.sendMessage(Messages.msg(key, placeholders));
            }
        }
    }

    private CheckResult performCheck() {
        Settings settings = plugin.getSettings();
        String feedUrl = settings.autoUpdateFeedUrl;
        String currentVersion = plugin.getDescription().getVersion();
        lastCheckAt = System.currentTimeMillis();

        String etag = readEtag(feedUrl);
        HttpText response;
        try {
            response = httpGetText(feedUrl, etag, MAX_FEED_BYTES);
        } catch (IOException ex) {
            return CheckResult.error("Could not reach the release feed: " + describe(ex));
        }
        if (response.code == 304) {
            return new CheckResult("unchanged", "ActiveDuels is up to date (v" + currentVersion + ").", null);
        }
        if (response.code != 200) {
            String detail = response.code == 403 && response.body.toLowerCase(Locale.ROOT).contains("rate limit")
                    ? "GitHub API rate limit reached; try again later"
                    : (response.code == 404 ? "Release feed not found" : "Release feed returned HTTP " + response.code);
            return CheckResult.error(detail + ".");
        }
        Map<String, Object> release;
        try {
            release = MiniJson.asObject(MiniJson.parse(response.body));
        } catch (Throwable ex) {
            return CheckResult.error("Release feed returned invalid JSON: " + describe(ex));
        }
        if (release == null) {
            return CheckResult.error("Release feed returned an unexpected response.");
        }
        String tag = MiniJson.asString(release.get("tag_name"));
        String htmlUrl = MiniJson.asString(release.get("html_url"));
        String version = normalizeVersion(tag);
        if (version.isEmpty()) {
            return CheckResult.error("The latest release has no usable version tag.");
        }
        latestVersion = version;
        latestReleaseUrl = htmlUrl;
        if (MiniJson.asBoolean(release.get("draft")) || MiniJson.asBoolean(release.get("prerelease"))) {
            return new CheckResult("up-to-date", "No stable release is published yet (current v" + currentVersion + ").", null);
        }
        if (compareVersions(version, currentVersion) <= 0) {
            saveEtag(feedUrl, response.etag);
            return new CheckResult("up-to-date", "ActiveDuels is up to date (v" + currentVersion + ").", null);
        }

        List<Object> assets = MiniJson.asList(release.get("assets"));
        ReleaseAsset jarAsset = chooseJarAsset(assets, version);
        if (jarAsset == null) {
            return CheckResult.error("Release v" + version + " has no ActiveDuels JAR asset.");
        }
        if (jarAsset.downloadUrl == null || jarAsset.downloadUrl.trim().isEmpty()) {
            return CheckResult.error("Release v" + version + " has no download link for " + jarAsset.name + ".");
        }
        String expectedSha;
        try {
            expectedSha = checksumFor(jarAsset, assets);
        } catch (IOException ex) {
            return CheckResult.error("Could not fetch the release checksum: " + describe(ex));
        }
        if (expectedSha == null) {
            return CheckResult.error("Release v" + version + " has no SHA-256 checksum; refusing to install an unverified JAR.");
        }

        File updateDir = updateDir();
        if (!updateDir.isDirectory() && !updateDir.mkdirs()) {
            return CheckResult.error("Could not create the update folder " + updateDir.getAbsolutePath() + ".");
        }
        StagedUpdate existing = staged;
        if (existing != null && existing.version.equals(version) && existing.file.isFile()
                && expectedSha.equalsIgnoreCase(existing.sha256)) {
            clearEtag();
            return CheckResult.staged(existing, "Update v" + version + " is already downloaded and verified");
        }
        File stagedFile = new File(updateDir, "ActiveDuels-" + safeFileName(version) + ".jar");
        if (stagedFile.isFile()) {
            try {
                if (sha256(stagedFile).equalsIgnoreCase(expectedSha)) {
                    validateJar(stagedFile, version);
                    StagedUpdate reused = new StagedUpdate(version, tag, jarAsset.name, expectedSha.toLowerCase(Locale.ROOT),
                            htmlUrl, stagedFile);
                    clearEtag();
                    return CheckResult.staged(reused, "Update v" + version + " is already downloaded and verified");
                }
            } catch (Throwable ignored) {
            }
            if (!stagedFile.delete()) {
                plugin.getLogger().warning("[Updater] Could not delete old staged JAR " + stagedFile.getName() + ".");
            }
        }

        File partFile = new File(updateDir, stagedFile.getName() + ".part");
        try {
            downloadJar(jarAsset.downloadUrl, partFile, expectedSha, jarAsset.size);
            validateJar(partFile, version);
            try {
                Files.move(partFile.toPath(), stagedFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                Files.move(partFile.toPath(), stagedFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Throwable ex) {
            deleteQuietly(partFile);
            return CheckResult.error("Could not download ActiveDuels v" + version + ": " + describe(ex));
        }
        clearEtag();
        StagedUpdate update = new StagedUpdate(version, tag, jarAsset.name, expectedSha.toLowerCase(Locale.ROOT), htmlUrl, stagedFile);
        return CheckResult.staged(update, "Downloaded and verified update v" + version);
    }

    // ------------------------------------------------------------------ restart scheduling

    private void scheduleRestart(final StagedUpdate update, boolean relaunch) {
        if (helperLaunched || shuttingDown) {
            return;
        }
        synchronized (lock) {
            if (restartTask != null) {
                return;
            }
            restartRelaunch = relaunch;
            restartPending = true;
            countdownSeconds = -1;
            waitingForDuel = false;
            waitingForEmpty = false;
            restartTask = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
                @Override
                public void run() {
                    tickRestart(update);
                }
            }, 20L, 20L);
        }
    }

    private void tickRestart(StagedUpdate update) {
        if (helperLaunched || shuttingDown || staged == null) {
            cancelRestartTask();
            restartPending = false;
            return;
        }
        if (plugin.getDuelManager().activeDuelCount() > 0) {
            if (countdownSeconds >= 0) {
                countdownSeconds = -1;
                broadcast("update.restart-paused-duel");
                plugin.getLogger().info("[Updater] Update restart paused until the active duel finishes.");
            }
            waitingForDuel = true;
            return;
        }
        waitingForDuel = false;
        int online = Bukkit.getOnlinePlayers().size();
        if (online == 0) {
            plugin.getLogger().info("[Updater] No players online; installing ActiveDuels v" + update.version + " now.");
            boolean relaunch = restartRelaunch;
            cancelRestartTask();
            restartPending = false;
            applyStaged(relaunch, true);
            return;
        }
        if (!plugin.getSettings().autoUpdateRestartWhenPlayersOnline) {
            waitingForEmpty = true;
            return;
        }
        waitingForEmpty = false;
        if (countdownSeconds < 0) {
            countdownSeconds = plugin.getSettings().autoUpdateRestartDelaySeconds;
            if (countdownSeconds <= 0) {
                boolean relaunch = restartRelaunch;
                cancelRestartTask();
                restartPending = false;
                broadcast("update.restart-now", update.version);
                applyStaged(relaunch, true);
                return;
            }
            broadcast("update.restart-countdown", String.valueOf(countdownSeconds), update.version);
            plugin.getLogger().info("[Updater] Restarting in " + countdownSeconds + "s to install ActiveDuels v"
                    + update.version + ".");
            return;
        }
        if (countdownSeconds <= 5 || countdownSeconds % 10 == 0) {
            broadcast("update.restart-countdown", String.valueOf(countdownSeconds), update.version);
        }
        countdownSeconds--;
        if (countdownSeconds <= 0) {
            boolean relaunch = restartRelaunch;
            cancelRestartTask();
            restartPending = false;
            broadcast("update.restart-now", update.version);
            plugin.getLogger().info("[Updater] Restarting now to install ActiveDuels v" + update.version + ".");
            applyStaged(relaunch, true);
        }
    }

    private void broadcast(String key, Object... placeholders) {
        String message = Messages.msg(key, placeholders);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(message);
        }
    }

    // ------------------------------------------------------------------ applying the staged JAR

    private boolean applyStaged(boolean relaunch, boolean stopServer) {
        synchronized (lock) {
            if (helperLaunched) {
                return true;
            }
            StagedUpdate update = staged;
            if (update == null || !update.file.isFile()) {
                lastError = "No downloaded update is ready to install.";
                plugin.getLogger().warning("[Updater] " + lastError);
                return false;
            }
            try {
                File dataFolder = plugin.getDataFolder();
                File updateDir = new File(dataFolder, "update");
                File helperDir = new File(updateDir, "helper");
                File helperClass = new File(helperDir, "com/chiragwastaken/activeduels/update/UpdateInstaller.class");
                extractResource("com/chiragwastaken/activeduels/update/UpdateInstaller.class", helperClass);

                File target = findPluginJar();
                if (target == null || !target.isFile()) {
                    throw new IOException("ActiveDuels is not running from a JAR file ("
                            + (target == null ? "unknown location" : target.getAbsolutePath()) + ").");
                }
                File backup = new File(new File(updateDir, "backup"), target.getName());
                if (backup.getParentFile() != null && !backup.getParentFile().isDirectory() && !backup.getParentFile().mkdirs()) {
                    throw new IOException("Could not create " + backup.getParentFile().getAbsolutePath());
                }
                File stateFile = new File(updateDir, "pending.properties");
                Properties props = new Properties();
                props.setProperty("staged", update.file.getCanonicalPath());
                props.setProperty("target", target.getPath());
                props.setProperty("backup", backup.getCanonicalPath());
                props.setProperty("sha256", update.sha256);
                props.setProperty("version", update.version);
                props.setProperty("oldVersion", plugin.getDescription().getVersion());
                props.setProperty("relaunch", String.valueOf(relaunch));
                props.setProperty("pid", String.valueOf(currentPid()));
                props.setProperty("cwd", new File(System.getProperty("user.dir", ".")).getCanonicalPath());
                List<String> launch = buildLaunchCommand();
                props.setProperty("launch.arg.count", String.valueOf(launch.size()));
                for (int i = 0; i < launch.size(); i++) {
                    props.setProperty("launch.arg." + i, launch.get(i));
                }
                Writer writer = new OutputStreamWriter(new FileOutputStream(stateFile), StandardCharsets.UTF_8);
                try {
                    props.store(writer, "ActiveDuels pending update");
                } finally {
                    closeQuietly(writer);
                }

                String javaExe = new File(System.getProperty("java.home"), "bin/java" + (isWindows() ? ".exe" : "")).getAbsolutePath();
                ProcessBuilder builder = new ProcessBuilder(javaExe, "-cp", helperDir.getAbsolutePath(),
                        "com.chiragwastaken.activeduels.update.UpdateInstaller", stateFile.getAbsolutePath());
                builder.directory(dataFolder);
                builder.inheritIO();
                builder.start();

                helperLaunched = true;
                cancelRestartTask();
                restartPending = false;
                plugin.getLogger().info("[Updater] Installer started for ActiveDuels v" + update.version
                        + " (replacing " + target.getName() + "). "
                        + (relaunch ? "The server will start again automatically." : "Start the server again to use the new version."));
                if (stopServer) {
                    Bukkit.getScheduler().runTask(plugin, new Runnable() {
                        @Override
                        public void run() {
                            Bukkit.shutdown();
                        }
                    });
                }
                return true;
            } catch (Throwable ex) {
                lastError = "Could not start the installer: " + describe(ex);
                plugin.getLogger().log(Level.WARNING, "[Updater] " + lastError, ex);
                restartPending = false;
                return false;
            }
        }
    }

    /**
     * Finds the real plugin JAR in the plugins folder. On Paper, the class code source points at
     * the remapped copy in plugins/.paper-remapped/, which must never be replaced; replacing the
     * original JAR lets Paper remap the new version on the next start.
     */
    private File findPluginJar() {
        File pluginsDir = plugin.getDataFolder().getParentFile();
        String currentVersion = plugin.getDescription().getVersion();
        File fallback = null;
        if (pluginsDir != null && pluginsDir.isDirectory()) {
            File[] files = pluginsDir.listFiles();
            if (files != null) {
                for (File file : files) {
                    if (!file.isFile() || !file.getName().toLowerCase(Locale.ROOT).endsWith(".jar")) {
                        continue;
                    }
                    String[] info = readPluginYml(file);
                    if (info == null || !"ActiveDuels".equalsIgnoreCase(info[0])) {
                        continue;
                    }
                    if (info[1] != null && compareVersions(normalizeVersion(info[1]), currentVersion) == 0) {
                        try {
                            return file.getCanonicalFile();
                        } catch (IOException ignored) {
                            return file.getAbsoluteFile();
                        }
                    }
                    if (fallback == null) {
                        fallback = file;
                    }
                }
            }
        }
        if (fallback != null) {
            try {
                return fallback.getCanonicalFile();
            } catch (IOException ignored) {
                return fallback.getAbsoluteFile();
            }
        }
        // Last resort for unusual launchers that keep the plugin outside the plugins folder.
        try {
            Class<?> javaPlugin = Class.forName("org.bukkit.plugin.java.JavaPlugin");
            Method method = javaPlugin.getDeclaredMethod("getFile");
            method.setAccessible(true);
            Object value = method.invoke(plugin);
            if (value instanceof File) {
                File file = ((File) value).getCanonicalFile();
                if (file.isFile() && file.getParentFile() != null
                        && !file.getParentFile().getName().startsWith(".")) {
                    return file;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String[] readPluginYml(File file) {
        ZipFile zip = null;
        try {
            zip = new ZipFile(file);
            ZipEntry entry = zip.getEntry("plugin.yml");
            if (entry == null) {
                return null;
            }
            String name = null;
            String version = null;
            InputStream in = zip.getInputStream(entry);
            try {
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                int lines = 0;
                while ((line = reader.readLine()) != null && lines++ < 80) {
                    String trimmed = line.trim();
                    if (name == null && trimmed.startsWith("name:")) {
                        name = stripQuotes(trimmed.substring("name:".length()).trim());
                    } else if (version == null && trimmed.startsWith("version:")) {
                        version = stripQuotes(trimmed.substring("version:".length()).trim());
                    }
                }
            } finally {
                closeQuietly(in);
            }
            if (name == null) {
                return null;
            }
            return new String[]{name, version};
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (zip != null) {
                try {
                    zip.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void extractResource(String resourcePath, File target) throws IOException {
        InputStream in = plugin.getResource(resourcePath);
        if (in == null) {
            throw new IOException("Bundled updater class is missing from the plugin JAR: " + resourcePath);
        }
        try {
            File parent = target.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                throw new IOException("Could not create " + parent.getAbsolutePath());
            }
            OutputStream out = new FileOutputStream(target);
            try {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) >= 0) {
                    if (read > 0) {
                        out.write(buffer, 0, read);
                    }
                }
            } finally {
                closeQuietly(out);
            }
        } finally {
            closeQuietly(in);
        }
    }

    private List<String> buildLaunchCommand() {
        // Java 9+: the ProcessHandle API gives the exact executable and argument list of this JVM.
        try {
            Class<?> handleClass = Class.forName("java.lang.ProcessHandle");
            Object current = handleClass.getMethod("current").invoke(null);
            Object info = handleClass.getMethod("info").invoke(current);
            Class<?> infoClass = Class.forName("java.lang.ProcessHandle$Info");
            String executable = (String) unwrapOptional(infoClass.getMethod("command").invoke(info));
            Object argumentsValue = unwrapOptional(infoClass.getMethod("arguments").invoke(info));
            if (executable != null && !executable.isEmpty() && argumentsValue instanceof String[]) {
                String[] arguments = (String[]) argumentsValue;
                List<String> command = new ArrayList<String>();
                command.add(executable);
                for (String argument : arguments) {
                    command.add(argument);
                }
                if (command.size() > 1) {
                    return command;
                }
            }
        } catch (Throwable ignored) {
        }
        // Java 8 fallback: rebuild `java [jvm args] -jar server.jar args` or `java -cp ... Main args`.
        List<String> command = new ArrayList<String>();
        String javaHome = System.getProperty("java.home", "");
        File javaExe = new File(javaHome, "bin/java" + (isWindows() ? ".exe" : ""));
        command.add(javaExe.getAbsolutePath());
        try {
            for (String argument : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                if (!isTransientDebugArgument(argument)) {
                    command.add(argument);
                }
            }
        } catch (Throwable ignored) {
        }
        String sunCommand = System.getProperty("sun.java.command", "");
        List<String> tokens = splitCommand(sunCommand);
        if (!tokens.isEmpty() && tokens.get(0).toLowerCase(Locale.ROOT).endsWith(".jar")) {
            command.add("-jar");
            command.addAll(tokens);
        } else if (!tokens.isEmpty()) {
            String classpath = System.getProperty("java.class.path", "");
            if (!classpath.isEmpty()) {
                command.add("-cp");
                command.add(classpath);
            }
            command.addAll(tokens);
        }
        return command;
    }

    private static Object unwrapOptional(Object optional) throws Exception {
        if (optional == null) {
            return null;
        }
        Object present = optional.getClass().getMethod("isPresent").invoke(optional);
        if (!Boolean.TRUE.equals(present)) {
            return null;
        }
        return optional.getClass().getMethod("get").invoke(optional);
    }

    private static boolean isTransientDebugArgument(String argument) {
        return argument.startsWith("-agentlib:jdwp") || argument.startsWith("-Xrunjdwp")
                || argument.equals("-Xdebug");
    }

    private static List<String> splitCommand(String commandLine) {
        List<String> tokens = new ArrayList<String>();
        if (commandLine == null) {
            return tokens;
        }
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < commandLine.length(); i++) {
            char c = commandLine.charAt(i);
            if (c == '"') {
                quoted = !quoted;
            } else if (Character.isWhitespace(c) && !quoted) {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    private static long currentPid() {
        try {
            String name = ManagementFactory.getRuntimeMXBean().getName();
            int at = name.indexOf('@');
            return Long.parseLong(at > 0 ? name.substring(0, at) : name);
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    // ------------------------------------------------------------------ release metadata

    private ReleaseAsset chooseJarAsset(List<Object> assets, String version) {
        if (assets == null) {
            return null;
        }
        List<ReleaseAsset> candidates = new ArrayList<ReleaseAsset>();
        for (Object entry : assets) {
            Map<String, Object> map = MiniJson.asObject(entry);
            if (map == null) {
                continue;
            }
            String name = MiniJson.asString(map.get("name"));
            if (name == null) {
                continue;
            }
            String lower = name.toLowerCase(Locale.ROOT);
            if (!lower.endsWith(".jar") || lower.contains("-sources") || lower.contains("-javadoc")) {
                continue;
            }
            String url = MiniJson.asString(map.get("browser_download_url"));
            if (url == null) {
                url = MiniJson.asString(map.get("url"));
            }
            ReleaseAsset asset = new ReleaseAsset();
            asset.name = name;
            asset.downloadUrl = url;
            asset.digest = MiniJson.asString(map.get("digest"));
            asset.size = MiniJson.asLong(map.get("size"));
            candidates.add(asset);
            if (name.equalsIgnoreCase("ActiveDuels-" + version + ".jar")) {
                return asset;
            }
        }
        for (ReleaseAsset candidate : candidates) {
            if (candidate.name.toLowerCase(Locale.ROOT).startsWith("activeduels")) {
                return candidate;
            }
        }
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    private String checksumFor(ReleaseAsset jarAsset, List<Object> assets) throws IOException {
        String fromDigest = normalizeSha(jarAsset.digest);
        if (fromDigest != null) {
            return fromDigest;
        }
        if (assets != null) {
            String digestName = jarAsset.name + ".sha256";
            for (Object entry : assets) {
                Map<String, Object> map = MiniJson.asObject(entry);
                if (map == null) {
                    continue;
                }
                String name = MiniJson.asString(map.get("name"));
                if (digestName.equalsIgnoreCase(name)) {
                    String url = MiniJson.asString(map.get("browser_download_url"));
                    if (url == null) {
                        url = MiniJson.asString(map.get("url"));
                    }
                    if (url != null) {
                        HttpText text = httpGetText(url, null, 4096);
                        if (text.code == 200) {
                            String token = text.body.trim().split("\\s+")[0];
                            String normalized = normalizeSha(token);
                            if (normalized != null) {
                                return normalized;
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    private static String normalizeSha(String value) {
        if (value == null) {
            return null;
        }
        String candidate = value.trim().toLowerCase(Locale.ROOT);
        if (candidate.startsWith("sha256:")) {
            candidate = candidate.substring("sha256:".length()).trim();
        }
        if (candidate.matches("[0-9a-f]{64}")) {
            return candidate;
        }
        return null;
    }

    private void downloadJar(String url, File partFile, String expectedSha, long expectedSize) throws IOException {
        String current = url;
        for (int redirects = 0; redirects < 8; redirects++) {
            HttpURLConnection connection = openConnection(current, null);
            connection.setRequestProperty("Accept", "application/octet-stream, */*");
            int code = connection.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null) {
                    throw new IOException("Download redirect had no Location header");
                }
                current = new URL(new URL(current), location).toString();
                continue;
            }
            if (code != 200) {
                String detail = readErrorSnippet(connection);
                connection.disconnect();
                throw new IOException("Download returned HTTP " + code + (detail.isEmpty() ? "" : " (" + detail + ")"));
            }
            File parent = partFile.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                connection.disconnect();
                throw new IOException("Could not create " + parent.getAbsolutePath());
            }
            MessageDigest digest;
            try {
                digest = MessageDigest.getInstance("SHA-256");
            } catch (Exception ex) {
                connection.disconnect();
                throw new IOException("SHA-256 is unavailable");
            }
            long total = 0L;
            InputStream in = connection.getInputStream();
            OutputStream out = new FileOutputStream(partFile);
            try {
                byte[] buffer = new byte[16384];
                int read;
                while ((read = in.read(buffer)) >= 0) {
                    if (read == 0) {
                        continue;
                    }
                    total += read;
                    if (total > MAX_JAR_BYTES) {
                        throw new IOException("Downloaded JAR is larger than 64 MB");
                    }
                    out.write(buffer, 0, read);
                    digest.update(buffer, 0, read);
                }
            } finally {
                closeQuietly(in);
                closeQuietly(out);
                connection.disconnect();
            }
            if (expectedSize > 0L && total != expectedSize) {
                throw new IOException("Downloaded size " + total + " does not match release asset size " + expectedSize);
            }
            String actual = toHex(digest.digest());
            if (!actual.equalsIgnoreCase(expectedSha)) {
                throw new IOException("SHA-256 mismatch (expected " + expectedSha + ", got " + actual + ")");
            }
            return;
        }
        throw new IOException("Too many download redirects");
    }

    private void validateJar(File file, String expectedVersion) throws IOException {
        ZipFile zip = new ZipFile(file);
        try {
            ZipEntry entry = zip.getEntry("plugin.yml");
            if (entry == null) {
                throw new IOException("Downloaded file is not an ActiveDuels plugin JAR (no plugin.yml)");
            }
            InputStream in = zip.getInputStream(entry);
            String name = null;
            String version = null;
            try {
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                int lines = 0;
                while ((line = reader.readLine()) != null && lines++ < 80) {
                    String trimmed = line.trim();
                    if (trimmed.startsWith("name:")) {
                        name = stripQuotes(trimmed.substring("name:".length()).trim());
                    } else if (trimmed.startsWith("version:")) {
                        version = stripQuotes(trimmed.substring("version:".length()).trim());
                    }
                }
            } finally {
                closeQuietly(in);
            }
            if (!"ActiveDuels".equalsIgnoreCase(name)) {
                throw new IOException("Downloaded JAR plugin.yml is for '" + name + "', not ActiveDuels");
            }
            if (version != null && compareVersions(normalizeVersion(version), expectedVersion) != 0) {
                throw new IOException("Downloaded JAR version '" + version + "' does not match release v" + expectedVersion);
            }
        } finally {
            try {
                zip.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static String stripQuotes(String value) {
        if (value == null) {
            return null;
        }
        String result = value.trim();
        if (result.length() >= 2) {
            char first = result.charAt(0);
            char last = result.charAt(result.length() - 1);
            if ((first == '\'' && last == '\'') || (first == '"' && last == '"')) {
                result = result.substring(1, result.length() - 1).trim();
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ HTTP and files

    private static final class HttpText {
        final int code;
        final String body;
        final String etag;

        HttpText(int code, String body, String etag) {
            this.code = code;
            this.body = body;
            this.etag = etag;
        }
    }

    private HttpText httpGetText(String url, String etag, int maxBytes) throws IOException {
        String current = url;
        for (int redirects = 0; redirects < 8; redirects++) {
            HttpURLConnection connection = openConnection(current, redirects == 0 ? etag : null);
            int code = connection.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null) {
                    throw new IOException("Redirect had no Location header");
                }
                current = new URL(new URL(current), location).toString();
                continue;
            }
            String responseEtag = connection.getHeaderField("ETag");
            if (code == 304) {
                connection.disconnect();
                return new HttpText(304, "", responseEtag);
            }
            if (code != 200) {
                String snippet = readErrorSnippet(connection);
                connection.disconnect();
                return new HttpText(code, snippet, responseEtag);
            }
            InputStream in = connection.getInputStream();
            byte[] data;
            try {
                java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int read;
                while ((read = in.read(chunk)) >= 0) {
                    if (read > 0) {
                        buffer.write(chunk, 0, read);
                        if (buffer.size() > maxBytes) {
                            throw new IOException("Response from " + current + " is too large");
                        }
                    }
                }
                data = buffer.toByteArray();
            } finally {
                closeQuietly(in);
                connection.disconnect();
            }
            return new HttpText(200, new String(data, StandardCharsets.UTF_8), responseEtag);
        }
        throw new IOException("Too many redirects");
    }

    private HttpURLConnection openConnection(String url, String etag) throws IOException {
        URLConnection raw = new URL(url).openConnection();
        if (!(raw instanceof HttpURLConnection)) {
            throw new IOException("Unsupported URL: " + url);
        }
        HttpURLConnection connection = (HttpURLConnection) raw;
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", DEFAULT_USER_AGENT + "/" + plugin.getDescription().getVersion()
                + " (+https://github.com/chiragwastaken/active-duels)");
        connection.setRequestProperty("Accept", "application/vnd.github+json, application/json, */*");
        if (etag != null && !etag.isEmpty()) {
            connection.setRequestProperty("If-None-Match", etag);
        }
        return connection;
    }

    private static String readErrorSnippet(HttpURLConnection connection) {
        try {
            InputStream error = connection.getErrorStream();
            if (error == null) {
                return "";
            }
            byte[] buffer = new byte[512];
            int read = error.read(buffer);
            closeQuietly(error);
            if (read <= 0) {
                return "";
            }
            String text = new String(buffer, 0, read, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
            return text.length() > 120 ? text.substring(0, 120) + "..." : text;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private File updateDir() {
        return new File(plugin.getDataFolder(), "update");
    }

    private File etagFile() {
        return new File(updateDir(), "etag.properties");
    }

    private String readEtag(String feedUrl) {
        File file = etagFile();
        if (!file.isFile()) {
            return null;
        }
        Properties props = new Properties();
        Reader reader = null;
        try {
            reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8);
            props.load(reader);
            if (feedUrl.equals(props.getProperty("url"))) {
                return props.getProperty("etag");
            }
        } catch (Throwable ignored) {
        } finally {
            closeQuietly(reader);
        }
        return null;
    }

    private void saveEtag(String feedUrl, String etag) {
        if (etag == null || etag.isEmpty()) {
            return;
        }
        try {
            File file = etagFile();
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory()) {
                parent.mkdirs();
            }
            Properties props = new Properties();
            props.setProperty("url", feedUrl);
            props.setProperty("etag", etag);
            Writer writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8);
            try {
                props.store(writer, "GitHub Releases ETag cache");
            } finally {
                closeQuietly(writer);
            }
        } catch (Throwable ignored) {
        }
    }

    private void clearEtag() {
        deleteQuietly(etagFile());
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
        return toHex(digest.digest());
    }

    private static String toHex(byte[] hash) {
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

    private static void deleteQuietly(File file) {
        if (file != null && file.isFile()) {
            if (!file.delete()) {
                // Best effort.
            }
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

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private static String safeFileName(String version) {
        return version.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static String describe(Throwable throwable) {
        String message = throwable.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return throwable.getClass().getSimpleName();
        }
        return message;
    }

    // ------------------------------------------------------------------ versions and results

    public static String normalizeVersion(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.startsWith("v") || value.startsWith("V")) {
            value = value.substring(1);
        }
        int cut = value.length();
        int dash = value.indexOf('-');
        int plus = value.indexOf('+');
        if (dash >= 0 && dash < cut) {
            cut = dash;
        }
        if (plus >= 0 && plus < cut) {
            cut = plus;
        }
        value = value.substring(0, cut).trim();
        if (!value.matches("[0-9]+(\\.[0-9]+)*")) {
            return value;
        }
        return value;
    }

    public static int compareVersions(String left, String right) {
        String[] a = normalizeVersion(left).split("\\.");
        String[] b = normalizeVersion(right).split("\\.");
        int length = Math.max(a.length, b.length);
        for (int i = 0; i < length; i++) {
            int x = parseVersionPart(a, i);
            int y = parseVersionPart(b, i);
            if (x != y) {
                return x < y ? -1 : 1;
            }
        }
        return 0;
    }

    private static int parseVersionPart(String[] parts, int index) {
        if (parts == null || index >= parts.length) {
            return 0;
        }
        String part = parts[index];
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < part.length() && Character.isDigit(part.charAt(i)); i++) {
            digits.append(part.charAt(i));
        }
        if (digits.length() == 0) {
            return 0;
        }
        try {
            return Integer.parseInt(digits.toString());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    public static final class StagedUpdate {
        public final String version;
        public final String tag;
        public final String assetName;
        public final String sha256;
        public final String releaseUrl;
        public final File file;

        StagedUpdate(String version, String tag, String assetName, String sha256, String releaseUrl, File file) {
            this.version = version;
            this.tag = tag;
            this.assetName = assetName;
            this.sha256 = sha256;
            this.releaseUrl = releaseUrl;
            this.file = file;
        }
    }

    public static final class CheckResult {
        public final String status;
        public final String message;
        public final StagedUpdate update;

        CheckResult(String status, String message, StagedUpdate update) {
            this.status = status;
            this.message = message;
            this.update = update;
        }

        static CheckResult error(String message) {
            return new CheckResult("error", message, null);
        }

        static CheckResult staged(StagedUpdate update, String message) {
            return new CheckResult("staged", message, update);
        }
    }

    private static final class ReleaseAsset {
        String name;
        String downloadUrl;
        String digest;
        long size;
    }
}
