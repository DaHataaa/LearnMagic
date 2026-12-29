package com.learnmagic.data;

import com.badlogic.gdx.Gdx;
import com.google.gson.Gson;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * All content definitions loaded from JSON. The game code only talks to
 * definitions through this object, so new spells/enemies/runes can be added by
 * editing data files (no code changes for existing archetypes).
 */
public final class GameData {
    public final List<ElementDef> elements = new ArrayList<>();
    public final List<EffectDef> effects = new ArrayList<>();
    public final List<SpellDef> spells = new ArrayList<>();
    public final List<RuneDef> runes = new ArrayList<>();
    public final List<EnemyDef> enemies = new ArrayList<>();

    private final Map<String, ElementDef> elementsById = new LinkedHashMap<>();
    private final Map<String, EffectDef> effectsById = new LinkedHashMap<>();
    private final Map<String, SpellDef> spellsById = new LinkedHashMap<>();
    private final Map<String, RuneDef> runesById = new LinkedHashMap<>();
    private final Map<String, EnemyDef> enemiesById = new LinkedHashMap<>();

    private GameData() {
    }

    public static GameData load() {
        return parse(name -> new InputStreamReader(Gdx.files.internal("data/" + name).read(), StandardCharsets.UTF_8));
    }

    public static GameData loadFromClasspath() {
        return parse(name -> {
            InputStream in = GameData.class.getResourceAsStream("/data/" + name);
            if (in == null) {
                throw new IllegalArgumentException("Missing data resource /data/" + name);
            }
            return new InputStreamReader(in, StandardCharsets.UTF_8);
        });
    }

    /** Reads all data files through {@code opener}; exposed for tests and tooling. */
    public static GameData parse(Function<String, Reader> opener) {
        Gson gson = new Gson();
        GameData d = new GameData();
        d.elements.addAll(read(opener, gson, "elements.json", ElementsFile.class).elements);
        d.effects.addAll(read(opener, gson, "effects.json", EffectsFile.class).effects);
        d.spells.addAll(read(opener, gson, "spells.json", SpellsFile.class).spells);
        d.runes.addAll(read(opener, gson, "runes.json", RunesFile.class).runes);
        d.enemies.addAll(read(opener, gson, "enemies.json", EnemiesFile.class).enemies);

        for (ElementDef e : d.elements) d.elementsById.put(e.id, e);
        for (EffectDef e : d.effects) d.effectsById.put(e.id, e);
        for (SpellDef s : d.spells) d.spellsById.put(s.id, s);
        for (RuneDef r : d.runes) d.runesById.put(r.id, r);
        for (EnemyDef e : d.enemies) d.enemiesById.put(e.id, e);
        return d;
    }

    private static <T> T read(Function<String, Reader> opener, Gson gson, String file, Class<T> type) {
        try (Reader r = opener.apply(file)) {
            T parsed = gson.fromJson(r, type);
            if (parsed == null) throw new IllegalStateException("Empty data file: " + file);
            return parsed;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + file, e);
        }
    }

    public ElementDef element(String id) {
        ElementDef d = elementsById.get(id);
        if (d == null) throw new IllegalArgumentException("Unknown element: " + id);
        return d;
    }

    /**
     * Visual stand-in for dark magic: darkness is not one of the four orb elements and is
     * never counted in the orb tray or the orb prices, it only colours dark spells and runes.
     */
    public static final ElementDef DARK_VISUAL = darkVisual();

    private static ElementDef darkVisual() {
        ElementDef e = new ElementDef();
        e.id = "dark";
        e.nameKey = "element.dark";
        e.color = "#a03cd0";
        e.glow = "#ff5a8a";
        e.dark = "#2a1238";
        e.orb = "dark";
        e.statusEffect = "burn";
        return e;
    }

    /** Element definition used for colours of spells / runes: the four orb elements or dark. */
    public ElementDef visual(String id) {
        if ("dark".equals(id)) return DARK_VISUAL;
        return element(id);
    }

    public EffectDef effect(String id) {
        if (id == null || id.isEmpty()) return null;
        EffectDef d = effectsById.get(id);
        if (d == null) throw new IllegalArgumentException("Unknown effect: " + id);
        return d;
    }

    public SpellDef spell(String id) {
        SpellDef d = spellsById.get(id);
        if (d == null) throw new IllegalArgumentException("Unknown spell: " + id);
        return d;
    }

    public RuneDef rune(String id) {
        RuneDef d = runesById.get(id);
        if (d == null) throw new IllegalArgumentException("Unknown rune: " + id);
        return d;
    }

    public EnemyDef enemy(String id) {
        EnemyDef d = enemiesById.get(id);
        if (d == null) throw new IllegalArgumentException("Unknown enemy: " + id);
        return d;
    }

    private static final class ElementsFile {
        List<ElementDef> elements;
    }

    private static final class EffectsFile {
        List<EffectDef> effects;
    }

    private static final class SpellsFile {
        List<SpellDef> spells;
    }

    private static final class RunesFile {
        List<RuneDef> runes;
    }

    private static final class EnemiesFile {
        List<EnemyDef> enemies;
    }
}
