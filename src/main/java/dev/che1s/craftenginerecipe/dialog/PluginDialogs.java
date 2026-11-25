package dev.che1s.craftenginerecipe.dialog;

/** 插件管理入口的不可变集合。 */
public record PluginDialogs(
        SearchDialogService search,
        PersonalizationDialogService personalization,
        UnappliedCategoryDialogService unapplied,
        ButtonEditorDialogService buttons,
        ConfigEditorDialogService config) {
}
