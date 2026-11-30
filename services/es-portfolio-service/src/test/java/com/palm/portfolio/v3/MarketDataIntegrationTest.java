package com.palm.portfolio.v3;

import com.palm.messaging.EventEnvelope;
import com.palm.messaging.Topology;
import com.palm.portfolio.market.MarketSessionCalculator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MarketDataIntegrationTest extends V3Support {

    @Autowired
    MarketSessionCalculator sessions;

    private static final String TWO_BARS = """
            [{"date":"2026-11-27","open":88,"high":91,"low":87,"close":90,"volume":1000},
             {"date":"2026-11-30","open":90,"high":96,"low":89.5,"close":95,"adjClose":95,"volume":1500}]""";

    @Test
    void barsUpsertMovesEodCloseAndPreviousCloseAndQuoteShowsTheChange() throws Exception {
        security("T-BARS", "100");
        mvc.perform(put("/api/portfolio/market/bars/T-BARS").contentType(MediaType.APPLICATION_JSON).content(TWO_BARS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eodClose").value(95))
                .andExpect(jsonPath("$.eodDate").value("2026-11-30"))
                .andExpect(jsonPath("$.previousClose").value(90));
        // re-upload of one bar is an upsert, not a duplicate
        mvc.perform(put("/api/portfolio/market/bars/T-BARS").contentType(MediaType.APPLICATION_JSON).content("""
                        [{"date":"2026-11-30","open":90,"high":97,"low":89.5,"close":96,"volume":1600}]"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eodClose").value(96));

        mvc.perform(get("/api/portfolio/market/bars/T-BARS").param("from", "2026-11-01").param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].date").value("2026-11-27"))
                .andExpect(jsonPath("$[1].close").value(96))
                .andExpect(jsonPath("$[1].adjClose").value(96))
                .andExpect(jsonPath("$[1].volume").value(1600));

        mvc.perform(get("/api/portfolio/market/quotes/T-BARS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastPrice").value(100.0))
                .andExpect(jsonPath("$.previousClose").value(90))
                .andExpect(jsonPath("$.change").value(10))
                .andExpect(jsonPath("$.changePct").value(11.11))
                .andExpect(jsonPath("$.session").value(sessions.sessionAt(java.time.Instant.now()).name()))
                .andExpect(jsonPath("$.currency").value("USD"));
        mvc.perform(get("/api/portfolio/market/quotes").param("codes", "T-BARS,edu-halt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].session").value("HALTED"));
        mvc.perform(get("/api/portfolio/assets/T-BARS"))
                .andExpect(jsonPath("$.exchange").value("EDU"))
                .andExpect(jsonPath("$.eodClose").value(96));
    }

    @Test
    void invalidBarsAreRejected() throws Exception {
        security("T-BAD", "10");
        mvc.perform(put("/api/portfolio/market/bars/T-BAD").contentType(MediaType.APPLICATION_JSON).content("""
                        [{"date":"2026-11-30","open":10,"high":9,"low":11,"close":10}]"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(put("/api/portfolio/market/bars/T-BAD").contentType(MediaType.APPLICATION_JSON).content("""
                        [{"date":"2026-11-30","open":10,"high":11,"low":9}]"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(put("/api/portfolio/market/bars/NOPE").contentType(MediaType.APPLICATION_JSON).content(TWO_BARS))
                .andExpect(status().isNotFound());
    }

    @Test
    void valuationUsesEodCloseByDefaultAndLastPriceOnRequest() throws Exception {
        security("T-VAL", "100");
        mvc.perform(put("/api/portfolio/market/bars/T-VAL").contentType(MediaType.APPLICATION_JSON).content(TWO_BARS))
                .andExpect(status().isOk());
        long account = newAccount();
        position(account, "T-VAL", "10");
        position(account, "USD", "50");

        mvc.perform(get("/api/portfolio/accounts/{id}/valuation", account))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priceBasis").value("EOD"))
                .andExpect(jsonPath("$.totalsByCurrency.USD").value(1000.0))
                .andExpect(jsonPath("$.positions[?(@.assetCode=='T-VAL')].price").value(95.0))
                .andExpect(jsonPath("$.positions[?(@.assetCode=='T-VAL')].priceDate").value("2026-11-30"))
                .andExpect(jsonPath("$.positions[?(@.assetCode=='T-VAL')].lastPrice").value(100.0));
        mvc.perform(get("/api/portfolio/accounts/{id}/valuation", account).param("priceBasis", "LAST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priceBasis").value("LAST"))
                .andExpect(jsonPath("$.totalsByCurrency.USD").value(1050.0))
                .andExpect(jsonPath("$.positions[?(@.assetCode=='T-VAL')].priceDate").value("2026-12-02"));
        mvc.perform(get("/api/portfolio/accounts/{id}/valuation", account).param("priceBasis", "MID"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void eodCloseStampsTodayAndPublishesMarketEod() throws Exception {
        security("T-EOD", "42.5");
        mvc.perform(post("/api/portfolio/market/eod/close"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eodDate").value(sessions.tradingDate().toString()))
                .andExpect(jsonPath("$.closes[?(@.code=='T-EOD')].eodClose").value(42.5));
        mvc.perform(get("/api/portfolio/market/quotes/T-EOD"))
                .andExpect(jsonPath("$.eodClose").value(42.5))
                .andExpect(jsonPath("$.eodDate").value(sessions.tradingDate().toString()));
        mvc.perform(get("/api/portfolio/market/bars/T-EOD"))
                .andExpect(jsonPath("$[0].close").value(42.5));

        EventEnvelope eod = published("EOD-" + sessions.tradingDate()).get(0);
        assertThat(eod.type()).isEqualTo("MarketEodPublished");
        assertThat(routingKeys("EOD-" + sessions.tradingDate())).contains(Topology.RK_MARKET_EOD);
    }
}
