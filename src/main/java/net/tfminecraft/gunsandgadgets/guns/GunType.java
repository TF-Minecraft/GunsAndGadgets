package net.tfminecraft.gunsandgadgets.guns;

import java.util.Locale;

import net.tfminecraft.gunsandgadgets.util.Texts;

public enum GunType {
    RIFLE,
    PISTOL,
    SHOTGUN,
    LAUNCHER;

    /** "Rifle", as the menus show it. */
    public String getDisplayName() {
        return Texts.word("gun-types." + name().toLowerCase(Locale.ROOT));
    }
}
