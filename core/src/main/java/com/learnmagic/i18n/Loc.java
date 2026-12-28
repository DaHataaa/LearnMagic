package com.learnmagic.i18n;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tiny localization layer. Strings live in assets/i18n/{lang}.json as a flat
 * key -> value map. Russian and English are both shipped from the start.
 */
public final class Loc {
    private final Map<String, Map<String, String>> sheets = new LinkedHashMap<>();
    private String lang = "ru";

    public Loc() {
        load("ru");
        load("en");
    }

    private void load(String code) {
        FileHandle file = Gdx.files.internal("i18n/" + code + ".json");
        JsonValue root = new JsonReader().parse(file);
        Map<String, String> map = new LinkedHashMap<>();
        for (JsonValue child = root.child; child != null; child = child.next) {
            map.put(child.name, child.asString());
        }
        sheets.put(code, map);
    }

    public String lang() {
        return lang;
    }

    public void setLang(String code) {
        if (sheets.containsKey(code)) {
            lang = code;
        }
    }

    public void toggle() {
        lang = "ru".equals(lang) ? "en" : "ru";
    }

    public boolean hasLang(String code) {
        return sheets.containsKey(code);
    }

    /** Translated string or the key itself when missing. */
    public String t(String key) {
        if (key == null) return "";
        Map<String, String> map = sheets.get(lang);
        String s = map == null ? null : map.get(key);
        if (s == null) {
            Map<String, String> fallback = sheets.get("en");
            s = fallback == null ? null : fallback.get(key);
        }
        return s != null ? s : key;
    }

    /** Translation with {0}, {1}, ... placeholders. */
    public String f(String key, Object... args) {
        String s = t(key);
        for (int i = 0; i < args.length; i++) {
            s = s.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return s;
    }
}
