package com.palm.iam;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;

/**
 * IAM microservice: parties, accounts (registration types, owners, restrictions),
 * transfer authorizations (LOA, SLOA, IRA distribution form) and operators with roles.
 */
@SpringBootApplication
@OpenAPIDefinition(info = @Info(title = "IAM service", version = "1.0.0",
        description = "Parties, accounts, restrictions, transfer authorizations (LOA/SLOA/IRA forms), operators"))
public class IamServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(IamServiceApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
