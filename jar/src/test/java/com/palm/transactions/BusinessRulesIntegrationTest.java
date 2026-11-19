package com.palm.transactions;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Business rules v2 end-to-end: approval (four eyes), daily limit, duplicates, frozen accounts, suspended assets. */
@SpringBootTest
@AutoConfigureMockMvc
class BusinessRulesIntegrationTest extends ApiTestSupport {

    @Test
    void largeTransferNeedsApprovalBySecondOperator() throws Exception {
        long from = createAccount("BROKERAGE", "USD");
        long to = createAccount("BROKERAGE", "USD");
        setPosition(from, "USD", "10000");
        long id = createTransfer(from, to, "USD", "3500", "op-anna");

        Response checked = check(id);
        assertThat(checked.text("decision")).isEqualTo("ELIGIBLE");
        assertThat(checked.body().get("approvalRequired").asBoolean()).isTrue();
        assertThat(checked.body().at("/conditions/0/code").asText()).isEqualTo("APPROVAL_REQUIRED");

        Response notApproved = execute(id, null);
        assertThat(notApproved.status()).isEqualTo(409);
        assertThat(notApproved.text("error")).contains("APPROVAL_REQUIRED");

        Response selfApproval = postJson("/api/transfers/" + id + "/approve", "{\"approvedBy\":\"op-anna\"}");
        assertThat(selfApproval.status()).isEqualTo(409);
        assertThat(selfApproval.text("error")).contains("FOUR_EYES_VIOLATION");

        Response approved = postJson("/api/transfers/" + id + "/approve", "{\"approvedBy\":\"op-boris\"}");
        assertThat(approved.status()).isEqualTo(200);
        assertThat(approved.text("approvedBy")).isEqualTo("op-boris");

        assertThat(execute(id, null).status()).isEqualTo(200);
        assertThat(balance(from, "USD")).isEqualByComparingTo("6500");

        var actions = call(get("/api/audit-events?transferId=" + id)).body().findValuesAsText("action");
        assertThat(actions).contains("TRANSFER_APPROVED", "TRANSFER_EXECUTED");
    }

    @Test
    void smallTransferCannotBeApproved() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long to = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "100");
        long id = createTransfer(from, to, "USD", "10");
        check(id);
        assertThat(postJson("/api/transfers/" + id + "/approve", "{\"approvedBy\":\"op-boris\"}").status()).isEqualTo(409);
        assertThat(postJson("/api/transfers/" + id + "/approve", "{}").status()).isEqualTo(400);
    }

    @Test
    void dailyLimitOfCurrentAccount() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long a = createAccount("CURRENT", "USD");
        long b = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "9000");

        long first = createTransfer(from, a, "USD", "2900");
        check(first);
        assertThat(execute(first, null).status()).isEqualTo(200);

        Response second = check(createTransfer(from, b, "USD", "2900")); // 5800 > 5000 today
        assertThat(reasonCodes(second)).containsExactly("DAILY_LIMIT_EXCEEDED");
        assertThat(check(createTransfer(from, b, "USD", "2100")).text("decision")).isEqualTo("ELIGIBLE"); // exactly 5000
    }

    @Test
    void identicalTransferRightAfterExecutionIsADuplicate() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long to = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "100");
        long first = createTransfer(from, to, "USD", "10");
        check(first);
        execute(first, null);

        Response again = check(createTransfer(from, to, "USD", "10.00"));
        assertThat(reasonCodes(again)).containsExactly("DUPLICATE_TRANSFER");
        assertThat(check(createTransfer(from, to, "USD", "11")).text("decision")).isEqualTo("ELIGIBLE");
    }

    @Test
    void frozenAccountReceivesButDoesNotSend() throws Exception {
        long active = createAccount("CURRENT", "USD");
        long frozen = createAccount("CURRENT", "USD");
        setPosition(active, "USD", "100");
        setPosition(frozen, "USD", "100");
        call(put("/api/accounts/" + frozen + "/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"FROZEN\"}"));

        long incoming = createTransfer(active, frozen, "USD", "10");
        assertThat(check(incoming).text("decision")).isEqualTo("ELIGIBLE");
        assertThat(execute(incoming, null).status()).isEqualTo(200);
        assertThat(reasonCodes(check(createTransfer(frozen, active, "USD", "10")))).containsExactly("SENDER_ACCOUNT_NOT_ACTIVE");
    }

    @Test
    void suspendedAssetFromTrainingDataAndViaApi() throws Exception {
        assertThat(reasonCodes(check(createTransfer(3, 4, "EDU-HALT", "1")))).containsExactly("ASSET_SUSPENDED");

        long from = createAccount("BROKERAGE", "USD");
        long to = createAccount("BROKERAGE", "USD");
        setPosition(from, "EDU-BOND", "5");
        long id = createTransfer(from, to, "EDU-BOND", "1");
        try {
            call(put("/api/assets/EDU-BOND/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"));
            assertThat(reasonCodes(check(id))).containsExactly("ASSET_SUSPENDED");
        } finally {
            call(put("/api/assets/EDU-BOND/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"));
        }
        assertThat(check(id).text("decision")).isEqualTo("ELIGIBLE");
    }
}
