package com.palm.portfolio.v3;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.OrderSubmitted;
import com.palm.messaging.outbox.OutboxMessage;
import com.palm.messaging.outbox.OutboxRepository;
import com.palm.portfolio.ledger.OrderConsumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Helpers shared by the v3 integration tests (one Spring context, one in-memory database). */
abstract class V3Support {

    /** Fresh account ids, far away from the seed (1..14) and the v1 tests (5000+, 9000+). */
    private static final AtomicLong ACCOUNTS = new AtomicLong(60_000);
    private static final AtomicLong REFS = new AtomicLong();

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    OutboxRepository outbox;
    @Autowired
    OrderConsumer orders;

    static long newAccount() {
        return ACCOUNTS.incrementAndGet();
    }

    static String ref(String prefix) {
        return prefix + "-" + REFS.incrementAndGet() + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    void position(long account, String asset, String quantity) throws Exception {
        mvc.perform(put("/api/portfolio/accounts/{id}/positions/{asset}", account, asset)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":" + quantity + "}"))
                .andExpect(status().isOk());
    }

    void security(String code, String lastPrice) throws Exception {
        mvc.perform(put("/api/portfolio/assets/{code}", code).contentType(MediaType.APPLICATION_JSON).content("""
                        {"type":"SECURITY","name":"Test %s","currency":"USD","quantityScale":0,"status":"ACTIVE",
                         "lastPrice":%s,"priceAsOf":"2026-12-02T21:00:00Z","exchange":"edu"}""".formatted(code, lastPrice)))
                .andExpect(status().isOk());
    }

    BigDecimal quantity(long account, String asset) throws Exception {
        String body = mvc.perform(get("/api/portfolio/accounts/{id}/positions", account))
                .andReturn().getResponse().getContentAsString();
        for (JsonNode p : json.readTree(body)) {
            if (p.get("assetCode").asText().equals(asset)) {
                return p.get("quantity").decimalValue();
            }
        }
        return BigDecimal.ZERO;
    }

    EventEnvelope orderEnvelope(String orderRef, String type, Long from, Long to, String asset, String quantity) {
        OrderSubmitted order = new OrderSubmitted(REFS.incrementAndGet(), orderRef, type, from, to, asset,
                new BigDecimal(quantity), null, type.startsWith("ACH") ? 1L : null,
                type.startsWith("ACH") ? "6789" : null, Instant.now());
        return EventEnvelope.of(OrderSubmitted.TYPE, "test", orderRef, Instant.now(), json.valueToTree(order));
    }

    EventEnvelope submit(String orderRef, String type, Long from, Long to, String asset, String quantity) {
        EventEnvelope envelope = orderEnvelope(orderRef, type, from, to, asset, quantity);
        orders.on(envelope);
        return envelope;
    }

    /** Outbox envelopes whose correlationId is {@code correlationId}, in insertion order. */
    List<EventEnvelope> published(String correlationId) {
        return outbox.findAll().stream()
                .sorted((a, b) -> a.getId().compareTo(b.getId()))
                .map(this::envelope)
                .filter(e -> correlationId.equals(e.correlationId()))
                .toList();
    }

    List<String> routingKeys(String correlationId) {
        return outbox.findAll().stream()
                .sorted((a, b) -> a.getId().compareTo(b.getId()))
                .filter(m -> correlationId.equals(envelope(m).correlationId()))
                .map(OutboxMessage::getRoutingKey)
                .toList();
    }

    EventEnvelope envelope(OutboxMessage m) {
        try {
            return json.readValue(m.getBody(), EventEnvelope.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
