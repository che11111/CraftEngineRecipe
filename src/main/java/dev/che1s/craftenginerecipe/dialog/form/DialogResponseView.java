package dev.che1s.craftenginerecipe.dialog.form;

/** 表单业务只读取普通字段值，不依赖具体服务端的输入界面。 */
public interface DialogResponseView {
    String getText(String key);
    Boolean getBoolean(String key);
}
