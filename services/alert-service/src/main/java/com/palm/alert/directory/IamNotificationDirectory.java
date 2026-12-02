package com.palm.alert.directory;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Adapter over IAM: {@code GET /api/iam/accounts/{id}} and {@code GET /api/iam/parties/{id}/profile}. */
@Component
public class IamNotificationDirectory implements NotificationDirectory {

    private final RestClient rest;

    public IamNotificationDirectory(RestClient.Builder builder, @Value("${services.iam.url}") String url,
                                    @Value("${services.timeout-ms:2000}") int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        this.rest = builder.clone().baseUrl(url).requestFactory(factory).build();
    }

    @Override
    public List<Recipient> accountRecipients(Long accountId) {
        JsonNode account;
        try {
            account = rest.get().uri("/api/iam/accounts/{id}", accountId).retrieve().body(JsonNode.class);
        } catch (HttpClientErrorException.NotFound e) {
            return List.of();
        } catch (RestClientException e) {
            throw new DirectoryUnavailableException("IAM unavailable: " + e.getMessage(), e);
        }
        Set<Long> parties = new LinkedHashSet<>();
        if (account != null && account.has("owners")) {
            account.get("owners").forEach(o -> parties.add(o.get("partyId").asLong()));
        }
        List<Recipient> recipients = new ArrayList<>();
        for (Long partyId : parties) {
            party(partyId).ifPresent(recipients::add);
        }
        return recipients;
    }

    @Override
    public Optional<Recipient> party(Long partyId) {
        JsonNode p;
        try {
            p = rest.get().uri("/api/iam/parties/{id}/profile", partyId).retrieve().body(JsonNode.class);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new DirectoryUnavailableException("IAM unavailable: " + e.getMessage(), e);
        }
        if (p == null) return Optional.empty();
        JsonNode prefs = p.path("notificationPreferences");
        return Optional.of(new Recipient(partyId, text(p, "email"), text(p, "phone"),
                strings(prefs.path("channels")), strings(prefs.path("mutedAlertTypes"))));
    }

    private static String text(JsonNode n, String field) {
        return n.hasNonNull(field) ? n.get(field).asText() : null;
    }

    private static Set<String> strings(JsonNode array) {
        Set<String> out = new LinkedHashSet<>();
        if (array != null && array.isArray()) array.forEach(x -> out.add(x.asText()));
        return out;
    }
}
