package com.palm.messaging.inbox;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;

/** A message that a consumer has already processed (primary key: message id + consumer). */
@Entity
@Table(name = "inbox_message")
@IdClass(InboxMessage.Key.class)
public class InboxMessage {

    public record Key(String messageId, String consumer) implements Serializable {
        public Key() {
            this(null, null);
        }
    }

    @Id
    private String messageId;
    @Id
    private String consumer;
    private Instant processedAt;

    protected InboxMessage() {
    }

    public InboxMessage(String messageId, String consumer, Instant processedAt) {
        this.messageId = messageId;
        this.consumer = consumer;
        this.processedAt = processedAt;
    }
}
