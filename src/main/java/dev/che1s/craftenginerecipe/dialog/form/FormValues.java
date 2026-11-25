package dev.che1s.craftenginerecipe.dialog.form;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 可编辑草稿与提交快照分离，提交后继续编辑不会改变已捕获的数据。 */
public final class FormValues {
    private final Map<String, DialogInput> inputs = new LinkedHashMap<>();
    private final Map<String, Object> values = new LinkedHashMap<>();

    public FormValues(List<DialogInput> inputs) {
        for (DialogInput input : inputs) {
            if (this.inputs.putIfAbsent(input.key(), input) != null) throw new IllegalArgumentException("duplicate input key");
            if (input instanceof TextDialogInput text) this.values.put(input.key(), text.initial());
            else if (input instanceof BooleanDialogInput bool) this.values.put(input.key(), bool.initial());
            else {
                var options = ((SingleOptionDialogInput) input).entries();
                var selected = options.stream().filter(SingleOptionDialogInput.OptionEntry::initial)
                        .findFirst().orElse(options.getFirst());
                this.values.put(input.key(), selected.value());
            }
        }
    }

    public Object value(String key) { return this.values.get(key); }

    public boolean text(String key, String value) {
        if (!(this.inputs.get(key) instanceof TextDialogInput text) || value == null
                || value.length() > text.maxLength()) return false;
        this.values.put(key, value);
        return true;
    }

    public void cycle(String key, int direction) {
        DialogInput input = this.inputs.get(key);
        if (input instanceof BooleanDialogInput) {
            this.values.put(key, !Boolean.TRUE.equals(this.values.get(key)));
        } else if (input instanceof SingleOptionDialogInput option) {
            var entries = option.entries();
            int current = 0;
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).value().equals(this.values.get(key))) { current = i; break; }
            }
            this.values.put(key, entries.get(Math.floorMod(current + direction, entries.size())).value());
        }
    }

    public DialogResponseView snapshot() {
        Map<String, Object> copy = Map.copyOf(this.values);
        return new DialogResponseView() {
            @Override public String getText(String key) {
                return copy.get(key) instanceof String text ? text : null;
            }
            @Override public Boolean getBoolean(String key) {
                return copy.get(key) instanceof Boolean bool ? bool : null;
            }
        };
    }
}
