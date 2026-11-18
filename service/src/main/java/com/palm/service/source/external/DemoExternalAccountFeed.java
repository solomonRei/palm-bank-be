package com.palm.service.source.external;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Adaptee: a pre-recorded "external" data set (classpath JSON). No real bank API is called.
 * Its API ({@link #lookup(String)} by string reference) is incompatible with {@code AccountDataPort}.
 */
public class DemoExternalAccountFeed {

    private final Map<String, ExternalAccountDto> byRef;

    public DemoExternalAccountFeed(List<ExternalAccountDto> records) {
        this.byRef = records.stream().collect(Collectors.toMap(ExternalAccountDto::accountRef, Function.identity()));
    }

    public static DemoExternalAccountFeed fromClasspath(String resource, ObjectMapper objectMapper) {
        try (InputStream in = DemoExternalAccountFeed.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Demo feed not found: " + resource);
            }
            return new DemoExternalAccountFeed(objectMapper.readValue(in, new TypeReference<List<ExternalAccountDto>>() { }));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Optional<ExternalAccountDto> lookup(String accountRef) {
        return Optional.ofNullable(byRef.get(accountRef));
    }
}
