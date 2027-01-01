package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.i18n.LanguageManager;

import java.util.List;

/** 解析显式的 lang: 引用，保留自定义文案。 */
final class LocalizedConfigText {
    private LocalizedConfigText() {
    }

    static String resolve(LanguageManager.Localized language, String raw) {
        if (raw == null || raw.isBlank()) return raw;
        String trimmed = raw.trim();
        if (trimmed.startsWith("lang:")) {
            return language.text(trimmed.substring("lang:".length()));
        }
        return raw;
    }

    static List<String> resolve(LanguageManager.Localized language, List<String> raw) {
        return raw == null ? List.of() : raw.stream()
                .map(value -> resolve(language, value)).toList();
    }
}
