package com.palm.api.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI transferOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Financial Asset Transfer Eligibility and Simulation System")
                .version("1.0.0")
                .description("""
                        Educational project (Tehnici de proiectare a produselor software).
                        Checks transfer requests for cash and securities against fictional rules and simulates
                        execution on training data only. **No real payments or securities operations are performed.**

                        Typical flow: GET /api/accounts -> POST /api/transfers -> POST /api/transfers/{id}/eligibility
                        -> POST /api/transfers/{id}/execute -> GET /api/accounts/{id} and GET /api/audit-events.

                        Error codes: 400 invalid input, 404 unknown resource, 409 state conflict
                        (not eligible, already executed, concurrent modification).
                        """));
    }
}
