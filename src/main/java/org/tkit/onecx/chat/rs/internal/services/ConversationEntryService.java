package org.tkit.onecx.chat.rs.internal.services;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import org.tkit.onecx.chat.domain.daos.ChatDAO;
import org.tkit.onecx.chat.domain.daos.ConversationEntryDAO;
import org.tkit.onecx.chat.domain.daos.MessageDAO;
import org.tkit.onecx.chat.domain.models.Chat;
import org.tkit.onecx.chat.domain.models.ConversationEntry;
import org.tkit.onecx.chat.domain.models.Message;
import org.tkit.onecx.chat.rs.internal.mappers.ChatMapper;
import org.tkit.quarkus.jpa.exceptions.ConstraintException;

import gen.org.tkit.onecx.chat.rs.internal.model.CreateOrUpdateConversationEntryDTO;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@ApplicationScoped
@Transactional(Transactional.TxType.NOT_SUPPORTED)
public class ConversationEntryService {

    @Inject
    ConversationEntryDAO dao;

    @Inject
    ChatDAO chatDAO;

    @Inject
    MessageDAO messageDAO;

    @Inject
    ChatMapper chatMapper;

    /**
     * Creates a new conversation entry or updates an existing one
     * identified by the idempotency key.
     * <p>
     * Story requirements:
     * - first write allocates a stable sequence number
     * - repeated identical requests are treated as no-ops
     * - incompatible retries result in conflict
     * - terminal entries cannot be modified
     */
    @Transactional
    public ConversationEntry createOrUpdate(Chat chat, CreateOrUpdateConversationEntryDTO entry) {
        chatDAO.lock(chat.getId());
        final String idempotencyKey = entry.getIdempotencyKey();
        ConversationEntry.EntryType actualType = chatMapper.mapConversationType(entry.getType());
        ConversationEntry.EntryStatus actualStatus = chatMapper.mapConversationStatus(entry.getStatus());
        final String newText = entry.getText();
        final String agentConfigVersion = entry.getAgentConfigVersion();
        final String userId = entry.getUserId();
        Optional<ConversationEntry> existing = dao.findByChatAndIdempotencyKey(chat, idempotencyKey);

        if (existing.isPresent()) {
            return update(existing.get(), actualType, actualStatus, newText, agentConfigVersion, userId);
        }

        try {
            return create(chat, idempotencyKey, actualType, actualStatus, newText, agentConfigVersion, userId);
        } catch (ConstraintException ex) {
            // Handle potential race condition where another request created
            log.debug("Persistence conflict creating conversation entry for chat {} idempotencyKey {}, retrying",
                    chat.getId(), entry.getIdempotencyKey(), ex);
            return dao.findByChatAndIdempotencyKey(chat, idempotencyKey)
                    .map(e -> update(e, actualType, actualStatus, newText, agentConfigVersion, userId))
                    .orElseThrow(() -> ex);
        }
    }

    /**
     * Returns entries visible during replay.
     * <p>
     * DAO already filters out IN_PROGRESS entries and
     * returns data ordered by sequence.
     */
    public List<ConversationEntry> replay(Chat chat) {
        return dao.findEntries(chat, null, null);
    }

    /**
     * Returns entries filtered by status and age, ordered by sequence.
     * <p>
     * Without a status the replay view is returned (every entry except IN_PROGRESS).
     * The age is measured against this service's clock, the same clock that stamps
     * {@code modificationDate}, so callers never compare timestamps across clocks.
     */
    public List<ConversationEntry> find(Chat chat, ConversationEntry.EntryStatus status, Long modifiedBeforeSecs) {
        if (status == null && modifiedBeforeSecs == null) {
            return replay(chat);
        }
        LocalDateTime modifiedBefore = modifiedBeforeSecs == null ? null
                : LocalDateTime.now().minusSeconds(modifiedBeforeSecs);
        return dao.findEntries(chat, status, modifiedBefore);
    }

    /**
     * Creates a brand new entry.
     * The sequence number is assigned only once and
     * must never change afterwards.
     */
    private ConversationEntry create(Chat chat, String idempotencyKey, ConversationEntry.EntryType type,
            ConversationEntry.EntryStatus status, String text, String agentConfigVersion, String userId) {

        ConversationEntry entry = new ConversationEntry();
        entry.setChat(chat);
        entry.setIdempotencyKey(idempotencyKey);
        entry.setType(type);
        entry.setStatus(status);
        entry.setText(text);
        entry.setAgentConfigVersion(agentConfigVersion);
        entry.setUserId(userId);

        Long nextSequence = dao.findMaxSequenceByChat(chat) + 1;

        entry.setSequence(nextSequence);
        dao.create(entry);
        createMessageIfFinished(entry);

        return entry;
    }

