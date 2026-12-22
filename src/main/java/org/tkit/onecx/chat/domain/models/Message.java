package org.tkit.onecx.chat.domain.models;

import static jakarta.persistence.FetchType.LAZY;

import jakarta.persistence.*;

import org.hibernate.annotations.TenantId;
import org.tkit.quarkus.jpa.models.TraceableEntity;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "MESSAGE")
public class Message extends TraceableEntity {

    @TenantId
    @Column(name = "TENANT_ID")
    private String tenantId;

    @Column(name = "TEXT", length = 10000)
    private String text;

    @Column(name = "TYPE")
    @Enumerated(EnumType.STRING)
    private MessageType type;

    @Column(name = "USER_ID")
    private String userId;

    /**
     * How a voice turn ended: {@code COMPLETED} or {@code INTERRUPTED}, copied from its conversation entry.
     * {@code null} for messages that were not created from a conversation entry, e.g. typed messages.
     */
    @Column(name = "STATUS")
    @Enumerated(EnumType.STRING)
    private MessageStatus status;

    @ManyToOne(fetch = LAZY)
    @JoinColumn(name = "CHAT_ID")
    private Chat chat;

    public enum MessageType {
        SYSTEM,
        HUMAN,
        ASSISTANT,
    }

    public enum MessageStatus {
        COMPLETED,
        INTERRUPTED,
    }

}
