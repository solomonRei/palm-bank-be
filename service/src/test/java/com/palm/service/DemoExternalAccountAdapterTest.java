package com.palm.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.AccountType;
import com.palm.domain.port.AccountSnapshot;
import com.palm.service.config.AccountSourceConfig;
import com.palm.service.source.DemoExternalAccountAdapter;
import com.palm.service.source.external.DemoExternalAccountFeed;
import com.palm.service.source.external.ExternalAccountDto;
import com.palm.service.source.external.ExternalHoldingDto;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Adapter pattern: external DTO format -> domain AccountSnapshot. */
class DemoExternalAccountAdapterTest {

    @Test
    void convertsExternalFormatToDomainSnapshot() {
        DemoExternalAccountFeed feed = new DemoExternalAccountFeed(List.of(new ExternalAccountDto(
                "EXT-0000042", "Client-X", "BRK", "BLOCKED", "usd",
                List.of(new ExternalHoldingDto("usd", " 10.50 "), new ExternalHoldingDto("EDU-ACME", "3")))));
        DemoExternalAccountAdapter adapter = new DemoExternalAccountAdapter(feed);

        AccountSnapshot s = adapter.findAccount(42L).orElseThrow();

        assertThat(s.id()).isEqualTo(42L);
        assertThat(s.type()).isEqualTo(AccountType.BROKERAGE);
        assertThat(s.status()).isEqualTo(AccountStatus.FROZEN);
        assertThat(s.settlementCurrency()).isEqualTo("USD");
        assertThat(s.availableQuantity("USD")).isEqualByComparingTo("10.50");
        assertThat(s.availableQuantity("EDU-ACME")).isEqualByComparingTo("3");
        assertThat(adapter.findAccount(43L)).isEmpty();
    }

    @Test
    void bundledDemoFeedMirrorsTrainingData() {
        DemoExternalAccountAdapter adapter = new DemoExternalAccountAdapter(
                DemoExternalAccountFeed.fromClasspath(AccountSourceConfig.DEMO_FEED, new ObjectMapper()));
        AccountSnapshot a = adapter.findAccount(1L).orElseThrow();
        assertThat(a.ownerAlias()).isEqualTo("Client-A");
        assertThat(a.availableQuantity("USD")).isEqualByComparingTo("700");
        assertThat(adapter.findAccount(6L).orElseThrow().status()).isEqualTo(AccountStatus.CLOSED);
        assertThat(adapter.findAccount(7L).orElseThrow().type()).isEqualTo(AccountType.CUSTODY);
    }
}
