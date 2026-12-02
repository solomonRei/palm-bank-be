package com.palm.alert;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * AlertService: turns bus events (orders, ledger transactions, IAM changes, rebalancing) into
 * client alerts, watches transfer SLAs ("transfer not received") and simulates delivery by
 * e-mail / SMS / push according to the client's notification preferences in IAM.
 */
@SpringBootApplication
public class AlertServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(AlertServiceApplication.class, args);
    }
}
