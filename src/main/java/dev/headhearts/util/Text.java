package dev.headhearts.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.ArrayList;
import java.util.List;

public final class Text {
    public static final MiniMessage MINI = MiniMessage.miniMessage();

    private Text() {
    }

    /**
     * Parses MiniMessage with unparsed placeholders. Values that are already Components are inserted as-is.
     */
    public static Component mm(String template, Object... pairs) {
        TagResolver.Builder builder = TagResolver.builder();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            String key = String.valueOf(pairs[i]);
            Object value = pairs[i + 1];
            if (value instanceof Component component) {
                builder.resolver(Placeholder.component(key, component));
            } else {
                builder.resolver(Placeholder.unparsed(key, String.valueOf(value)));
            }
        }
        return MINI.deserialize(template, builder.build());
    }

    /**
     * Item text should never inherit the italic default that Minecraft adds to custom names and lore.
     */
    public static Component item(Component component) {
        return component
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)
                .decorationIfAbsent(TextDecoration.BOLD, TextDecoration.State.FALSE);
    }

    public static Component item(String template, Object... pairs) {
        return item(mm(template, pairs));
    }

    public static List<Component> lore(String... lines) {
        List<Component> result = new ArrayList<>(lines.length);
        for (String line : lines) {
            result.add(item(line));
        }
        return result;
    }

    public static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    public static String legacy(Component component) {
        return LegacyComponentSerializer.legacySection().serialize(component);
    }
}
