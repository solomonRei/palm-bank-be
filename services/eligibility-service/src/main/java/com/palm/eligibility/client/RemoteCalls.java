package com.palm.eligibility.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.eligibility.service.ServiceException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.function.Function;

/** Translates transport failures and error bodies of dependent services into exceptions. */
final class RemoteCalls {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private RemoteCalls() {
    }

    static <T> T call(String service, RestClient client, Function<RestClient, T> call) {
        try {
            return call.apply(client);
        } catch (RestClientResponseException e) {
            String code = "HTTP_" + e.getStatusCode().value();
            String message = e.getStatusText();
            try {
                JsonNode body = MAPPER.readTree(e.getResponseBodyAsString());
                if (body.hasNonNull("code")) code = body.get("code").asText();
                if (body.hasNonNull("message")) message = body.get("message").asText();
            } catch (Exception ignored) {
                // body is not JSON - keep the status text
            }
            if (e.getStatusCode().is5xxServerError()) {
                throw ServiceException.dependencyUnavailable(service, message);
            }
            throw new RemoteServiceException(service, e.getStatusCode().value(), code, message);
        } catch (ResourceAccessException e) {
            throw ServiceException.dependencyUnavailable(service, e.getMessage());
        }
    }
}
