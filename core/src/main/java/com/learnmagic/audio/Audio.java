package com.learnmagic.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Disposable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Placeholder sound playback. Every SFX is optional: drop a WAV with the same
 * name into assets/sounds to replace the generated placeholder. The event
 * names below are the stable contract for the real sound design pass.
 */
public final class Audio implements Disposable {
    /** All sound names the game may ask for. Missing files are simply silent. */
    public static final String[] NAMES = {
            "cast_quick", "cast_charged", "charge_up", "explosion",
            "hit_enemy", "enemy_die", "player_hurt", "dash",
            "rune_draw", "rune_success", "rune_fail",
            "orb_pickup", "orb_power", "ui_switch", "death", "respawn", "burn",
            "ambience_clearing"
    };

    private final Map<String, Sound> sounds = new LinkedHashMap<>();
    private long ambienceId = -1L;
    private float master = 0.8f;

    private static final String[] EXTENSIONS = {".wav", ".ogg", ".mp3"};

    public Audio() {
        for (String name : NAMES) {
            for (String ext : EXTENSIONS) {
                try {
                    FileHandle f = Gdx.files.internal("sounds/" + name + ext);
                    if (f.exists()) {
                        sounds.put(name, Gdx.audio.newSound(f));
                        break;
                    }
                } catch (Exception e) {
                    Gdx.app.log("Audio", "Could not load sound " + name + ext + ": " + e.getMessage());
                }
            }
        }
    }

    public void setMaster(float master) {
        this.master = master;
    }

    public void play(String name) {
        play(name, 1f, 1f);
    }

    public void play(String name, float volume, float pitch) {
        Sound s = sounds.get(name);
        if (s == null) return;
        try {
            s.play(volume * master, pitch, 0f);
        } catch (Exception ignored) {
            // Audio device may be unavailable (e.g. CI); gameplay must not care.
        }
    }

    public void startAmbience() {
        Sound s = sounds.get("ambience_clearing");
        if (s == null) return;
        try {
            if (ambienceId >= 0L) s.stop(ambienceId);
            ambienceId = s.loop(0.32f * master);
        } catch (Exception ignored) {
        }
    }

    public void stopAmbience() {
        Sound s = sounds.get("ambience_clearing");
        if (s == null || ambienceId < 0L) return;
        try {
            s.stop(ambienceId);
        } catch (Exception ignored) {
        }
        ambienceId = -1L;
    }

    @Override
    public void dispose() {
        for (Sound s : sounds.values()) {
            try {
                s.dispose();
            } catch (Exception ignored) {
            }
        }
        sounds.clear();
    }
}
