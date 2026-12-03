package com.palm.alert.service;

import com.palm.alert.directory.NotificationDirectory;
import com.palm.alert.directory.NotificationDirectory.Recipient;
import com.palm.alert.model.AlertDraft;
import com.palm.alert.model.AlertStatus;
import com.palm.alert.model.Channel;
import com.palm.alert.model.DeliveryStatus;
import com.palm.alert.persistence.AlertDeliveryEntity;
import com.palm.alert.persistence.AlertDeliveryRepository;
import com.palm.alert.persistence.AlertEntity;
import com.palm.alert.persistence.AlertRepository;
import com.palm.alert.web.AlertView;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Stores an alert (deduplicated by {@code dedupKey}) and records one delivery per recipient and channel.
 * Sending is simulated (a log line); what matters is the record of who was notified, how, and why not.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlertRaiser {

    private final AlertRepository alerts;
    private final AlertDeliveryRepository deliveries;
    private final NotificationDirectory directory;
    private final AlertStreamBroadcaster broadcaster;
    private final Clock clock;

    /** @return the stored alert, or empty when the same fact was already alerted. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<AlertEntity> raise(AlertDraft draft, String sourceEventId) {
        if (alerts.existsByDedupKey(draft.dedupKey())) {
            log.debug("Duplicate alert {} skipped", draft.dedupKey());
            return Optional.empty();
        }
        Instant now = clock.instant();
        AlertEntity a = new AlertEntity();
        a.setType(draft.type());
        a.setSeverity(draft.type().severity());
        a.setStatus(AlertStatus.OPEN);
        a.setAccountId(draft.accountId());
        a.setPartyId(draft.partyId());
        a.setOrderRef(draft.orderRef());
        a.setTitle(draft.type().title());
        a.setMessage(cut(draft.message(), 1000));
        a.setDedupKey(draft.dedupKey());
        a.setSourceEventId(sourceEventId);
        a.setCreatedAt(now);
        AlertEntity saved = alerts.save(a);

        List<AlertDeliveryEntity> sent = deliveries.saveAll(deliver(saved, now));
        AlertView view = AlertView.of(saved, sent);
        afterCommit(() -> broadcaster.broadcast(view));
        log.info("ALERT {} [{}] account={} party={}: {}", saved.getType(), saved.getSeverity(),
                saved.getAccountId(), saved.getPartyId(), saved.getMessage());
        return Optional.of(saved);
    }

    private List<AlertDeliveryEntity> deliver(AlertEntity alert, Instant now) {
        List<Recipient> recipients;
        try {
            recipients = alert.getAccountId() != null
                    ? directory.accountRecipients(alert.getAccountId())
                    : directory.party(alert.getPartyId()).map(List::of).orElse(List.of());
        } catch (RuntimeException e) {
            // The alert is kept; the failed delivery is visible and can be retried by an operator.
            log.warn("Cannot resolve recipients for alert {}: {}", alert.getId(), e.getMessage());
            return List.of(delivery(alert, alert.getPartyId(), Channel.UNKNOWN, null, DeliveryStatus.FAILED,
                    cut("Recipient directory unavailable: " + e.getMessage(), 300), null));
        }
        List<AlertDeliveryEntity> out = new ArrayList<>();
        for (Recipient r : recipients) {
            boolean muted = r.mutedAlertTypes().contains(alert.getType().name()) && !alert.getType().isSecurity();
            List<String> channels = r.channels().isEmpty() ? List.of(Channel.EMAIL.name()) : List.copyOf(r.channels());
            for (String ch : channels) {
                Channel channel = parse(ch);
                String destination = switch (channel) {
                    case EMAIL -> DestinationMasker.email(r.email());
                    case SMS -> DestinationMasker.phone(r.phone());
                    case PUSH -> "device:party-" + r.partyId();
                    case UNKNOWN -> null;
                };
                if (muted) {
                    out.add(delivery(alert, r.partyId(), channel, destination, DeliveryStatus.SKIPPED,
                            "Muted by recipient preferences", null));
                } else if (destination == null) {
                    out.add(delivery(alert, r.partyId(), channel, null, DeliveryStatus.FAILED,
                            "No " + channel.name().toLowerCase() + " destination on profile", null));
                } else {
                    log.info("-> {} {} : {}", channel, destination, alert.getTitle());
                    out.add(delivery(alert, r.partyId(), channel, destination, DeliveryStatus.SENT, null, now));
                }
            }
        }
        return out;
    }

    private static AlertDeliveryEntity delivery(AlertEntity alert, Long partyId, Channel channel, String destination,
                                                DeliveryStatus status, String reason, Instant sentAt) {
        AlertDeliveryEntity d = new AlertDeliveryEntity();
        d.setAlertId(alert.getId());
        d.setPartyId(partyId);
        d.setChannel(channel);
        d.setDestination(destination);
        d.setStatus(status);
        d.setReason(reason);
        d.setSentAt(sentAt);
        return d;
    }

    private static Channel parse(String channel) {
        try {
            return Channel.valueOf(channel.toUpperCase());
        } catch (IllegalArgumentException e) {
            return Channel.UNKNOWN;
        }
    }

    static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
