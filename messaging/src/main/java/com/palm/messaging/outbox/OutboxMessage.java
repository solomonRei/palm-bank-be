package com.palm.messaging.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** A message waiting to be published; written in the same transaction as the business change. */
@Entity
@Table(name = "outbox_message")
public class OutboxMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String messageId;
    private String exchange;
    private String routingKey;
    private String type;
    @Column(columnDefinition = "TEXT")
    private String body;
    private Instant createdAt;
    private Instant publishedAt;
    private int attempts;
    private String lastError;

    protected OutboxMessage() {
    }

    public OutboxMessage(String messageId, String exchange, String routingKey, String type, String body, Instant createdAt) {
        this.messageId = messageId;
        this.exchange = exchange;
        this.routingKey = routingKey;
        this.type = type;
        this.body = body;
        this.createdAt = createdAt;
    }

    public void markPublished(Instant at) {
        publishedAt = at;
        attempts++;
        lastError = null;
    }

    public void markFailed(String error) {
        attempts++;
        lastError = error == null ? null : error.substring(0, Math.min(error.length(), 500));
    }

    public Long getId() { return id; }
    public String getMessageId() { return messageId; }
    public String getExchange() { return exchange; }
    public String getRoutingKey() { return routingKey; }
    public String getType() { return type; }
    public String getBody() { return body; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPublishedAt() { return publishedAt; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
}