    /**
     * Updates an existing entry.
     * <p>
     * Rules:
     * - terminal entries cannot be updated
     * - identical retries are ignored
     * - checkpoint text must be cumulative
     * - status transitions must be valid
     */
    private ConversationEntry update(ConversationEntry entry, ConversationEntry.EntryType newType,
            ConversationEntry.EntryStatus newStatus, String newText, String agentConfigVersion, String userId) {

        validateImmutableMetadata(entry, newType, agentConfigVersion, userId);
        if (isNoOps(entry, newStatus, newText, agentConfigVersion)) {
            return entry;
        }
        validateTerminalState(entry);
        validateMonotonicCheckpoint(entry.getText(), newText);

        entry.setText(newText);
        entry.setStatus(newStatus);
        if (entry.getAgentConfigVersion() == null) {
            entry.setAgentConfigVersion(agentConfigVersion);
        }
        if (entry.getUserId() == null) {
            entry.setUserId(userId);
        }

        final ConversationEntry updated = dao.update(entry);
        createMessageIfFinished(updated);

        return updated;
    }

    /**
     * Creates the single chat message for a finished voice turn.
     * <p>
     * Only called on the first transition to a terminal state, since terminal entries
     * are rejected by {@link #validateTerminalState(ConversationEntry)}. The message type
     * mirrors the entry's type so that voice turns appear in the existing message history
     * alongside typed chat. A HUMAN message carries the entry's author, recorded by the first
     * write that named one, so a terminal write does not have to repeat it. The message keeps the
     * entry's terminal status, so clients can mark an interrupted reply in the history.
     */
    private void createMessageIfFinished(ConversationEntry entry) {
        if (!isTerminal(entry.getStatus()) || entry.getText() == null || entry.getText().isBlank()) {
            return;
        }
        Message message = new Message();
        message.setChat(entry.getChat());
        message.setText(entry.getText());
        message.setType(entry.getType() == ConversationEntry.EntryType.HUMAN ? Message.MessageType.HUMAN
                : Message.MessageType.ASSISTANT);
        if (entry.getType() == ConversationEntry.EntryType.HUMAN) {
            message.setUserId(entry.getUserId());
        }
        message.setStatus(entry.getStatus() == ConversationEntry.EntryStatus.INTERRUPTED
                ? Message.MessageStatus.INTERRUPTED
                : Message.MessageStatus.COMPLETED);
        messageDAO.create(message);
    }

    private boolean isTerminal(ConversationEntry.EntryStatus status) {
        return status == ConversationEntry.EntryStatus.COMPLETED
                || status == ConversationEntry.EntryStatus.INTERRUPTED;
    }

    /**
     * Detects idempotent retries.
     * <p>
     * If nothing changes the request is treated as a no-ops.
     */
    private boolean isNoOps(ConversationEntry entry, ConversationEntry.EntryStatus status, String text,
            String agentConfigVersion) {
        return Objects.equals(entry.getStatus(), status) && Objects.equals(entry.getText(), text)
                && (agentConfigVersion == null || Objects.equals(entry.getAgentConfigVersion(), agentConfigVersion));
    }

    private void validateImmutableMetadata(ConversationEntry entry, ConversationEntry.EntryType type,
            String agentConfigVersion, String userId) {
        if (entry.getType() != type) {
            throw new IdempotencyConflictException("Conversation entry type must not change.");
        }
        if (entry.getAgentConfigVersion() != null && agentConfigVersion != null
                && !Objects.equals(entry.getAgentConfigVersion(), agentConfigVersion)) {
            throw new IdempotencyConflictException("Agent configuration version must not change.");
        }
        if (entry.getUserId() != null && userId != null && !Objects.equals(entry.getUserId(), userId)) {
            throw new IdempotencyConflictException("Conversation entry author must not change.");
        }
    }

    /**
     * Validates that checkpoint text only grows.
     * <p>
     * Valid:
     * "Hel"
     * "Hello"
     * "Hello World"
     * <p>
     * Invalid:
     * "Hello World"
     * "Hello"
     */
    private void validateMonotonicCheckpoint(String currentText, String newText) {

        if (currentText == null || currentText.isBlank()) {
            return;
        }

        if (newText == null || !newText.startsWith(currentText)) {
            throw new IdempotencyConflictException(
                    "Checkpoint text must be cumulative and monotonic.");
        }
    }

    /**
     * Protects terminal entries from modification.
     * <p>
     * COMPLETED and INTERRUPTED are immutable.
     */
    private void validateTerminalState(ConversationEntry entry) {

        if (entry.getStatus() == ConversationEntry.EntryStatus.COMPLETED
                || entry.getStatus() == ConversationEntry.EntryStatus.INTERRUPTED) {

            throw new IllegalStateException(
                    "Conversation entry is already in terminal state.");
        }
    }
}
