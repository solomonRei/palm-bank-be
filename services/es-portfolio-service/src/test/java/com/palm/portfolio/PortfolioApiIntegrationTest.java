package com.palm.portfolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PortfolioApiIntegrationTest {

    /** Fresh account ids per test, so tests never share positions with the seed data or each other. */
    private static final AtomicLong ACCOUNTS = new AtomicLong(5000);

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    @Test
    void listsAssetsIncludingRestrictedAndSuspended() throws Exception {
        mvc.perform(get("/api/portfolio/assets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.code=='EDU-LOCK')].status", hasItem("RESTRICTED")))
                .andExpect(jsonPath("$[?(@.code=='EDU-HALT')].status", hasItem("SUSPENDED")))
                .andExpect(jsonPath("$[?(@.code=='EDU-ACME')].lastPrice", hasItem(125.5)));
        mvc.perform(get("/api/portfolio/assets/NOPE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_FOUND"));
    }

    @Test
    void upsertsAssetWithPrice() throws Exception {
        mvc.perform(put("/api/portfolio/assets/AAPL").contentType(MediaType.APPLICATION_JSON).content("""
                        {"type":"SECURITY","name":"Apple Inc.","currency":"usd","quantityScale":0,
                         "lastPrice":350.95,"priceAsOf":"2026-12-02T21:00:01Z"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currency").value("USD"));
        mvc.perform(put("/api/portfolio/assets/AAPL").contentType(MediaType.APPLICATION_JSON).content("""
                        {"type":"SECURITY","name":"Apple Inc.","currency":"USD","quantityScale":0,"lastPrice":351.10}"""))
                .andExpect(status().isOk());
        mvc.perform(get("/api/portfolio/assets/AAPL"))
                .andExpect(jsonPath("$.lastPrice").value(351.1))
                .andExpect(jsonPath("$.priceAsOf").value("2026-12-02T21:00:01Z"));
    }

    @Test
    void positionsAndValuationOfSeedAccount() throws Exception {
        mvc.perform(get("/api/portfolio/accounts/3/positions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.assetCode=='EDU-ACME')].marketValue", hasItem(18825.0)));
        // 20000 USD + 150 x 125.50 = 38825.00
        mvc.perform(get("/api/portfolio/accounts/3/valuation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(3))
                .andExpect(jsonPath("$.totalsByCurrency.USD").value(38825.0));
        mvc.perform(get("/api/portfolio/accounts/999999/positions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void settlementMovesAssetAndReportsBalances() throws Exception {
        long from = account("USD", "1000"), to = account("USD", "50");
        settle("TR-happy", from, to, "USD", "250.50", "STANDARD")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replayed").value(false))
                .andExpect(jsonPath("$.fromBalanceAfter").value(749.5))
                .andExpect(jsonPath("$.toBalanceAfter").value(300.5))
                .andExpect(jsonPath("$.category").value("STANDARD"));
        assertThat(quantity(from, "USD")).isEqualByComparingTo("749.50");
        mvc.perform(get("/api/portfolio/settlements/TR-happy")).andExpect(jsonPath("$.quantity").value(250.5));
        mvc.perform(get("/api/portfolio/settlements").param("accountId", String.valueOf(to)))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void sameRefSameParamsIsReplayed() throws Exception {
        long from = account("USD", "100"), to = account("USD", "0");
        settle("TR-replay", from, to, "USD", "40", null).andExpect(status().isCreated());
        settle("TR-replay", from, to, "USD", "40", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true))
                .andExpect(jsonPath("$.fromBalanceAfter").value(60));
        assertThat(quantity(from, "USD")).isEqualByComparingTo("60");
    }

    @Test
    void sameRefDifferentParamsIsConflict() throws Exception {
        long from = account("USD", "100"), to = account("USD", "0");
        settle("TR-conflict", from, to, "USD", "10", null).andExpect(status().isCreated());
        settle("TR-conflict", from, to, "USD", "11", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETTLEMENT_CONFLICT"));
    }

    @Test
    void insufficientFundsIsConflictWithCode() throws Exception {
        long from = account("USD", "10"), to = account("USD", "0");
        settle("TR-nsf", from, to, "USD", "10.01", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"))
                .andExpect(jsonPath("$.path").value("/api/portfolio/settlements"));
        assertThat(quantity(from, "USD")).isEqualByComparingTo("10");
    }

    @Test
    void suspendedAndRestrictedAssetsCannotBeSettled() throws Exception {
        settle("TR-halt", 10, 11, "EDU-HALT", "1", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_TRANSFERABLE"));
        settle("TR-lock", 10, 11, "EDU-LOCK", "1", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSET_NOT_TRANSFERABLE"));
    }

    @Test
    void receiverPositionIsCreated() throws Exception {
        long from = account("EDU-BOND", "5"), to = ACCOUNTS.incrementAndGet();
        settle("TR-new-pos", from, to, "EDU-BOND", "2", "IRA_TRANSFER")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.toBalanceAfter").value(2));
        assertThat(quantity(to, "EDU-BOND")).isEqualByComparingTo("2");
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        long from = account("EDU-BOND", "5"), to = account("EDU-BOND", "0");
        settle("TR-frac", from, to, "EDU-BOND", "1.5", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        settle("TR-cents", from, to, "USD", "1.001", null).andExpect(status().isBadRequest());
        settle("TR-self", from, from, "EDU-BOND", "1", null).andExpect(status().isBadRequest());
        settle("TR-zero", from, to, "EDU-BOND", "0", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        settle("TR-cat", from, to, "EDU-BOND", "1", "GIFT").andExpect(status().isBadRequest());
        settle("TR-unknown", from, to, "NOPE", "1", null).andExpect(status().isNotFound());
        mvc.perform(get("/api/portfolio/settlements/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SETTLEMENT_NOT_FOUND"));
    }

    @Test
    void assetStatusCanBeChanged() throws Exception {
        mvc.perform(put("/api/portfolio/assets/EUR/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        mvc.perform(put("/api/portfolio/assets/EUR/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    // ---------- helpers ----------

    private long account(String assetCode, String quantity) throws Exception {
        long id = ACCOUNTS.incrementAndGet();
        mvc.perform(put("/api/portfolio/accounts/{id}/positions/{asset}", id, assetCode)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":" + quantity + "}"))
                .andExpect(status().isOk());
        return id;
    }

    private org.springframework.test.web.servlet.ResultActions settle(String ref, long from, long to, String asset,
                                                                      String quantity, String category) throws Exception {
        String body = "{\"transferRef\":\"%s\",\"fromAccountId\":%d,\"toAccountId\":%d,\"assetCode\":\"%s\",\"quantity\":%s%s}"
                .formatted(ref, from, to, asset, quantity, category == null ? "" : ",\"category\":\"" + category + "\"");
        return mvc.perform(post("/api/portfolio/settlements").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private BigDecimal quantity(long accountId, String assetCode) throws Exception {
        MvcResult result = mvc.perform(get("/api/portfolio/accounts/{id}/positions", accountId)).andReturn();
        for (JsonNode p : json.readTree(result.getResponse().getContentAsString())) {
            if (p.get("assetCode").asText().equals(assetCode)) {
                return p.get("quantity").decimalValue();
            }
        }
        return BigDecimal.ZERO;
    }
}
