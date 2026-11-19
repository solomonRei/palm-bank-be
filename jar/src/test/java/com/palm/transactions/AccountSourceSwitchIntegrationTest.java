package com.palm.transactions;

import com.palm.domain.port.AccountDataPort;
import com.palm.service.source.AccountMetricsDecorator;
import com.palm.service.source.DatabaseAccountAdapter;
import com.palm.service.source.DemoExternalAccountAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Adapter switched by profile: same decisions on equivalent data, no real bank API involved. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo-external")
class AccountSourceSwitchIntegrationTest extends ApiTestSupport {

    @Autowired
    private AccountDataPort accountDataPort;

    @Autowired
    private DatabaseAccountAdapter databaseAdapter;

    @Test
    void profileSelectsExternalAdapterWrappedByDecorator() {
        assertThat(accountDataPort).isInstanceOf(AccountMetricsDecorator.class);
        assertThat(((AccountMetricsDecorator) accountDataPort).getDelegate()).isInstanceOf(DemoExternalAccountAdapter.class);
    }

    @Test
    void bothAdaptersReturnEquivalentSnapshotsForTrainingAccounts() {
        for (long id = 1; id <= 8; id++) {
            var external = accountDataPort.findAccount(id).orElseThrow();
            var database = databaseAdapter.findAccount(id).orElseThrow();
            assertThat(external.type()).isEqualTo(database.type());
            assertThat(external.status()).isEqualTo(database.status());
            assertThat(external.settlementCurrency()).isEqualTo(database.settlementCurrency());
            assertThat(external.holdings().keySet()).isEqualTo(database.holdings().keySet());
            database.holdings().forEach((asset, qty) ->
                    assertThat(external.availableQuantity(asset)).isEqualByComparingTo(qty));
        }
    }

    @Test
    void sameDecisionsAsWithTheDatabaseSource() throws Exception {
        Response rejected = check(createTransfer(1, 2, "USD", "1000"));
        assertThat(rejected.text("decision")).isEqualTo("INELIGIBLE");
        assertThat(reasonCodes(rejected)).containsExactly("INSUFFICIENT_FUNDS");
        assertThat(check(createTransfer(1, 2, "USD", "500")).text("decision")).isEqualTo("ELIGIBLE");
        assertThat(reasonCodes(check(createTransfer(6, 2, "USD", "5")))).containsExactly("SENDER_ACCOUNT_NOT_ACTIVE");
        assertThat(call(get("/api/metrics/account-source")).text("source")).startsWith("demo-external");
    }
}
