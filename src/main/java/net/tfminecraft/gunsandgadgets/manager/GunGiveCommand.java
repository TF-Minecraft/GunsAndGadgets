package net.tfminecraft.gunsandgadgets.manager;

import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import net.tfminecraft.gunsandgadgets.cache.Cache;
import net.tfminecraft.gunsandgadgets.guns.GunType;
import net.tfminecraft.gunsandgadgets.guns.data.GunCraftInputs;
import net.tfminecraft.gunsandgadgets.guns.parts.GunPart;
import net.tfminecraft.gunsandgadgets.loader.PartLoader;
import net.tfminecraft.gunsandgadgets.manager.inventory.InventoryManager;
import net.tfminecraft.gunsandgadgets.util.Texts;
import net.tfminecraft.tlibs.feedback.SharedText;
import net.tfminecraft.tlibs.feedback.MessageType;

/** Staff spawning retains normal assembly validation, skins and provenance. */
public final class GunGiveCommand {
    private GunGiveCommand() {}

    static boolean allowed(CommandSender sender) {
        return !Cache.givePermission.isBlank() && sender.hasPermission(Cache.givePermission);
    }

    static boolean execute(CommandSender sender, String[] args) {
        if (!allowed(sender)) {
            Texts.shared(sender, SharedText.NO_PERMISSION);
            return true;
        }
        if (args.length < 4) {
            Texts.send(sender, MessageType.USAGE, "command.give-usage");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            Texts.shared(sender, SharedText.UNKNOWN_PLAYER, "name", args[1]);
            return true;
        }
        GunType type;
        try {
            type = GunType.valueOf(args[2].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            Texts.send(sender, MessageType.ERROR, "command.unknown-type");
            return true;
        }
        Map<String, GunPart> parts = new LinkedHashMap<>();
        for (int i = 3; i < args.length; i++) {
            GunPart part = PartLoader.getByString(args[i]);
            if (part == null || !part.isEnabledForCrafting() || !part.getGunTypes().contains(type)) {
                Texts.send(sender, MessageType.ERROR, "command.unknown-part", "part", args[i]);
                return true;
            }
            if (parts.putIfAbsent(part.getPartType().getId().toLowerCase(Locale.ROOT), part) != null) {
                Texts.send(sender, MessageType.ERROR, "command.one-per-category");
                return true;
            }
        }
        List<String> required = Cache.requiredParts.getOrDefault(type, List.of());
        Set<String> categories = new HashSet<>();
        required.forEach(s -> categories.add(s.toLowerCase(Locale.ROOT)));
        if (!parts.keySet().equals(categories)) {
            Texts.send(sender, MessageType.ERROR, "command.categories", "categories", String.join(", ", required));
            return true;
        }
        InventoryManager builder = new InventoryManager();
        if (builder.hasClassConflict(target, parts.values())) {
            Texts.send(sender, MessageType.ERROR, "command.class-conflict");
            return true;
        }
        if (Arrays.stream(target.getInventory().getStorageContents()).noneMatch(slot -> slot == null || slot.getType().isAir())) {
            Texts.send(sender, MessageType.ERROR, "command.inventory-full");
            return true;
        }
        ItemStack item = builder.createOutputItem(type, parts.values(), false);
        if (item == null || item.getType().isAir() || item.getType() == Material.BARRIER) {
            Texts.send(sender, MessageType.ERROR, "command.build-failed");
            return true;
        }
        GunCraftInputs.applyTo(item, Map.of());
        target.getInventory().addItem(item);
        Texts.send(sender, MessageType.STAFF, "command.gave", "type", type.getDisplayName(), "player", target.getName());
        return true;
    }

    static List<String> complete(CommandSender sender, String[] args) {
        if (!allowed(sender)) return List.of();
        List<String> options = new ArrayList<>();
        if (args.length == 2) Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
        else if (args.length == 3) Arrays.stream(GunType.values()).forEach(t -> options.add(t.name().toLowerCase(Locale.ROOT)));
        else if (args.length >= 4) {
            GunType type;
            try {
                type = GunType.valueOf(args[2].toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return List.of();
            }
            Set<String> missing = new HashSet<>();
            Cache.requiredParts.getOrDefault(type, List.of())
                    .forEach(category -> missing.add(category.toLowerCase(Locale.ROOT)));
            for (int i = 3; i < args.length - 1; i++) {
                GunPart part = PartLoader.getByString(args[i]);
                if (part == null || !part.isEnabledForCrafting() || !part.getGunTypes().contains(type)
                        || part.getPartType() == null
                        || !missing.remove(part.getPartType().getId().toLowerCase(Locale.ROOT))) {
                    return List.of();
                }
            }
            PartLoader.get().forEach((id, part) -> {
                if (part.isEnabledForCrafting() && part.getGunTypes().contains(type) && part.getPartType() != null
                        && missing.contains(part.getPartType().getId().toLowerCase(Locale.ROOT))) {
                    options.add(id);
                }
            });
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).sorted().toList();
    }
}
