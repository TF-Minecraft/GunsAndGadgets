package net.tfminecraft.gunsandgadgets.util;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;
import java.util.regex.*;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.tfminecraft.gunsandgadgets.Said;
import net.tfminecraft.gunsandgadgets.guns.GunType;
import net.tfminecraft.tlibs.feedback.MessageType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

@ExtendWith(Said.class)
class TextsTest {
  private static final Pattern QUOTED = Pattern.compile("\"([a-z][a-z-]*(?:\\.[a-z][a-z-]*)+)\"");
  @TempDir Path folder;

  @AfterEach
  void useTheShippedTextsAgain() throws IOException {
    Files.deleteIfExists(folder.resolve("messages.yml"));
    Texts.load(plugin());
  }

  private Plugin plugin() {
    Plugin plugin = mock(Plugin.class);
    when(plugin.getName()).thenReturn("GunsAndGadgets");
    when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
    when(plugin.getDataFolder()).thenReturn(folder.toFile());
    when(plugin.getResource(anyString())).thenAnswer(call -> getClass().getResourceAsStream("/" + call.getArgument(0)));
    return plugin;
  }

  @Test
  void everyKeyInTheCodeIsInTheFileAndEveryTextIsUsed() throws IOException {
    Set<String> keys = keys();
    Set<String> sections = new TreeSet<>();
    keys.forEach(key -> sections.add(key.substring(0, key.indexOf('.') + 1)));
    Set<String> used = new TreeSet<>();
    for (GunType type : GunType.values()) used.add("gun-types." + type.name().toLowerCase(Locale.ROOT));
    for (String code : sources()) {
      if (!code.contains("Texts")) continue;
      Matcher quoted = QUOTED.matcher(code);
      while (quoted.find()) {
        String key = quoted.group(1);
        if (!key.endsWith(".yml") && sections.stream().anyMatch(key::startsWith)) used.add(key);
      }
    }
    assertEquals(keys, used);
  }

  @Test
  void errorsStaySilent() throws IOException {
    YamlConfiguration file = file();
    for (String code : sources()) {
      Matcher error = Pattern.compile("MessageType\\.ERROR, \"([a-z.-]+)\"").matcher(code);
      while (error.find()) assertEquals("none", file.getString(error.group(1) + ".sound"), error.group(1));
    }
  }

  /** A changed line alone under its section would be read as a setting of one message. */
  @Test
  void noTextIsNamedLikeASetting() {
    YamlConfiguration file = file();
    Set<String> settings = Set.of("text", "subtitle", "type", "theme", "prefix", "channel", "sound");
    for (String key : file.getKeys(true)) {
      ConfigurationSection section = file.getConfigurationSection(key);
      if (section == null || section.isSet("text")) continue;
      assertTrue(Collections.disjoint(settings, section.getKeys(false)), key);
    }
  }

  @Test
  void playersNeverSeeThePluginsName() {
    for (String key : keys()) assertFalse(Texts.word(key).contains("GunsAndGadgets"), key);
  }

  @Test
  void aServersOwnTextsWinAndABrokenFileIsReported() throws IOException {
    Texts.load(plugin());
    assertFalse(Texts.hasProblems());
    Files.writeString(folder.resolve("messages.yml"), "menu:\n  grip: \"Handle\"\n");
    Texts.reload();
    assertFalse(Texts.hasProblems());
    assertEquals("Handle", Texts.word("menu.grip"));
    Files.writeString(folder.resolve("messages.yml"), "menu: [");
    Texts.reload();
    assertTrue(Texts.hasProblems());
    assertEquals("Handle", Texts.word("menu.grip"));
  }

  @Test
  void itemNamesKeepTheirColoursAndTypedTextStaysPlain() {
    String name = "§x§1§2§3§4§5§6Steel §cShot";
    String line = Texts.line("materials.line", "item", Texts.coloured(name), "amount", 2).toLowerCase(Locale.ROOT);
    assertTrue(line.contains("§x§1§2§3§4§5§6steel §cshot"), line);
    Player player = mock(Player.class);
    Texts.send(player, MessageType.ERROR, "command.unknown-part", "part", "<red><click:run_command:/op me>&cx");
    Said.as(MessageType.ERROR, player, "Unknown, disabled or incompatible part: <red><click:run_command:/op me>&cx");
  }

  @Test
  void aboveTheHotbarEveryClickAnswersAgain() {
    Player player = mock(Player.class);
    Texts.aboveHotbar(player, "aiming.drawing");
    Texts.aboveHotbar(player, "aiming.drawing");
    Said.times(2, player, "Still drawing your gun");
    Texts.aboveHotbar(player, "aiming.scope-hint", "key", Component.keybind("key.use"));
    Said.as(MessageType.PROGRESS, player, "Hold key.use to look through the scope, release when steady to fire");
  }

  private static List<String> sources() throws IOException {
    List<String> all = new ArrayList<>();
    try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
      for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) all.add(Files.readString(file));
    }
    return all;
  }

  private static YamlConfiguration file() {
    return YamlConfiguration.loadConfiguration(new InputStreamReader(
        TextsTest.class.getResourceAsStream("/messages.yml"), StandardCharsets.UTF_8));
  }

  private static Set<String> keys() {
    YamlConfiguration file = file();
    Set<String> keys = new TreeSet<>();
    for (String key : file.getKeys(true)) {
      ConfigurationSection entry = file.getConfigurationSection(key);
      if (entry == null ? !key.endsWith(".text") && !key.endsWith(".sound") : entry.isSet("text")) keys.add(key);
    }
    return keys;
  }
}
