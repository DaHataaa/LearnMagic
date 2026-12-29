package com.learnmagic.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * In-game updater: checks the latest GitHub release of {@link AppInfo#REPO},
 * downloads the "LearnMagic-&lt;version&gt;.jar" asset next to the running game
 * and restarts into it.
 *
 * The network work runs on daemon threads; the UI ({@link UpdateOverlay}) only
 * reads volatile state. Check and download steps can also be run synchronously
 * (used by the "--updateTest" dev flag and covered by unit tests for the pure
 * parsing / version comparison helpers).
 */
public final class UpdateManager {
    public static final int S_IDLE = 0;
    public static final int S_CHECKING = 1;
    public static final int S_UP_TO_DATE = 2;
    public static final int S_AVAILABLE = 3;
    public static final int S_DOWNLOADING = 4;
    public static final int S_DOWNLOADED = 5;
    public static final int S_ERROR = 6;

    public static final class Asset {
        public final String name;
        public final String url;
        public final long size;

        public Asset(String name, String url, long size) {
            this.name = name;
            this.url = url;
            this.size = size;
        }
    }

    public static final class Release {
        public final String tag;
        /** Version without the leading "v". */
        public final String version;
        public final String name;
        public final String notes;
        public final String assetName;
        public final String assetUrl;
        public final long assetSize;

        public Release(String tag, String version, String name, String notes, String assetName, String assetUrl, long assetSize) {
            this.tag = tag;
            this.version = version;
            this.name = name;
            this.notes = notes;
            this.assetName = assetName;
            this.assetUrl = assetUrl;
            this.assetSize = assetSize;
        }
    }

    private final String currentVersion;

    public volatile int state = S_IDLE;
    /** Parsed data of the latest published release (null until a successful check). */
    public volatile Release latest;
    public volatile String error;
    /** "check" or "download": which step produced {@link #error}. */
    public volatile String errorStage;
    public volatile String downloadedPath;
    public volatile long downloaded;
    /** Seconds left for the "update available" corner banner. */
    public volatile float noticeTimer;

    public UpdateManager() {
        this(AppInfo.VERSION);
    }

    public UpdateManager(String currentVersion) {
        this.currentVersion = currentVersion;
    }

    public String currentVersion() {
        return currentVersion;
    }

    public boolean busy() {
        int s = state;
        return s == S_CHECKING || s == S_DOWNLOADING;
    }

    /** True when a newer release is known (available, downloading or already downloaded). */
    public boolean hasUpdate() {
        int s = state;
        return (s == S_AVAILABLE || s == S_DOWNLOADING || s == S_DOWNLOADED) && latest != null;
    }

    /** Version string of the available update for the pause menu badge, or null. */
    public String availableBadge() {
        Release l = latest;
        return hasUpdate() && l != null ? l.version : null;
    }

    public void update(float dt) {
        if (noticeTimer > 0f) noticeTimer = Math.max(0f, noticeTimer - dt);
    }

    // =========================================================================
    // Pure parsing helpers (unit-tested)
    // =========================================================================

    private static String str(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return "";
        try {
            return o.get(key).getAsString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static long longVal(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return 0L;
        try {
            return o.get(key).getAsLong();
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    /** Picks the updater asset: "LearnMagic-&lt;version&gt;.jar" first, then any "LearnMagic-*.jar", then any jar. */
    public static Asset pickAsset(List<Asset> assets, String version) {
        if (assets == null) return null;
        String exact = AppInfo.ASSET_PREFIX + version + ".jar";
        for (Asset a : assets) if (exact.equals(a.name) && !a.url.isEmpty()) return a;
        for (Asset a : assets) {
            if (a.name.startsWith(AppInfo.ASSET_PREFIX) && a.name.endsWith(".jar") && !a.url.isEmpty()) return a;
        }
        for (Asset a : assets) if (a.name.endsWith(".jar") && !a.url.isEmpty()) return a;
        return null;
    }

    /** Parses the GitHub "releases/latest" JSON. Returns null when the data is unusable. */
    public static Release parseRelease(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return null;
            JsonObject root = parsed.getAsJsonObject();
            String tag = str(root, "tag_name");
            if (tag.isEmpty()) return null;
            String version = AppInfo.cleanVersion(tag);
            if (version.isEmpty()) return null;
            List<Asset> assets = new ArrayList<>();
            if (root.has("assets") && root.get("assets").isJsonArray()) {
                JsonArray arr = root.getAsJsonArray("assets");
                for (JsonElement e : arr) {
                    if (!e.isJsonObject()) continue;
                    JsonObject o = e.getAsJsonObject();
                    assets.add(new Asset(str(o, "name"), str(o, "browser_download_url"), longVal(o, "size")));
                }
            }
            Asset pick = pickAsset(assets, version);
            if (pick == null) return null;
            return new Release(tag, version, str(root, "name"), str(root, "body"), pick.name, pick.url, pick.size);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // =========================================================================
    // Checking
    // =========================================================================

    public void checkAsync(boolean userInitiated) {
        if (busy()) return;
        state = S_CHECKING;
        error = null;
        errorStage = null;
        Thread t = new Thread(() -> {
            boolean ok = runCheck();
            if (ok && state == S_AVAILABLE) noticeTimer = 10f;
        }, "learnmagic-update-check");
        t.setDaemon(true);
        t.start();
    }

    /** Synchronous check; returns true on success (state becomes S_UP_TO_DATE or S_AVAILABLE). */
    public boolean checkBlocking() {
        state = S_CHECKING;
        error = null;
        errorStage = null;
        boolean ok = runCheck();
        if (ok && state == S_AVAILABLE) noticeTimer = 10f;
        return ok;
    }

    private boolean runCheck() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.ALWAYS).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(AppInfo.LATEST_RELEASE_API))
                    .header("User-Agent", AppInfo.NAME + "/" + currentVersion)
                    .header("Accept", "application/vnd.github+json")
                    .timeout(Duration.ofSeconds(15)).GET().build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                fail("check", "HTTP " + resp.statusCode());
                return false;
            }
            Release rel = parseRelease(resp.body());
            if (rel == null) {
                fail("check", "unexpected release data");
                return false;
            }
            latest = rel;
            if (AppInfo.isNewer(rel.version, currentVersion)) state = S_AVAILABLE;
            else state = S_UP_TO_DATE;
            return true;
        } catch (Exception e) {
            fail("check", brief(e));
            return false;
        }
    }

    // =========================================================================
    // Downloading
    // =========================================================================

    public void downloadAsync() {
        int s = state;
        Release rel = latest;
        if (rel == null || (s != S_AVAILABLE && s != S_ERROR)) return;
        state = S_DOWNLOADING;
        downloaded = 0;
        error = null;
        errorStage = null;
        Thread t = new Thread(() -> runDownload(rel), "learnmagic-update-download");
        t.setDaemon(true);
        t.start();
    }

    /** Synchronous download of the asset selected by the last successful check. */
    public boolean downloadBlocking() {
        Release rel = latest;
        if (rel == null) return false;
        state = S_DOWNLOADING;
        downloaded = 0;
        error = null;
        errorStage = null;
        return runDownload(rel);
    }

    private boolean runDownload(Release rel) {
        // one silent retry: slow / flaky connections sometimes drop mid-body, the second attempt starts over
        String lastError = "download failed";
        for (int attempt = 0; attempt < 2; attempt++) {
            state = S_DOWNLOADING;
            downloaded = 0;
            if (downloadOnce(rel)) return true;
            lastError = error != null ? error : lastError;
        }
        fail("download", lastError);
        return false;
    }

    /** One download attempt with connect/read timeouts; returns true when the jar is in place. */
    private boolean downloadOnce(Release rel) {
        Path part = null;
        HttpURLConnection conn = null;
        try {
            Path dir = updateDir();
            Files.createDirectories(dir);
            Path target = dir.resolve(rel.assetName);
            part = dir.resolve(rel.assetName + ".part");
            conn = (HttpURLConnection) URI.create(rel.assetUrl).toURL().openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("User-Agent", AppInfo.NAME + "/" + currentVersion);
            int code = conn.getResponseCode();
            if (code != 200) {
                error = "HTTP " + code;
                return false;
            }
            byte[] buf = new byte[16384];
            long got = 0;
            boolean first = true;
            try (InputStream in = conn.getInputStream(); OutputStream out = Files.newOutputStream(part)) {
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (first) {
                        first = false;
                        // a jar is a zip archive: refuse an HTML error page or anything else
                        if (n < 2 || buf[0] != 'P' || buf[1] != 'K') {
                            error = "downloaded file is not a jar";
                            return false;
                        }
                    }
                    out.write(buf, 0, n);
                    got += n;
                    downloaded = got;
                }
            }
            if (got < 4096) {
                error = "downloaded file is too small";
                return false;
            }
            if (rel.assetSize > 0 && got != rel.assetSize) {
                error = "size mismatch (" + got + " != " + rel.assetSize + ")";
                return false;
            }
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
            downloadedPath = target.toAbsolutePath().toString();
            state = S_DOWNLOADED;
            return true;
        } catch (Exception e) {
            error = brief(e);
            return false;
        } finally {
            if (conn != null) conn.disconnect();
            if (part != null && state != S_DOWNLOADED) {
                try {
                    Files.deleteIfExists(part);
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** Directory for downloaded updates: the working directory (where the game/run.bat lives) or a home fallback. */
    public static Path updateDir() {
        try {
            Path dir = Paths.get(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
            if (Files.isDirectory(dir) && Files.isWritable(dir)) return dir;
        } catch (Exception ignored) {
        }
        return Paths.get(System.getProperty("user.home", "."), ".learnmagic", "updates").toAbsolutePath();
    }

    // =========================================================================
    // Applying: restart into the downloaded jar
    // =========================================================================

    /**
     * Starts the downloaded jar as a fresh process (it waits for this process to
     * exit, see "--afterUpdate") and returns true; the caller then exits the game.
     */
    public boolean restartToApply() {
        if (state != S_DOWNLOADED || downloadedPath == null) return false;
        try {
            Path jar = Paths.get(downloadedPath).toAbsolutePath();
            if (!Files.isRegularFile(jar)) {
                fail("download", "downloaded jar is missing");
                return false;
            }
            Path dir = jar.getParent();
            String javaHome = System.getProperty("java.home", "");
            List<String> candidates = new ArrayList<>();
            String exe = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "javaw.exe" : "java";
            candidates.add(Paths.get(javaHome, "bin", exe).toString());
            candidates.add(Paths.get(javaHome, "bin", "java.exe").toString());
            candidates.add(Paths.get(javaHome, "bin", "java").toString());
            String javaBin = null;
            for (String c : candidates) if (new File(c).isFile()) {
                javaBin = c;
                break;
            }
            if (javaBin == null) {
                fail("download", "java runtime not found");
                return false;
            }
            long pid = ProcessHandle.current().pid();
            ProcessBuilder pb = new ProcessBuilder(javaBin, "-jar", jar.toString(), "--afterUpdate", Long.toString(pid));
            pb.directory(dir.toFile());
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            pb.start();
            System.out.println("[LearnMagic] update: restarting into " + jar.getFileName() + " (" + javaBin + ")");
            return true;
        } catch (Exception e) {
            System.out.println("[LearnMagic] update: restart failed: " + brief(e));
            fail("download", brief(e));
            return false;
        }
    }

    /**
     * Best-effort cleanup of older downloaded jars next to the running jar
     * ("LearnMagic-*.jar" with a lower version than the running one).
     */
    public void cleanupOldJars() {
        try {
            Path self = runningJar();
            if (self == null) return;
            Path dir = self.getParent();
            String selfName = self.getFileName().toString();
            if (dir == null || !Files.isDirectory(dir)) return;
            String running = selfName.startsWith(AppInfo.ASSET_PREFIX) && selfName.endsWith(".jar")
                    ? selfName.substring(AppInfo.ASSET_PREFIX.length(), selfName.length() - 4) : AppInfo.VERSION;
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, AppInfo.ASSET_PREFIX + "*.jar")) {
                for (Path p : stream) {
                    String name = p.getFileName().toString();
                    if (name.equals(selfName)) continue;
                    String ver = name.substring(AppInfo.ASSET_PREFIX.length(), Math.max(AppInfo.ASSET_PREFIX.length(), name.length() - 4));
                    if (AppInfo.compareVersions(ver, running) < 0) {
                        try {
                            Files.deleteIfExists(p);
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    /** Deletes leftover *.jar.part files of interrupted downloads from the update directory. */
    public void cleanupStaleParts() {
        try {
            Path dir = updateDir();
            if (!Files.isDirectory(dir)) return;
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, AppInfo.ASSET_PREFIX + "*.part")) {
                for (Path p : stream) {
                    try {
                        Files.deleteIfExists(p);
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    /** Path of the jar this game was launched from, or null when running from classes (dev). */
    public static Path runningJar() {
        try {
            Path p = Paths.get(UpdateManager.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return p.toString().toLowerCase(Locale.ROOT).endsWith(".jar") ? p.toAbsolutePath() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void fail(String stage, String message) {
        errorStage = stage;
        error = message;
        state = S_ERROR;
    }

    private static String brief(Throwable e) {
        String m = e.getMessage();
        if (m == null || m.isEmpty()) return e.getClass().getSimpleName();
        return e.getClass().getSimpleName() + ": " + m;
    }
}
