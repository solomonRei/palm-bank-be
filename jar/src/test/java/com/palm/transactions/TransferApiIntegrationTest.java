package com.palm.transactions;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@SpringBootTest
@AutoConfigureMockMvc
class TransferApiIntegrationTest extends ApiTestSupport {

    /** The scenario from the project plan, on the Flyway training data (accounts 1 and 2). */
    @Test
    void planScenarioOnTrainingData() throws Exception {
        assertThat(balance(1, "USD")).isEqualByComparingTo("700");
        assertThat(balance(2, "USD")).isEqualByComparingTo("150");

        long tooMuch = createTransfer(1, 2, "USD", "1000");
        Response rejected = check(tooMuch);
        assertThat(rejected.status()).isEqualTo(200);
        assertThat(rejected.text("decision")).isEqualTo("INELIGIBLE");
        assertThat(reasonCodes(rejected)).containsExactly("INSUFFICIENT_FUNDS");

        long ok = createTransfer(1, 2, "USD", "500");
        Response accepted = check(ok);
        assertThat(accepted.text("decision")).isEqualTo("ELIGIBLE");
        assertThat(accepted.text("strategy")).isEqualTo("CashStrategy");
        assertThat(accepted.body().get("checkedAt").isNull()).isFalse();

        Response executed = execute(ok, null);
        assertThat(executed.status()).isEqualTo(200);
        assertThat(executed.text("status")).isEqualTo("COMPLETED");
        assertThat(executed.body().at("/settlement/processor").asText()).isEqualTo("CashProcessor");

        assertThat(balance(1, "USD")).isEqualByComparingTo("200");
        assertThat(balance(2, "USD")).isEqualByComparingTo("650");

        Response details = call(get("/api/transfers/" + ok));
        assertThat(details.text("status")).isEqualTo("COMPLETED");
        List<String> actions = new ArrayList<>();
        details.body().get("history").forEach(e -> actions.add(e.get("action").asText()));
        assertThat(actions).containsExactly("TRANSFER_EXECUTED", "ELIGIBILITY_CHECKED:ELIGIBLE", "TRANSFER_CREATED");
    }

    @Test
    void securityTransferUsesSecurityStrategyAndProcessor() throws Exception {
        long from = createAccount("BROKERAGE", "USD");
        long to = createAccount("CUSTODY", "USD");
        setPosition(from, "EDU-BOND", "10");

        long id = createTransfer(from, to, "EDU-BOND", "4");
        Response checked = check(id);
        assertThat(checked.text("decision")).isEqualTo("ELIGIBLE");
        assertThat(checked.text("strategy")).isEqualTo("SecurityStrategy");

        Response executed = execute(id, null);
        assertThat(executed.body().at("/settlement/processor").asText()).isEqualTo("SecurityProcessor");
        assertThat(balance(from, "EDU-BOND")).isEqualByComparingTo("6");
        assertThat(balance(to, "EDU-BOND")).isEqualByComparingTo("4");
    }

    @Test
    void fractionalSecurityQuantityIsRejected() throws Exception {
        long from = createAccount("BROKERAGE", "USD");
        long to = createAccount("BROKERAGE", "USD");
        setPosition(from, "EDU-ACME", "10");
        assertThat(reasonCodes(check(createTransfer(from, to, "EDU-ACME", "1.5"))))
                .containsExactly("FRACTIONAL_SECURITY_QUANTITY");
    }

