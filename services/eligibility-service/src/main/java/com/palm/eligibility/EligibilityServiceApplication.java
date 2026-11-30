package com.palm.eligibility;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * EligibilityService: decides whether a transfer may run and orchestrates its execution.
 * Account data comes from IAM, positions and quotes from EsPortfolio; both are reached through
 * adapters that implement the domain ports, so the rule engine is the same one the monolith uses.
 */
@SpringBootApplication
public class EligibilityServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(EligibilityServiceApplication.class, args);
    }
}
