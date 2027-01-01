package dev.che1s.cerweb;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.flattener.ComponentFlattener;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.List;
import java.util.Locale;
import net.kyori.adventure.translation.GlobalTranslator;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

/** 以紧凑的纯文本保存 Minecraft 的颜色和装饰格式，供浏览器渲染。 */
final class TooltipText {
    private static final Pattern ARGUMENT = Pattern.compile("%%|%(?:(\\d{1,8})\\$)?s");
    private final LegacyComponentSerializer serializer;

    TooltipText(Locale locale, Function<String, String> translation) {
        var flattener = ComponentFlattener.basic().toBuilder()
                .complexMapper(TranslatableComponent.class,
                        (component, output) -> translate(component, locale, translation, output))
                .build();
        serializer = LegacyComponentSerializer.builder().character('§').hexColors().flattener(flattener).build();
    }

    String write(Component component) {
        return serializer.serialize(component);
    }

    private static void translate(TranslatableComponent component, Locale locale, Function<String, String> translation,
                                  Consumer<Component> output) {
        String template = translation.apply(component.key());
        if (template == null) {
            // The flattener visits siblings separately. Translators such as Rebar can also style the result.
            var translated = GlobalTranslator.translator().translate(component.children(List.of()), locale);
            if (translated != null && !(translated instanceof TranslatableComponent unresolved
                    && unresolved.key().equals(component.key()))) {
                output.accept(translated);
                return;
            }
            template = component.fallback() == null ? component.key() : component.fallback();
        }
        var matcher = ARGUMENT.matcher(template);
        var args = component.arguments();
        int next = 0, end = 0;
        while (matcher.find()) {
            if (end < matcher.start()) output.accept(Component.text(template.substring(end, matcher.start())));
            end = matcher.end();
            if (matcher.group().equals("%%")) {
                output.accept(Component.text("%"));
                continue;
            }
            int index = matcher.group(1) == null ? next++ : Integer.parseInt(matcher.group(1)) - 1;
            if (index < 0 || index >= args.size()) {
                output.accept(Component.text(matcher.group()));
                continue;
            }
            Object value = args.get(index).value();
            output.accept(value instanceof Component argument ? argument : Component.text(String.valueOf(value)));
        }
        if (end < template.length()) output.accept(Component.text(template.substring(end)));
    }
}
