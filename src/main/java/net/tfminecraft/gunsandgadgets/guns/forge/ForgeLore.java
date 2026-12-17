package net.tfminecraft.gunsandgadgets.guns.forge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.tfminecraft.gunsandgadgets.guns.parts.GunPart;
import net.tfminecraft.gunsandgadgets.guns.stats.Stats;
import net.tfminecraft.gunsandgadgets.util.Texts;

/**
 * What a forged part always is, whatever gun it goes on: the shots it holds, its pellet cone, the
 * shot it loads and whether it is silent. How much it changes a gun is not written here: the
 * gunsmith compares the gun with and without it ({@link net.tfminecraft.gunsandgadgets.guns.stats.GunSheet}).
 */
public final class ForgeLore {

    private ForgeLore() {}

    public static List<String> facts(GunPart part) {
        List<String> lines = new ArrayList<>();
        Map<Stats, Double> fixed = part.getFixedStats();
        Double capacity = fixed.get(Stats.CAPACITY);
        if (capacity != null && capacity > 1) {
            lines.add(Texts.line("parts.holds", "shots", Math.round(capacity)));
        }
        Double cone = fixed.get(Stats.SPREAD);
        if (cone != null && cone > 0) {
            lines.add(Texts.line("parts.pellet-spread", "width", coneWord(cone)));
        }
        if (part.getAmmoFilter() != null) {
            lines.add(Texts.line(part.getAmmoFilter() == GunPart.AmmoFilter.POWERED
                    ? "parts.loads-powered" : "parts.loads-plain"));
        }
        if (part.hasOption(GunPart.PartOption.SMOKELESS)) {
            lines.add(Texts.line("parts.silent"));
        }
        return lines;
    }

    static String coneWord(double degrees) {
        if (degrees >= 18) return Texts.word("parts.spread-wide");
        if (degrees >= 10) return Texts.word("parts.spread-medium");
        return Texts.word("parts.spread-tight");
    }
}
