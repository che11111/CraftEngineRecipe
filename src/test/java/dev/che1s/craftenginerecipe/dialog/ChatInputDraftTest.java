package dev.che1s.craftenginerecipe.dialog;

import dev.che1s.craftenginerecipe.dialog.form.ChatInputDraft;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChatInputDraftTest {
    @Test
    void aSingleLineCommitsWithoutTruncation() {
        ChatInputDraft draft = new ChatInputDraft(false, 5);
        assertEquals(ChatInputDraft.Result.TOO_LONG, draft.accept("123456"));
        assertEquals(ChatInputDraft.Result.COMMIT, draft.accept("hello"));
        assertEquals("hello", draft.committed());
    }

    @Test
    void multilineInputCollectsIndependentMessagesAndSupportsEscapedLineBreaks() {
        ChatInputDraft draft = new ChatInputDraft(true, 30);
        assertEquals(ChatInputDraft.Result.WAITING, draft.accept("one"));
        assertEquals(ChatInputDraft.Result.WAITING, draft.accept("two\\nthree"));
        assertEquals(ChatInputDraft.Result.COMMIT, draft.accept("/done"));
        assertEquals("one\ntwo\nthree", draft.committed());
    }

    @Test
    void cancelDoesNotSubmitAndClearExplicitlyCommitsAnEmptyValue() {
        ChatInputDraft cancelled = new ChatInputDraft(true, 20);
        cancelled.accept("draft");
        assertEquals(ChatInputDraft.Result.CANCEL, cancelled.accept("/cancel"));
        assertNull(cancelled.committed());
        ChatInputDraft cleared = new ChatInputDraft(true, 20);
        cleared.accept("draft");
        assertEquals(ChatInputDraft.Result.COMMIT, cleared.accept("/clear"));
        assertEquals("", cleared.committed());
    }

    @Test
    void separatorsCountTowardTheLimitAndAnEmptyDoneKeepsTheExistingField() {
        ChatInputDraft draft = new ChatInputDraft(true, 5);
        assertEquals(ChatInputDraft.Result.WAITING, draft.accept("abc"));
        assertEquals(ChatInputDraft.Result.TOO_LONG, draft.accept("de"));
        assertEquals(ChatInputDraft.Result.COMMIT, draft.accept("/done"));
        assertEquals("abc", draft.committed());
        assertEquals(ChatInputDraft.Result.CANCEL, new ChatInputDraft(true, 5).accept("/done"));
    }
}
