package net.tfminecraft.gunsandgadgets.util;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.PluginMessages;
import net.tfminecraft.tlibs.feedback.SharedText;

/**
 * The plugin's wording, from {@code messages.yml}. Until {@link #load} it is the copy in the jar.
 *
 * <p>Placeholders are passed as name and value in turn. A {@link Component} value keeps its colours, anything
 * else is inserted as plain text.
 */
public final class Texts {
    private static volatile PluginMessages messages = PluginMessages.bundled(Texts.class);

    private Texts() {}

    public static void load(Plugin plugin) {
        messages = PluginMessages.load(plugin);
    }

    /** Reads the file again, keeping the old texts if it is broken. */
    public static void reload() {
        messages.reload();
    }

    /** Whether the server's file is broken or holds texts that cannot be used; the log lists them. */
    public static boolean hasProblems() {
        return !messages.problems().isEmpty();
    }

    public static void send(CommandSender to, MessageType type, String key, Object... values) {
        get(type, key, values).send(to);
    }

    /**
     * What the gun in hand is doing, above the hotbar. Refusals go here too rather than as {@code denied},
     * which drops a quick repeat: here every click answers again.
     */
    public static void aboveHotbar(CommandSender to, String key, Object... values) {
        send(to, MessageType.PROGRESS, key, values);
    }

    /** Wording every plugin shares, without the sound it plays for errors: these commands are silent. */
    public static void shared(CommandSender to, SharedText text, Object... values) {
        to.sendMessage(messages.shared(text, args(values)).component()); // style-ok: the shared text without its sound
    }

    /** A name or lore line of a menu item, with section codes. */
    public static String line(String key, Object... values) {
        return get(MessageType.INFO, key, values).legacy();
    }

    /** Only the characters, for a word inside another text. */
    public static String word(String key, Object... values) {
        return get(MessageType.INFO, key, values).plain();
    }

    /** A menu title, in the colours for a light background. */
    public static Component title(String key, Object... values) {
        return get(MessageType.INFO, key, values).onLightBackground().component();
    }

    /** The shared word on a button that goes back a menu. */
    public static String back() {
        return messages.button("back").legacy();
    }

    /** "Click to ...", ending in the words of this key. */
    public static String click(String key) {
        return messages.button("click", Arg.text("action", word(key))).legacy();
    }

    /** A name or lines that already have their colours, as section codes. */
    public static Component coloured(String legacy) {
        return LegacyComponentSerializer.legacySection().deserialize(legacy);
    }

    private static Message get(MessageType type, String key, Object... values) {
        return messages.get(key, type, args(values));
    }

    private static Arg[] args(Object... values) {
        Arg[] args = new Arg[values.length / 2];
        for (int i = 0; i < args.length; i++) {
            String name = (String) values[2 * i];
            Object value = values[2 * i + 1];
            args[i] = value instanceof Component part ? Arg.component(name, part) : Arg.text(name, value);
        }
        return args;
    }
}
