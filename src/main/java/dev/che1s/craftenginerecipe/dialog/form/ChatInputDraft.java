package dev.che1s.craftenginerecipe.dialog.form;

/** 旧版聊天输入状态机；内容只在玩家所属线程处理。 */
public final class ChatInputDraft {
    public enum Result { WAITING, COMMIT, CANCEL, TOO_LONG }
    private final boolean multiline;
    private final int limit;
    private final StringBuilder draft = new StringBuilder();
    private int lines;
    private String committed;

    public ChatInputDraft(boolean multiline, int limit) {
        if (limit < 1) throw new IllegalArgumentException("input limit must be positive");
        this.multiline = multiline;
        this.limit = limit;
    }

    public Result accept(String input) {
        if (input == null) return Result.CANCEL;
        if (input.equalsIgnoreCase("/cancel")) return Result.CANCEL;
        if (input.equalsIgnoreCase("/clear")) {
            this.committed = "";
            return Result.COMMIT;
        }
        if (this.multiline && input.equalsIgnoreCase("/done")) {
            if (this.lines == 0) return Result.CANCEL;
            this.committed = this.draft.toString();
            return Result.COMMIT;
        }
        String normalized = this.multiline ? input.replace("\\n", "\n") : input;
        int separator = this.lines == 0 ? 0 : 1;
        if ((long) this.draft.length() + separator + normalized.length() > this.limit) return Result.TOO_LONG;
        if (separator != 0) this.draft.append('\n');
        this.draft.append(normalized);
        this.lines++;
        if (this.multiline) return Result.WAITING;
        this.committed = this.draft.toString();
        return Result.COMMIT;
    }

    public int lines() { return this.lines; }
    public int limit() { return this.limit; }
    public String committed() { return this.committed; }
}