    @Test
    void repeatedExecutionNeverMovesTwice() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long to = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "100");
        long id = createTransfer(from, to, "USD", "40");
        check(id);

        assertThat(execute(id, "key-1").status()).isEqualTo(200);

        Response replay = execute(id, "key-1");
        assertThat(replay.status()).isEqualTo(200);
        assertThat(replay.body().get("replayed").asBoolean()).isTrue();

        Response again = execute(id, null);
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.text("error")).contains("TRANSFER_ALREADY_EXECUTED");
        assertThat(execute(id, "other-key").status()).isEqualTo(409);

        assertThat(balance(from, "USD")).isEqualByComparingTo("60");
        assertThat(balance(to, "USD")).isEqualByComparingTo("40");

        Response recheck = check(id);
        assertThat(recheck.status()).isEqualTo(409);
    }

    @Test
    void executionRequiresEligibleStatus() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long to = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "10");

        long draft = createTransfer(from, to, "USD", "5");
        Response r = execute(draft, null);
        assertThat(r.status()).isEqualTo(409);
        assertThat(r.text("error")).contains("TRANSFER_NOT_ELIGIBLE");

        long ineligible = createTransfer(from, to, "USD", "50");
        check(ineligible);
        assertThat(execute(ineligible, null).status()).isEqualTo(409);
        assertThat(balance(from, "USD")).isEqualByComparingTo("10");
        assertThat(balance(to, "USD")).isEqualByComparingTo("0");
    }

    @Test
    void revalidationAtExecutionProtectsAgainstChangedBalances() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long to = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "100");
        long id = createTransfer(from, to, "USD", "80");
        assertThat(check(id).text("decision")).isEqualTo("ELIGIBLE");

        setPosition(from, "USD", "50"); // balance changed after the check
        Response r = execute(id, null);
        assertThat(r.status()).isEqualTo(409);
        assertThat(r.body().get("executed").asBoolean()).isFalse();
        assertThat(r.text("status")).isEqualTo("INELIGIBLE");
        assertThat(r.body().at("/revalidation/reasons/0/code").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(balance(from, "USD")).isEqualByComparingTo("50");
        assertThat(balance(to, "USD")).isEqualByComparingTo("0");

        // test data changed again: INELIGIBLE -> ELIGIBLE -> COMPLETED
        setPosition(from, "USD", "100");
        assertThat(check(id).text("decision")).isEqualTo("ELIGIBLE");
        assertThat(execute(id, null).status()).isEqualTo(200);
        assertThat(balance(from, "USD")).isEqualByComparingTo("20");
        assertThat(balance(to, "USD")).isEqualByComparingTo("80");
    }

    @Test
    void businessRuleViolationsAreExplained() throws Exception {
        long usd = createAccount("CURRENT", "USD");
        long eur = createAccount("CURRENT", "EUR");
        long closed = createAccount("CURRENT", "USD");
        setPosition(usd, "USD", "100");
        setPosition(eur, "EUR", "100");
        call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/accounts/" + closed + "/status")
                .contentType("application/json").content("{\"status\":\"CLOSED\"}"));

        assertThat(reasonCodes(check(createTransfer(usd, usd, "USD", "5")))).containsExactly("SAME_ACCOUNT");
        assertThat(reasonCodes(check(createTransfer(usd, closed, "USD", "5")))).containsExactly("RECEIVER_ACCOUNT_NOT_ACTIVE");
        assertThat(reasonCodes(check(createTransfer(usd, eur, "USD", "5")))).containsExactly("CURRENCY_MISMATCH");
        assertThat(reasonCodes(check(createTransfer(usd, eur, "USD", "0")))).contains("NON_POSITIVE_AMOUNT");
        assertThat(reasonCodes(check(createTransfer(usd, eur, "USD", "-1")))).contains("NON_POSITIVE_AMOUNT");
        assertThat(reasonCodes(check(createTransfer(usd, eur, "GOLD", "1")))).containsExactly("UNKNOWN_ASSET");
        assertThat(reasonCodes(check(createTransfer(usd, 999_999, "USD", "1")))).containsExactly("RECEIVER_ACCOUNT_NOT_FOUND");
        assertThat(reasonCodes(check(createTransfer(usd, eur, "USD", "1.005")))).contains("PRECISION_EXCEEDED");
    }

    @Test
    void technicalErrorsMapTo400And404() throws Exception {
        assertThat(postJson("/api/transfers", "{\"fromAccountId\":1}").status()).isEqualTo(400);
        assertThat(postJson("/api/transfers",
                "{\"fromAccountId\":1,\"toAccountId\":2,\"assetCode\":\"USD\",\"quantity\":1.12345}").status()).isEqualTo(400);
        assertThat(postJson("/api/transfers", "not json").status()).isEqualTo(400);
        assertThat(call(get("/api/transfers/987654")).status()).isEqualTo(404);
        assertThat(check(987654).status()).isEqualTo(404);
        assertThat(execute(987654, null).status()).isEqualTo(404);
        assertThat(call(get("/api/accounts/987654")).status()).isEqualTo(404);
        assertThat(call(get("/api/transfers?status=WRONG")).status()).isEqualTo(400);
    }

    @Test
    void templateCopyCreatesNewRequestAndKeepsTemplate() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long b = createAccount("CURRENT", "USD");
        long c = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "1000");
        Response template = postJson("/api/transfer-templates", "{\"name\":\"Payroll\",\"fromAccountId\":" + from
                + ",\"assetCode\":\"USD\",\"quantity\":100,\"instructions\":[\"training\"]}");
        assertThat(template.status()).isEqualTo(201);
        long templateId = template.body().get("id").asLong();

        Response first = postJson("/api/transfer-templates/" + templateId + "/copy",
                "{\"toAccountId\":" + b + ",\"additionalInstruction\":\"for B\"}");
        Response second = postJson("/api/transfer-templates/" + templateId + "/copy",
                "{\"toAccountId\":" + c + ",\"quantity\":30}");
        assertThat(first.status()).isEqualTo(201);
        assertThat(first.body().get("templateId").asLong()).isEqualTo(templateId);
        assertThat(first.text("status")).isEqualTo("DRAFT");
        assertThat(first.body().get("id").asLong()).isNotEqualTo(second.body().get("id").asLong());

        JsonNode original = call(get("/api/transfer-templates/" + templateId)).body();
        assertThat(original.get("toAccountId").isNull()).isTrue();
        assertThat(original.get("quantity").decimalValue()).isEqualByComparingTo("100");
        assertThat(original.get("instructions")).hasSize(1);

        JsonNode firstNow = call(get("/api/transfers/" + first.body().get("id").asLong())).body();
        assertThat(firstNow.get("quantity").decimalValue()).isEqualByComparingTo("100");
        assertThat(firstNow.get("instructions")).hasSize(2);
        assertThat(second.body().get("quantity").decimalValue()).isEqualByComparingTo("30");

        long fromTemplate = first.body().get("id").asLong();
        assertThat(check(fromTemplate).text("decision")).isEqualTo("ELIGIBLE");
        assertThat(execute(fromTemplate, null).status()).isEqualTo(200);
    }

    @Test
    void decoratorAndStatisticsCountEveryCheck() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long to = createAccount("CURRENT", "USD");
        long id = createTransfer(from, to, "USD", "1");

        long callsBefore = call(get("/api/metrics/account-source")).body().get("calls").asLong();
        long checksBefore = call(get("/api/metrics/transfer-statistics")).body().get("eligibilityChecks").asLong();
        check(id);
        check(id);
        JsonNode metrics = call(get("/api/metrics/account-source")).body();
        assertThat(metrics.get("calls").asLong()).isEqualTo(callsBefore + 4); // sender + receiver per check
        assertThat(metrics.get("source").asText()).startsWith("database");
        assertThat(call(get("/api/metrics/transfer-statistics")).body().get("eligibilityChecks").asLong())
                .isEqualTo(checksBefore + 2);

        JsonNode audit = call(get("/api/audit-events?transferId=" + id)).body();
        assertThat(audit).hasSize(3);
        assertThat(audit.get(0).get("action").asText()).isEqualTo("ELIGIBILITY_CHECKED:INELIGIBLE");
    }

    @Test
    void historyCanBeFilteredByStatus() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long to = createAccount("CURRENT", "USD");
        long id = createTransfer(from, to, "USD", "1");
        check(id);
        JsonNode ineligible = call(get("/api/transfers?status=INELIGIBLE")).body();
        assertThat(ineligible.findValuesAsText("status")).containsOnly("INELIGIBLE");
        assertThat(ineligible.findValues("id").stream().map(JsonNode::asLong)).contains(id);
    }
}
