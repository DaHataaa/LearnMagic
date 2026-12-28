package com.learnmagic.core;

import com.badlogic.gdx.utils.JsonValue;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-logic checks for the in-game updater: versions, release parsing, asset choice and texts. */
class UpdateTest {

    @Test
    void versionComparisonIsNumericAndPrefixAgnostic() {
        assertEquals(0, AppInfo.compareVersions("1.0.0", "1.0.0"));
        assertEquals(0, AppInfo.compareVersions("v1.0.0", "1.0.0"));
        assertEquals(0, AppInfo.compareVersions("1.2", "1.2.0"));
        assertEquals(0, AppInfo.compareVersions("1.0.0-beta", "1.0.0"));
        assertTrue(AppInfo.compareVersions("1.0.1", "1.0.0") > 0);
        assertTrue(AppInfo.compareVersions("1.0.0", "0.9.9") > 0);
        assertTrue(AppInfo.compareVersions("1.10.0", "1.9.0") > 0, "10 is newer than 9, not a string compare");
        assertTrue(AppInfo.compareVersions("2", "1.9.9") > 0);
        assertTrue(AppInfo.compareVersions("0.9.9", "1.0.0") < 0);
        assertTrue(AppInfo.compareVersions("1.2.3", "1.2.10") < 0);
        assertTrue(AppInfo.compareVersions("", "1.0.0") < 0);
        assertEquals("1.2.3", AppInfo.cleanVersion("v1.2.3"));
        assertEquals("1.2.3", AppInfo.cleanVersion(" V1.2.3 "));
        assertEquals("", AppInfo.cleanVersion(null));
    }

    @Test
    void isNewerOnlyAcceptsStrictlyNewerReleases() {
        assertTrue(AppInfo.isNewer("v1.0.1", "1.0.0"));
        assertTrue(AppInfo.isNewer("1.1.0", "1.0.0"));
        assertFalse(AppInfo.isNewer("1.0.0", "1.0.0"));
        assertFalse(AppInfo.isNewer("v1.0.0", "1.0.0"));
        assertFalse(AppInfo.isNewer("0.9.0", "1.0.0"));
        assertFalse(AppInfo.isNewer(null, "1.0.0"));
        assertFalse(AppInfo.isNewer("", "1.0.0"));
    }

    @Test
    void releaseJsonIsParsedAndUpdaterAssetIsPicked() {
        String json = "{\n"
                + "  \"tag_name\": \"v1.2.0\",\n"
                + "  \"name\": \"Learn Magic 1.2.0\",\n"
                + "  \"body\": \"## Changes\\n- **Rune** tree fixes\\n\",\n"
                + "  \"assets\": [\n"
                + "    {\"name\": \"LearnMagic-1.2.0-win.zip\", \"browser_download_url\": \"https://example.test/win.zip\", \"size\": 20000000},\n"
                + "    {\"name\": \"LearnMagic-1.2.0.jar\", \"browser_download_url\": \"https://example.test/LearnMagic-1.2.0.jar\", \"size\": 19457114},\n"
                + "    {\"name\": \"SHA256SUMS.txt\", \"browser_download_url\": \"https://example.test/SHA256SUMS.txt\", \"size\": 90}\n"
                + "  ]\n"
                + "}";
        UpdateManager.Release rel = UpdateManager.parseRelease(json);
        assertNotNull(rel);
        assertEquals("v1.2.0", rel.tag);
        assertEquals("1.2.0", rel.version);
        assertEquals("Learn Magic 1.2.0", rel.name);
        assertTrue(rel.notes.contains("Rune"));
        assertEquals("LearnMagic-1.2.0.jar", rel.assetName);
        assertEquals("https://example.test/LearnMagic-1.2.0.jar", rel.assetUrl);
        assertEquals(19457114L, rel.assetSize);
        assertTrue(AppInfo.isNewer(rel.version, "1.0.0"));

        // broken / empty payloads never produce a release
        assertNull(UpdateManager.parseRelease(null));
        assertNull(UpdateManager.parseRelease(""));
        assertNull(UpdateManager.parseRelease("not json"));
        assertNull(UpdateManager.parseRelease("[]"));
        assertNull(UpdateManager.parseRelease("{\"tag_name\": \"v1.0.0\"}"), "no assets -> not updatable");
        assertNull(UpdateManager.parseRelease("{\"assets\": [{\"name\": \"LearnMagic-1.0.0.jar\", \"browser_download_url\": \"u\"}]}"), "no tag");
        assertNull(UpdateManager.parseRelease("{\"tag_name\": \"v1.0.0\", \"assets\": [{\"name\": \"notes.txt\", \"browser_download_url\": \"u\"}]}"), "no jar asset");
    }

