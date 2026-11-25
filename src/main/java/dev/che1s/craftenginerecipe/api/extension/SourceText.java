package dev.che1s.craftenginerecipe.api.extension;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 核心向来源扩展提供的本地化文本。
 *
 * <p>参数以键和值交替的形式传入，使扩展无需依赖核心的语言实现，
 * 并由核心统一维护可编辑的语言文件。</p>
 */
public interface SourceText {
    String text(String key, String fallback, Object... arguments);

    /** 当前适配语言是否包含此键。 */
    default boolean has(String key) {
        return false;
    }

    /** 将本地化延迟到玩家打开生成的配方内容时执行。 */
    default String deferred(String key, String fallback, Object... arguments) {
        return text(key, fallback, arguments);
    }

    /** 格式化回退文本，无需依赖核心语言文件。 */
    static SourceText fallbacks() {
        return new FallbackText();
    }

    final class FallbackText implements SourceText {
        private static final Pattern ARGUMENT = Pattern.compile("\\{([a-zA-Z0-9_-]+)}");

        private FallbackText() {
        }

        @Override
        public String text(String key, String fallback, Object... arguments) {
            Map<String, String> values = new LinkedHashMap<>();
            for (int index = 0; index + 1 < arguments.length; index += 2) {
                values.put(String.valueOf(arguments[index]), arguments[index + 1] == null
                        ? "" : String.valueOf(arguments[index + 1]));
            }
            Matcher matcher = ARGUMENT.matcher(fallback == null ? "" : fallback);
            StringBuilder result = new StringBuilder();
            while (matcher.find()) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(
                        values.getOrDefault(matcher.group(1), matcher.group())));
            }
            matcher.appendTail(result);
            return result.toString();
        }

        @Override
        public boolean has(String key) {
            return false;
        }
    }
}
