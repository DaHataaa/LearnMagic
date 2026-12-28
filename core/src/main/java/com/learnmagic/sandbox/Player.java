package com.learnmagic.sandbox;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;

/** Player combat state (position is the feet point at the bottom of the sprite). */
public final class Player {
    public final Vector2 pos = new Vector2();
    /** Aim angle in radians (0 = right). */
    public float facing;
    /** Sprite row: 0 down, 1 left, 2 right, 3 up. */
    public int facingDir;
    /** Sprite row used for the current walk animation. */
    public int animDir;

    public float hp = 100f;
    public float maxHp = 100f;
    public float mana = 100f;
    public float maxMana = 100f;
    public float manaRegen = 11f;
    public float speed = 82f;
    public float radius = 5f;
    public final StatusSet statuses = new StatusSet();

    /** Known spells/runes in sandbox order (slots 1/2 and 3/4). */
    public final Array<String> spells = new Array<>();
    public final Array<String> runes = new Array<>();
    public int activeSpell = 0;
    /** Chosen base element id (fire/water/earth/air); highlighted in the orb tray. */
    public String elementId = "fire";

    public boolean charging;
    public int chargingSpell;
    public float chargeElapsed;
    /** Full charge time of the spell being charged (already includes cast speed bonuses). */
    public float chargeFull = 0.7f;

    public float dashCooldown;
    public float dashTimer;
    public float dashDirX;
    public float dashDirY;
    public float invuln;
    public float hurtTimer;
    public float castFlash;

    public float walkTime;
    public boolean moving;
    public float knockVx;
    public float knockVy;
    public float chargeFxAccum;
    public float dashFxAccum;
    public float burnFxAccum;
    public float idleTime;

    public boolean isInvulnerable() {
        return invuln > 0f || dashTimer > 0f;
    }
}
