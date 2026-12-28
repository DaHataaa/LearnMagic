package com.learnmagic.data;

/** One of the four elements (fire, water, earth, air). Loaded from data/elements.json. */
public final class ElementDef {
    public String id;
    public String nameKey;
    /** Main element colour, hex #rrggbb. */
    public String color;
    /** Bright highlight / glow colour. */
    public String glow;
    /** Dark outline colour for effects. */
    public String dark;
    /** Orb kind sprite prefix ("fire", "water", ...). */
    public String orb;
    /** Default status effect id applied by this element. */
    public String statusEffect;
}