    @Test
    void assetPickerPrefersTheExactVersionJar() {
        List<UpdateManager.Asset> assets = Arrays.asList(
                new UpdateManager.Asset("LearnMagic-1.2.0-win.zip", "https://x/win.zip", 1),
                new UpdateManager.Asset("LearnMagic-1.1.9.jar", "https://x/old.jar", 2),
                new UpdateManager.Asset("LearnMagic-1.2.0.jar", "https://x/new.jar", 3),
                new UpdateManager.Asset("other.jar", "https://x/other.jar", 4));
        UpdateManager.Asset pick = UpdateManager.pickAsset(assets, "1.2.0");
        assertNotNull(pick);
        assertEquals("LearnMagic-1.2.0.jar", pick.name);
        // no exact match: any LearnMagic-*.jar
        List<UpdateManager.Asset> noExact = Arrays.asList(
                new UpdateManager.Asset("other.jar", "https://x/other.jar", 4),
                new UpdateManager.Asset("LearnMagic-9.9.9.jar", "https://x/fallback.jar", 5));
        assertEquals("LearnMagic-9.9.9.jar", UpdateManager.pickAsset(noExact, "1.2.0").name);
        // last resort: any jar
        List<UpdateManager.Asset> anyJar = Arrays.asList(
                new UpdateManager.Asset("readme.txt", "https://x/r", 1),
                new UpdateManager.Asset("bundle.jar", "https://x/bundle.jar", 2));
        assertEquals("bundle.jar", UpdateManager.pickAsset(anyJar, "1.2.0").name);
        // an asset without a download url is never picked
        List<UpdateManager.Asset> noUrl = Arrays.asList(
                new UpdateManager.Asset("LearnMagic-1.2.0.jar", "", 3));
        assertNull(UpdateManager.pickAsset(noUrl, "1.2.0"));
        assertNull(UpdateManager.pickAsset(new ArrayList<>(), "1.2.0"));
        assertNull(UpdateManager.pickAsset(null, "1.2.0"));
    }

    @Test
    void releaseNotesAreCleanedForDisplay() {
        String cleaned = UpdateOverlay.cleanNotes("## Learn Magic 1.2.0\n\n- **Rune** tree fixes\n`code` stays\n");
        assertEquals("Learn Magic 1.2.0\n- Rune tree fixes\ncode stays", cleaned);
        assertEquals("", UpdateOverlay.cleanNotes(null));
        assertEquals("", UpdateOverlay.cleanNotes("#\n\n"));
    }

    @Test
    void appInfoPointsAtTheRepositoryFeed() {
        assertTrue(AppInfo.LATEST_RELEASE_API.startsWith("https://api.github.com/repos/" + AppInfo.REPO + "/releases/latest"));
        assertTrue(AppInfo.RELEASES_PAGE.contains(AppInfo.REPO));
        assertTrue(AppInfo.VERSION.matches("\\d+\\.\\d+\\.\\d+"), "VERSION must be a plain x.y.z version");
        assertTrue(AppInfo.ASSET_PREFIX.startsWith("LearnMagic-"));
        UpdateManager u = new UpdateManager("0.9.0");
        assertEquals(UpdateManager.S_IDLE, u.state);
        assertFalse(u.hasUpdate());
        assertNull(u.availableBadge());
        assertFalse(u.restartToApply(), "nothing downloaded yet -> cannot restart");
    }

    @Test
    void updateTextsExistInBothLanguages() {
        String[] fixed = {
                "pause.updates", "update.title", "update.installed", "update.checking", "update.wait", "update.upToDate",
                "update.hintLatest", "update.available", "update.notes", "update.noNotes", "update.asset",
                "update.downloading", "update.downloaded", "update.savedTo", "update.hintDownloaded", "update.errorCheck",
                "update.errorDownload", "update.hintCheck", "update.repo", "update.unit.mb", "update.btn.check",
                "update.btn.checking", "update.btn.download", "update.btn.downloading", "update.btn.restart",
                "update.btn.retry", "update.btn.recheck", "update.btn.close", "update.btn.later", "update.banner"
        };
        for (String lang : new String[]{"ru", "en"}) {
            JsonValue root = readJson("/i18n/" + lang + ".json");
            ArrayList<String> missing = new ArrayList<>();
            for (String k : fixed) {
                JsonValue v = root.get(k);
                if (v == null || v.asString().trim().isEmpty()) missing.add(k);
            }
            assertTrue(missing.isEmpty(), "missing/empty update keys in " + lang + ": " + missing);
            for (String k : new String[]{"update.installed", "update.available", "update.downloading", "update.asset",
                    "update.savedTo", "update.banner"}) {
                assertTrue(root.get(k).asString().contains("{0}"), k + " must contain {0} in " + lang);
            }
        }
    }

    private static JsonValue readJson(String resource) {
        try (java.io.InputStream in = UpdateTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            try (java.util.Scanner sc = new java.util.Scanner(in, java.nio.charset.StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return new com.badlogic.gdx.utils.JsonReader().parse(sc.hasNext() ? sc.next() : "");
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
