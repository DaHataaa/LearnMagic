package com.learnmagic.data;

/** A learnable spell. Loaded from data/spells.json. */
public final class SpellDef {
    public String id;
    public String element;
    public String weapon;
    /** "normal" or "dark". */
    public String kind;
    public String nameKey;
    public String descKey;
    /** "projectile" or "blast". */
    public String archetype;
    public String fx;
    public SpellStage quick;
    public SpellStage charged;
}
