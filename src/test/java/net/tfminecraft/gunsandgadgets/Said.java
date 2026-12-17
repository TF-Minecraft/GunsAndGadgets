package net.tfminecraft.gunsandgadgets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.SentMessages;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.extension.*;

/** What players and the console were told in this test, as plain text. It also fails a test that left a placeholder empty. */
public final class Said implements BeforeEachCallback, AfterEachCallback {
  private static final Pattern PLACEHOLDER = Pattern.compile("\\{[a-z_]+}");
  private static SentMessages sent;

  @Override
  public void beforeEach(ExtensionContext context) {
    sent = SentMessages.record();
  }

  @Override
  public void afterEach(ExtensionContext context) {
    List<SentMessages.Sent> all = sent.all();
    sent.close();
    for (SentMessages.Sent one : all) {
      assertFalse(PLACEHOLDER.matcher(one.message().plain()).find(), one.toString());
    }
  }

  public static void once(CommandSender to, String fragment) {
    times(1, to, fragment);
  }

  public static void times(int times, CommandSender to, String fragment) {
    List<String> all = sent.all().stream().filter(one -> one.to() == to).map(one -> one.message().plain()).toList();
    assertEquals(times, all.stream().filter(text -> text.contains(fragment)).count(), () -> '"' + fragment + "\" in " + all);
  }

  /** Exactly this text, with this type. */
  public static void as(MessageType type, CommandSender to, String text) {
    sent.assertSent(to, type, text);
  }

  /** A text every plugin shares, sent to this mock without its sound. */
  public static void shared(CommandSender to, String fragment) {
    verify(to).sendMessage(argThat((Component text) ->
        PlainTextComponentSerializer.plainText().serialize(text).contains(fragment)));
  }

  public static void clear() {
    sent.clear();
  }

  /** The characters of a name or lore line. */
  public static String plain(String legacy) {
    return PlainTextComponentSerializer.plainText().serialize(LegacyComponentSerializer.legacySection().deserialize(legacy));
  }
}
