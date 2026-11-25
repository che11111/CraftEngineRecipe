package dev.che1s.craftenginerecipe.dialog;

import dev.che1s.craftenginerecipe.config.PluginConfigEditor;
import dev.che1s.craftenginerecipe.dialog.form.BooleanDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.DialogInput;
import dev.che1s.craftenginerecipe.dialog.form.DialogResponseView;
import dev.che1s.craftenginerecipe.dialog.form.SingleOptionDialogInput;
import dev.che1s.craftenginerecipe.dialog.form.TextDialogInput;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 一次提交的不可变草稿，只随本次表单闭包存活，不建立跨玩家或跨重载的草稿缓存。 */
final class ConfigEditorDraft implements DialogResponseView {
    record NumberRange(int min, int max) { }

    record ValidationError(String field, Integer min, Integer max) {
        static ValidationError required(String field) {
            return new ValidationError(field, null, null);
        }
    }

    private final Map<String, Object> submitted;
    private final Map<String, Object> previous;

    private ConfigEditorDraft(Map<String, Object> submitted, Map<String, Object> previous) {
        this.submitted = Map.copyOf(submitted);
        this.previous = Map.copyOf(previous);
    }

    static ConfigEditorDraft capture(List<DialogInput> inputs, DialogResponseView response) {
        Map<String, Object> submitted = new LinkedHashMap<>();
        Map<String, Object> previous = new LinkedHashMap<>();
        for (DialogInput input : inputs) {
            Object value;
            if (input instanceof BooleanDialogInput bool) {
                previous.put(input.key(), bool.initial());
                value = response.getBoolean(input.key());
            } else {
                previous.put(input.key(), initialText(input));
                value = response.getText(input.key());
            }
            if (value != null) submitted.put(input.key(), value);
        }
        return new ConfigEditorDraft(submitted, previous);
    }

    @Override
    public String getText(String key) {
        return this.submitted.get(key) instanceof String text ? text : null;
    }

    @Override
    public Boolean getBoolean(String key) {
        return this.submitted.get(key) instanceof Boolean value ? value : null;
    }

    List<ValidationError> errors(List<DialogInput> inputs, Map<String, NumberRange> numbers,
                                 Set<String> nonblank, Set<String> nonemptyLines) {
        List<ValidationError> errors = new ArrayList<>();
        for (DialogInput input : inputs) {
            String key = input.key();
            if (!this.submitted.containsKey(key)) {
                errors.add(ValidationError.required(key));
            } else if (input instanceof SingleOptionDialogInput options) {
                if (options.entries().stream().noneMatch(option -> option.value().equals(this.getText(key)))) {
                    errors.add(ValidationError.required(key));
                }
            } else if (input instanceof TextDialogInput text) {
                String value = this.getText(key);
                NumberRange range = numbers.get(key);
                if (range != null && PluginConfigEditor.parseWithinRange(value, range.min(), range.max()) == null) {
                    errors.add(new ValidationError(key, range.min(), range.max()));
                } else if (value == null || value.length() > text.maxLength()
                        || nonblank.contains(key) && value.isBlank()
                        || nonemptyLines.contains(key) && ConfigEditorDialogService.loreLines(value).isEmpty()) {
                    errors.add(ValidationError.required(key));
                }
            }
        }
        return List.copyOf(errors);
    }

    /** 重建界面时保留原始输入和控件定义；缺失响应使用该次界面原值而非最新配置值。 */
    List<DialogInput> restore(List<DialogInput> inputs) {
        return inputs.stream().map(input -> {
            Object value = this.submitted.getOrDefault(input.key(), this.previous.get(input.key()));
            if (input instanceof TextDialogInput text) {
                String initial = value instanceof String saved ? saved : text.initial();
                // 正常客户端无法提交超长内容；伪造响应不能破坏下一次界面的字段长度约束。
                if (initial.length() > text.maxLength()) initial = initial.substring(0, text.maxLength());
                var builder = DialogInput.text(text.key(), text.label()).width(text.width())
                        .labelVisible(text.labelVisible()).initial(initial).maxLength(text.maxLength());
                if (text.multiline() != null) builder.multiline(text.multiline());
                return (DialogInput) builder.build();
            }
            if (input instanceof BooleanDialogInput bool) {
                return DialogInput.bool(bool.key(), bool.label())
                        .initial(value instanceof Boolean saved ? saved : bool.initial())
                        .onTrue(bool.onTrue()).onFalse(bool.onFalse()).build();
            }
            SingleOptionDialogInput options = (SingleOptionDialogInput) input;
            String submittedValue = value instanceof String saved ? saved : initialText(options);
            String selected = options.entries().stream().anyMatch(entry -> entry.value().equals(submittedValue))
                    ? submittedValue : String.valueOf(this.previous.getOrDefault(options.key(), initialText(options)));
            return DialogInput.singleOption(options.key(), options.label(), options.entries().stream()
                            .map(entry -> SingleOptionDialogInput.OptionEntry.create(
                                    entry.value(), entry.label(), entry.value().equals(selected))).toList())
                    .width(options.width()).labelVisible(options.labelVisible()).build();
        }).toList();
    }

    private static String initialText(DialogInput input) {
        if (input instanceof TextDialogInput text) return text.initial();
        SingleOptionDialogInput options = (SingleOptionDialogInput) input;
        return options.entries().stream().filter(SingleOptionDialogInput.OptionEntry::initial)
                .findFirst().orElse(options.entries().getFirst()).value();
    }
}
