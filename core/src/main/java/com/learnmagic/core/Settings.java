package com.learnmagic.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/**
 * Player preferences, saved separately from the run ({@code %USERPROFILE%/.learnmagic/settings.json})
 * so they survive new games: language, master volume, screen shake and fullscreen.
 * Missing or broken files fall back to the defaults; values are normalized on load.
 */
public final class Settings {
    private static final String PATH = ".learnmagic/settings.json";
    /** Volume steps cycled by the settings row: off, quiet, medium, loud, max. */
    public static final float[] VOLUME_STEPS = {0f, 0.25f, 0.5f, 0.75f, 1f};
    public static final float DEFAULT_VOLUME = 0.75f;

    /** "ru" or "en"; empty means "not chosen yet" (the game's default language is used). */
    public String lang = "";
    /** Master volume 0..1, snapped to {@link #VOLUME_STEPS}. */
    public float volume = DEFAULT_VOLUME;
    /** Screen shake on explosions and heavy hits. */
    public boolean shake = true;
    /** Start the game in fullscreen. */
    public boolean fullscreen = false;

    public static Settings loadOrNew() {
        Settings s = null;
        try {
            FileHandle fh = Gdx.files.external(PATH);
            if (fh.exists()) s = new Gson().fromJson(fh.readString("UTF-8"), Settings.class);
        } catch (Exception e) {
            Gdx.app.log("Settings", "Ignoring unreadable settings: " + e.getMessage());
        }
        if (s == null) s = new Settings();
        s.normalize();
        return s;
    }

    public void save() {
        try {
            FileHandle fh = Gdx.files.external(PATH);
            fh.parent().mkdirs();
            fh.writeString(new GsonBuilder().setPrettyPrinting().create().toJson(this), false, "UTF-8");
        } catch (Exception e) {
            Gdx.app.log("Settings", "Save failed: " + e.getMessage());
        }
    }

    /** Clamps and snaps the values to what the settings menu can show. */
    public void normalize() {
        if (lang == null) lang = "";
        if (!"ru".equals(lang) && !"en".equals(lang)) lang = "";
        if (Float.isNaN(volume)) volume = DEFAULT_VOLUME;
        volume = VOLUME_STEPS[nearestStep(volume)];
    }

    /** Index of the current volume in {@link #VOLUME_STEPS}. */
    public int volumeStep() {
        return nearestStep(volume);
    }

    private static int nearestStep(float v) {
        if (v <= 0f) return 0;
        int best = 0;
        float bestDiff = Float.MAX_VALUE;
        for (int i = 0; i < VOLUME_STEPS.length; i++) {
            float d = Math.abs(VOLUME_STEPS[i] - v);
            if (d < bestDiff) {
                bestDiff = d;
                best = i;
            }
        }
        return best;
    }

    /** Selects the volume step (wraps around) and returns the new volume. */
    public float setVolumeStep(int step) {
        int n = VOLUME_STEPS.length;
        int idx = ((step % n) + n) % n;
        volume = VOLUME_STEPS[idx];
        return volume;
    }

    /** Language code to apply: "ru" or "en" (defaults to "ru" when nothing is stored). */
    public String languageCode() {
        return "en".equals(lang) ? "en" : "ru";
    }

    /** True when the stored language should override the default. */
    public boolean hasLanguage() {
        return "ru".equals(lang) || "en".equals(lang);
    }
}
