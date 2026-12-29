package com.learnmagic.core;

import com.badlogic.gdx.utils.JsonValue;
import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Main menu settings: defaults, normalization, the volume steps, the language fallback,
 * the JSON round-trip and the menu / settings texts in both languages.
 */
class SettingsTest {

    @Test
    void defaultsAreSaneAndLanguageIsNotChosenYet() {
        Settings s = new Settings();
        assertEquals("", s.lang);
        assertFalse(s.hasLanguage(), "by default the stored language does not override the game default");
        assertEquals("ru", s.languageCode(), "the game default language is Russian");
        assertEquals(Settings.DEFAULT_VOLUME, s.volume, 1e-6f);
        assertEquals(0.75f, s.volume, 1e-6f);
        assertTrue(s.shake, "screen shake is on by default");
        assertFalse(s.fullscreen, "windowed by default");
        assertEquals(3, s.volumeStep());
    }

    @Test
    void normalizeClampsAndSnapsBrokenValues() {
        Settings s = new Settings();
        s.lang = "de";
        s.volume = 0.9f;
        s.normalize();
        assertEquals("", s.lang, "unknown languages fall back to the default");
        assertEquals(1f, s.volume, 1e-6f, "0.9 snaps to the nearest step (100%)");
        s.volume = -5f;
        s.normalize();
        assertEquals(0f, s.volume, 1e-6f);
        s.volume = 0.3f;
        s.normalize();
        assertEquals(0.25f, s.volume, 1e-6f);
        s.volume = 0.62f;
        s.normalize();
        assertEquals(0.5f, s.volume, 1e-6f, "0.62 is nearer to 50% than to 75%");
        s.volume = Float.NaN;
        s.normalize();
        assertEquals(Settings.DEFAULT_VOLUME, s.volume, 1e-6f);
        s.lang = null;
        s.normalize();
        assertEquals("", s.lang);
        s.lang = "en";
        s.normalize();
        assertTrue(s.hasLanguage());
        assertEquals("en", s.languageCode());
    }

    @Test
    void volumeStepsCycleAndWrap() {
        Settings s = new Settings();
        assertEquals(5, Settings.VOLUME_STEPS.length);
        s.setVolumeStep(0);
        assertEquals(0f, s.volume, 1e-6f);
        assertEquals(0, s.volumeStep());
        assertEquals(0.25f, s.setVolumeStep(1), 1e-6f);
        assertEquals(0.5f, s.setVolumeStep(2), 1e-6f);
        assertEquals(0.75f, s.setVolumeStep(3), 1e-6f);
        assertEquals(1f, s.setVolumeStep(4), 1e-6f);
        // one step further wraps to the quietest, one step back wraps to the loudest
        assertEquals(0f, s.setVolumeStep(5), 1e-6f);
        assertEquals(1f, s.setVolumeStep(-1), 1e-6f);
        assertEquals(1f, s.setVolumeStep(9), 1e-6f);
        assertEquals(0.75f, s.setVolumeStep(-2), 1e-6f);
        float prev = s.volume;
        for (int i = 0; i < 20; i++) {
            float v = s.setVolumeStep(s.volumeStep() + 1);
            assertTrue(v >= 0f && v <= 1f);
            assertTrue(v != prev, "every step changes the volume");
            prev = v;
        }
    }

    @Test
    void settingsSurviveAJsonRoundTrip() {
        Settings a = new Settings();
        a.lang = "en";
        a.volume = 0.5f;
        a.shake = false;
        a.fullscreen = true;
        String json = new Gson().toJson(a);
        Settings b = new Gson().fromJson(json, Settings.class);
        assertNotNull(b);
        assertEquals("en", b.lang);
        assertEquals(0.5f, b.volume, 1e-6f);
        assertFalse(b.shake);
        assertTrue(b.fullscreen);
        b.normalize();
        assertEquals(2, b.volumeStep());
        // a partial/old settings file gets the defaults for the missing fields
        Settings c = new Gson().fromJson("{\"volume\":0.25}", Settings.class);
        assertNotNull(c);
        c.normalize();
        assertEquals("", c.lang);
        assertEquals(0.25f, c.volume, 1e-6f);
        assertTrue(c.shake);
        assertFalse(c.fullscreen);
    }

    @Test
    void savedLanguageIsUsedOnTheNextLaunchUnlessTheDevFlagOverridesIt() {
        // no --lang flag, nothing saved: the game default is Russian
        assertEquals("ru", LearnMagicGame.initialLanguage(null, new Settings()));
        // a language saved in the settings menu (or picked with F1) survives the restart
        Settings en = new Settings();
        en.lang = "en";
        assertEquals("en", LearnMagicGame.initialLanguage(null, en));
        Settings ru = new Settings();
        ru.lang = "ru";
        assertEquals("ru", LearnMagicGame.initialLanguage(null, ru));
        // the dev flag --lang overrides the saved setting; an unknown flag value is ignored
        assertEquals("ru", LearnMagicGame.initialLanguage("ru", en));
        assertEquals("en", LearnMagicGame.initialLanguage("en", ru));
        assertEquals("en", LearnMagicGame.initialLanguage("de", en));
        assertEquals("ru", LearnMagicGame.initialLanguage("de", new Settings()));
        // broken / missing settings never break the start
        assertEquals("ru", LearnMagicGame.initialLanguage(null, null));
    }

    @Test
    void menuSettingsAndPauseTextsExistInBothLanguages() {
        String[] fixed = {
                "menu.tagline", "menu.continue", "menu.new", "menu.settings", "menu.updates", "menu.quit",
                "menu.noSave", "menu.save.caption", "menu.save.noElement",
                "menu.hint", "menu.settingsHint", "menu.confirmHint", "menu.confirm.new", "menu.cancel", "menu.confirm.start",
                "settings.title", "settings.lang", "settings.lang.ru", "settings.lang.en", "settings.volume",
                "settings.shake", "settings.fullscreen", "settings.on", "settings.off", "pause.menu"
        };
        // every scene a save can point at has a caption in the menu
        String[] scenes = {"town", "clearing", "clearing_dark", "int_shop", "int_forge", "int_library", "int_school", "int_training"};
        for (String lang : new String[]{"ru", "en"}) {
            JsonValue root = readJson("/i18n/" + lang + ".json");
            StringBuilder missing = new StringBuilder();
            for (String k : fixed) {
                JsonValue v = root.get(k);
                if (v == null || v.asString().trim().isEmpty()) missing.append(k).append(' ');
            }
            for (String sc : scenes) {
                JsonValue v = root.get("menu.scene." + sc);
                if (v == null || v.asString().trim().isEmpty()) missing.append("menu.scene.").append(sc).append(' ');
            }
            for (String el : new String[]{"fire", "water", "earth", "air"}) {
                JsonValue v = root.get("element." + el);
                if (v == null || v.asString().trim().isEmpty()) missing.append("element.").append(el).append(' ');
            }
            assertEquals("", missing.toString(), "missing texts in " + lang);
            String caption = root.get("menu.save.caption").asString();
            assertTrue(caption.contains("{0}") && caption.contains("{1}"), "menu.save.caption needs {0} (element) and {1} (scene)");
            // the pause panel has a line for returning to the main menu, with the M key
            assertTrue(root.get("pause.menu").asString().contains("M"), "pause.menu should mention the M key");
        }
    }

    private static JsonValue readJson(String resource) {
        try (java.io.InputStream in = SettingsTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            try (java.util.Scanner sc = new java.util.Scanner(in, java.nio.charset.StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
                return new com.badlogic.gdx.utils.JsonReader().parse(sc.hasNext() ? sc.next() : "");
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }
}
