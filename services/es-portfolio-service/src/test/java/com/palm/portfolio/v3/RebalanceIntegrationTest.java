package com.palm.portfolio.v3;

import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.RebalanceEvaluated;
import com.palm.portfolio.rebalance.RebalanceListener;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RebalanceIntegrationTest extends V3Support {

    @Autowired
    RebalanceListener listener;

    /** Model "T-AAA 50 / T-BBB 45 / cash 5" on two fresh assets; returns the model id. */
    private long model(String suffix) throws Exception {
        security("T-AAA", "100");
        security("T-BBB", "50");
        String body = mvc.perform(post("/api/portfolio/models").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Test %s","cashTargetPct":5,
                         "allocations":[{"assetCode":"T-AAA","targetPct":50},{"assetCode":"t-bbb","targetPct":45}]}"""
                        .formatted(suffix)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.absoluteBandPp").value(5))
                .andExpect(jsonPath("$.relativeBandPct").value(25))
                .andExpect(jsonPath("$.allocations.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    /** 10 000 in T-AAA, 9 000 in T-BBB, 1 000 cash: exactly on the model. */
    private long accountOnModel(long modelId) throws Exception {
        long account = newAccount();
        position(account, "T-AAA", "100");
        position(account, "T-BBB", "180");
        position(account, "USD", "1000");
        mvc.perform(put("/api/portfolio/accounts/{id}/model", account).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelId\":" + modelId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelId").value(modelId));
        return account;
    }

    @Test
    void seedModelsAndAssignmentsExist() throws Exception {
        mvc.perform(get("/api/portfolio/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Balanced 60/40"))
                .andExpect(jsonPath("$[0].cashTargetPct").value(5))
                .andExpect(jsonPath("$[1].name").value("Growth"))
                .andExpect(jsonPath("$[1].allocations[?(@.assetCode=='NVDA')].targetPct", hasItem(20.0)));
        mvc.perform(get("/api/portfolio/accounts/14/drift"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelName").value("Balanced 60/40"))
                .andExpect(jsonPath("$.rebalanceRequired").value(true))     // all cash, nothing invested yet
                .andExpect(jsonPath("$.cash").value(100000));
        mvc.perform(get("/api/portfolio/accounts/{id}/drift", 999_998))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MODEL_NOT_ASSIGNED"));
    }

    @Test
    void modelTargetsMustAddUpToHundred() throws Exception {
        mvc.perform(post("/api/portfolio/models").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Broken","cashTargetPct":5,"allocations":[{"assetCode":"EDU-ACME","targetPct":90}]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MODEL"));
        mvc.perform(post("/api/portfolio/models").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Growth","cashTargetPct":5,"allocations":[{"assetCode":"EDU-ACME","targetPct":95}]}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MODEL_NAME_TAKEN"));
        mvc.perform(post("/api/portfolio/models").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Cash in allocations","cashTargetPct":5,"allocations":[{"assetCode":"USD","targetPct":95}]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MODEL"));
    }

    @Test
    void settledSecuritiesJournalTriggersEvaluationOfBothAccounts() throws Exception {
        long modelId = model("listener");
        long sender = accountOnModel(modelId);
        long receiver = accountOnModel(modelId);
        mvc.perform(get("/api/portfolio/accounts/{id}/drift", sender))
                .andExpect(jsonPath("$.rebalanceRequired").value(false))
                .andExpect(jsonPath("$.maxAbsoluteDriftPp").value(0));

        String ref = ref("ORD-JNLS");
        submit(ref, "JOURNAL_SECURITIES", sender, receiver, "T-AAA", "40");
        EventEnvelope settled = published(ref).get(1);
        listener.on(settled);
        listener.on(settled);                       // redelivery: evaluated once

        List<EventEnvelope> evaluated = published(ref).stream()
                .filter(e -> e.type().equals(RebalanceEvaluated.TYPE)).toList();
        assertThat(evaluated).hasSize(2);
        assertThat(routingKeys(ref)).containsExactly("transaction.pending", "transaction.settled",
                "portfolio.rebalance.required", "portfolio.rebalance.required");
        RebalanceEvaluated forSender = json.treeToValue(evaluated.get(0).payload(), RebalanceEvaluated.class);
        assertThat(forSender.accountId()).isEqualTo(sender);
        assertThat(forSender.rebalanceRequired()).isTrue();
        assertThat(forSender.trigger()).isEqualTo(ref);
        // sender: 6 000 T-AAA (37.5 %, target 50), 9 000 T-BBB (56.25 %, target 45), 1 000 cash
        assertThat(forSender.drifts()).filteredOn(d -> d.assetCode().equals("T-AAA")).singleElement()
                .satisfies(d -> {
                    assertThat(d.actualPct()).isEqualByComparingTo("37.5");
                    assertThat(d.driftPp()).isEqualByComparingTo("-12.5");
                    assertThat(d.outsideBand()).isTrue();
                });
        assertThat(forSender.proposal()).extracting(RebalanceEvaluated.ProposedTrade::side,
                        RebalanceEvaluated.ProposedTrade::assetCode)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("SELL", "T-BBB"),
                        org.assertj.core.groups.Tuple.tuple("BUY", "T-AAA"));

        mvc.perform(get("/api/portfolio/accounts/{id}/rebalance/evaluations", receiver))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].trigger").value(ref))
                .andExpect(jsonPath("$[0].rebalanceRequired").value(true));
    }

    @Test
    void proposalAndExecutionBringTheAccountBackInsideTheBands() throws Exception {
        long modelId = model("execute");
        long account = accountOnModel(modelId);
        position(account, "T-AAA", "60");               // drifted: 6 000 / 9 000 / 1 000 = 16 000
        position(account, "EDU-ACME", "1");             // outside the model → sold (125.50)

        mvc.perform(post("/api/portfolio/accounts/{id}/rebalance/proposal", account))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rebalanceRequired").value(true))
                .andExpect(jsonPath("$.trades[0].side").value("SELL"))
                .andExpect(jsonPath("$.trades[?(@.side=='SELL' && @.assetCode=='EDU-ACME')].quantity", hasItem(1)))
                .andExpect(jsonPath("$.trades[?(@.side=='BUY')].assetCode", hasItem("T-AAA")));

        mvc.perform(post("/api/portfolio/accounts/{id}/rebalance/execute", account))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batchRef").isNotEmpty())
                .andExpect(jsonPath("$.driftAfter.rebalanceRequired").value(false));
        assertThat(quantity(account, "EDU-ACME")).isEqualByComparingTo("0");
        assertThat(quantity(account, "T-AAA")).isGreaterThan(new java.math.BigDecimal("60"));
        assertThat(quantity(account, "USD")).isGreaterThanOrEqualTo(new java.math.BigDecimal("0"));
        mvc.perform(get("/api/portfolio/accounts/{id}/rebalance/evaluations", account))
                .andExpect(jsonPath("$[0].rebalanceRequired").value(false))
                .andExpect(jsonPath("$[0].trigger").value(org.hamcrest.Matchers.startsWith("RB-")));
    }
}
