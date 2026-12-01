package com.palm.eligibility.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class ClientsConfig {

    @Bean
    RestClient iamRestClient(RestClient.Builder builder, @Value("${services.iam.url}") String url,
                             @Value("${services.timeout-ms}") int timeoutMs) {
        return build(builder, url, timeoutMs);
    }

    @Bean
    RestClient portfolioRestClient(RestClient.Builder builder, @Value("${services.portfolio.url}") String url,
                                   @Value("${services.timeout-ms}") int timeoutMs) {
        return build(builder, url, timeoutMs);
    }

    private static RestClient build(RestClient.Builder builder, String url, int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        return builder.clone()
                .baseUrl(url)
                .requestFactory(factory)
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }
}
