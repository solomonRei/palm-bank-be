package com.palm.transactions;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {
        "com.palm.api",
        "com.palm.service",
        "com.palm.domain",
        "com.palm.persistence",
        "com.palm.common"
})
@EnableJpaRepositories(basePackages = "com.palm.persistence.repository")
@EntityScan(basePackages = "com.palm.persistence.model")
public class PalmTransactionsApplication {

    public static void main(String[] args) {
        SpringApplication.run(PalmTransactionsApplication.class, args);
    }
}
