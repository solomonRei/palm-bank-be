package com.palm.iam;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.messaging.outbox.OutboxMessage;
import com.palm.messaging.outbox.OutboxRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** v3 money movement in IAM: profiles, ACH bank relationships, account configuration, outbox events. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class MoneyMovementIntegrationTest {

    private static final String FULL_NUMBER = "000123456789";

    @Autowired
    MockMvc mvc;

    @Autowired
    OutboxRepository outbox;

    @Autowired
    ObjectMapper json;

    private ResultActions post(String url, String body) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions patch(String url, String body) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.patch(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String bank(String owner, String routing, String number) {
        return "{\"accountOwnerName\":\"" + owner + "\",\"bankName\":\"Demo Federal Bank\",\"routingNumber\":\""
                + routing + "\",\"accountNumber\":\"" + number + "\",\"bankAccountType\":\"CHECKING\",\"nickname\":\"Main\"}";
    }

    private List<OutboxMessage> rows(String routingKey) {
        return outbox.findAll().stream().filter(m -> m.getRoutingKey().equals(routingKey)).toList();
    }

    private JsonNode payload(OutboxMessage m) throws Exception {
        return json.readTree(m.getBody()).get("payload");
    }

    // ---------- bank relationships ----------

    @Test
    void validRoutingNumberCreatesPendingRelationshipAndPublishesIt() throws Exception {
        post("/api/iam/accounts/8/bank-relationships", bank("Mihail Gavrilița", "021000021", FULL_NUMBER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.accountId").value(8))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.ownerNameMatches").value(true))
                .andExpect(jsonPath("$.routingNumber").value("021000021"))
                .andExpect(jsonPath("$.accountNumberLast4").value("6789"))
                .andExpect(jsonPath("$.bankAccountType").value("CHECKING"))
                .andExpect(jsonPath("$.verificationAttempts").value(0))
                .andExpect(jsonPath("$.approvedAt").value(nullValue()))
                .andExpect(jsonPath("$.accountNumber").doesNotExist());
        List<OutboxMessage> pending = rows("iam.bank-relationship.pending");
        assertThat(pending).hasSize(1);
        assertThat(pending.get(0).getType()).isEqualTo("BankRelationshipChanged");
        assertThat(pending.get(0).getExchange()).isEqualTo("palm.events");
        assertThat(payload(pending.get(0)).get("accountLast4").asText()).isEqualTo("6789");
        assertThat(pending.get(0).getBody()).doesNotContain(FULL_NUMBER);
    }

    @Test
    void invalidRoutingNumberOrAccountNumberIsRejectedWith400() throws Exception {
        post("/api/iam/accounts/8/bank-relationships", bank("Mihail Gavrilița", "021000022", FULL_NUMBER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ROUTING_NUMBER"));
        post("/api/iam/accounts/8/bank-relationships", bank("Mihail Gavrilița", "12345", FULL_NUMBER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ROUTING_NUMBER"));
        post("/api/iam/accounts/8/bank-relationships", bank("Mihail Gavrilița", "021000021", "12ab"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        post("/api/iam/accounts/999/bank-relationships", bank("Mihail Gavrilița", "021000021", FULL_NUMBER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
        assertThat(outbox.count()).isZero();
    }

    @Test
    void fullAccountNumberNeverAppearsInAnyResponse() throws Exception {
        String created = post("/api/iam/accounts/8/bank-relationships", bank("Mihail Gavrilița", "011000015", FULL_NUMBER))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String one = mvc.perform(get("/api/iam/bank-relationships/100")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String list = mvc.perform(get("/api/iam/accounts/8/bank-relationships")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String canceled = mvc.perform(delete("/api/iam/bank-relationships/100")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        for (String body : List.of(created, one, list, canceled)) {
            assertThat(body).doesNotContain(FULL_NUMBER).doesNotContain("accountNumber\"").contains("\"6789\"");
        }
        // seeded relationships are masked too
        mvc.perform(get("/api/iam/accounts/1/bank-relationships"))
                .andExpect(jsonPath("$[0].accountNumberLast4").value("6789"))
                .andExpect(jsonPath("$[0].accountNumber").doesNotExist());
    }

    @Test
    void ownerNameIsMatchedIgnoringCaseAndSpacesOtherwiseRejected() throws Exception {
        post("/api/iam/accounts/14/bank-relationships", bank("Edu Holdings LLC", "011000015", FULL_NUMBER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.ownerNameMatches").value(false));
        assertThat(rows("iam.bank-relationship.rejected")).hasSize(1);
        assertThat(payload(rows("iam.bank-relationship.rejected").get(0)).get("previousStatus").isNull()).isTrue();
        // a rejected relationship is not active: the real owner can still link a bank
        post("/api/iam/accounts/14/bank-relationships", bank("  viorel   BOSTAN ", "011000015", FULL_NUMBER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.ownerNameMatches").value(true))
                .andExpect(jsonPath("$.accountOwnerName").value("viorel BOSTAN"));
        // a custodian is not a beneficial owner of the UTMA account; the minor is
        post("/api/iam/accounts/9/bank-relationships", bank("Boris Client-B", "011000015", FULL_NUMBER))
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void secondActiveRelationshipIsAConflictUntilTheFirstIsCanceled() throws Exception {
        post("/api/iam/accounts/1/bank-relationships", bank("Valentina Astafi", "011000015", FULL_NUMBER))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BANK_RELATIONSHIP_EXISTS"))
                .andExpect(jsonPath("$.message").value("The account already has an active relationship"));
        post("/api/iam/accounts/2/bank-relationships", bank("Boris Client-B", "011000015", FULL_NUMBER))
                .andExpect(status().isConflict())   // PENDING is active too
                .andExpect(jsonPath("$.code").value("BANK_RELATIONSHIP_EXISTS"));
        mvc.perform(delete("/api/iam/bank-relationships/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELED"));
        assertThat(rows("iam.bank-relationship.canceled")).hasSize(1);
        assertThat(payload(rows("iam.bank-relationship.canceled").get(0)).get("previousStatus").asText()).isEqualTo("APPROVED");
        mvc.perform(delete("/api/iam/bank-relationships/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
        post("/api/iam/accounts/1/bank-relationships", bank("Valentina Astafi", "011000015", FULL_NUMBER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void threeWrongMicroDepositAttemptsRejectTheRelationship() throws Exception {
        for (int i = 1; i <= 2; i++) {
            post("/api/iam/bank-relationships/5/verify", "{\"amounts\":[0.01,0.02]}")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("VERIFICATION_FAILED"))
                    .andExpect(jsonPath("$.message", containsString((3 - i) + " attempt(s) left")));
        }
        mvc.perform(get("/api/iam/bank-relationships/5"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.verificationAttempts").value(2));
        post("/api/iam/bank-relationships/5/verify", "{\"amounts\":[0.01,0.02]}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERIFICATION_FAILED"))
                .andExpect(jsonPath("$.message", containsString("rejected")));
        mvc.perform(get("/api/iam/bank-relationships/5"))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.verificationAttempts").value(3));
        assertThat(rows("iam.bank-relationship.rejected")).hasSize(1);
        // even the right amounts no longer help
        post("/api/iam/bank-relationships/5/verify", "{\"amounts\":[0.17,0.27]}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
    }

    @Test
    void rightMicroDepositAmountsInAnyOrderApproveAndPublishApproved() throws Exception {
        mvc.perform(get("/api/iam/bank-relationships/5/sandbox/micro-deposits"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amounts", contains(0.17, 0.27)));
        post("/api/iam/bank-relationships/5/verify", "{\"amounts\":[0.27,0.170]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.approvedAt", notNullValue()))
                .andExpect(jsonPath("$.verificationAttempts").value(1));
        List<OutboxMessage> approved = rows("iam.bank-relationship.approved");
        assertThat(approved).hasSize(1);
        JsonNode p = payload(approved.get(0));
        assertThat(p.get("relationshipId").asLong()).isEqualTo(5);
        assertThat(p.get("accountId").asLong()).isEqualTo(2);
        assertThat(p.get("status").asText()).isEqualTo("APPROVED");
        assertThat(p.get("previousStatus").asText()).isEqualTo("PENDING");
        assertThat(approved.get(0).getPublishedAt()).isNull();   // relay disabled in tests
        post("/api/iam/bank-relationships/5/verify", "{\"amounts\":[0.27,0.17]}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"));
        mvc.perform(get("/api/iam/bank-relationships/777")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BANK_RELATIONSHIP_NOT_FOUND"));
    }

    @Test
    void seededRelationshipsMatchTheDemoTable() throws Exception {
        String approvedAt = json.readTree(mvc.perform(get("/api/iam/bank-relationships/2"))
                .andExpect(jsonPath("$.accountId").value(3))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andReturn().getResponse().getContentAsString()).get("approvedAt").asText();
        Duration age = Duration.between(Instant.parse(approvedAt), Instant.now());
        assertThat(age).isBetween(Duration.ofHours(47), Duration.ofHours(49));
        mvc.perform(get("/api/iam/bank-relationships/1"))
                .andExpect(jsonPath("$.approvedAt").value("2026-09-01T00:00:00Z"));
        mvc.perform(get("/api/iam/bank-relationships/6"))
                .andExpect(jsonPath("$.accountId").value(14))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.ownerNameMatches").value(false));
        mvc.perform(get("/api/iam/bank-relationships/7"))
                .andExpect(jsonPath("$.accountId").value(5))
                .andExpect(jsonPath("$.approvedAt").value("2025-02-02T00:00:00Z"));
        mvc.perform(get("/api/iam/accounts/2/bank-relationships"))
                .andExpect(jsonPath("$[*].status", contains("PENDING")));
    }

    // ---------- profile ----------

    @Test
    void seededProfilesExposeContactsAndNotificationPreferences() throws Exception {
        mvc.perform(get("/api/iam/parties/1/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.partyId").value(1))
                .andExpect(jsonPath("$.givenName").value("Valentina"))
                .andExpect(jsonPath("$.familyName").value("Astafi"))
                .andExpect(jsonPath("$.email").value("client-a@example.test"))
                .andExpect(jsonPath("$.phone").value("+1-555-0101"))
                .andExpect(jsonPath("$.address.city").value("Austin"))
                .andExpect(jsonPath("$.address.country").value("USA"))
                .andExpect(jsonPath("$.taxIdType").value("SSN"))
                .andExpect(jsonPath("$.taxIdLast4").value("0101"))
                .andExpect(jsonPath("$.riskTolerance").value("MEDIUM"))
                .andExpect(jsonPath("$.investmentObjective").value("GROWTH"))
                .andExpect(jsonPath("$.notificationPreferences.channels", contains("EMAIL", "PUSH")))
                .andExpect(jsonPath("$.notificationPreferences.mutedAlertTypes", hasSize(0)))
                .andExpect(jsonPath("$.updatedAt").value("2026-12-03T10:00:00Z"));
        mvc.perform(get("/api/iam/parties/7/profile"))
                .andExpect(jsonPath("$.givenName").value("Edu-Trust"))
                .andExpect(jsonPath("$.familyName").value(""))
                .andExpect(jsonPath("$.taxIdType").value("EIN"));
        mvc.perform(get("/api/iam/parties/6/profile"))
                .andExpect(jsonPath("$.givenName").value("Felix"));
        mvc.perform(get("/api/iam/parties/99/profile"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARTY_NOT_FOUND"));
    }

    @Test
    void changingEmailPublishesProfileChangedButSuitabilityChangesDoNot() throws Exception {
        patch("/api/iam/parties/1/profile", "{\"riskTolerance\":\"HIGH\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riskTolerance").value("HIGH"))
                .andExpect(jsonPath("$.email").value("client-a@example.test"));
        assertThat(rows("iam.profile.changed")).isEmpty();

        patch("/api/iam/parties/1/profile", "{\"email\":\"anna.new@example.test\",\"address\":{\"city\":\"Dallas\"}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("anna.new@example.test"))
                .andExpect(jsonPath("$.address.city").value("Dallas"))
                .andExpect(jsonPath("$.address.street").value("1 Demo St"))
                .andExpect(jsonPath("$.phone").value("+1-555-0101"));
        List<OutboxMessage> changed = rows("iam.profile.changed");
        assertThat(changed).hasSize(1);
        assertThat(changed.get(0).getType()).isEqualTo("ProfileChanged");
        JsonNode p = payload(changed.get(0));
        assertThat(p.get("partyId").asLong()).isEqualTo(1);
        assertThat(p.get("changedFields")).extracting(JsonNode::asText).containsExactly("email", "address");

        patch("/api/iam/parties/1/profile", "{\"email\":\"not-an-email\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        patch("/api/iam/parties/1/profile", "{\"notificationPreferences\":{\"channels\":[\"FAX\"]}}")
                .andExpect(status().isBadRequest());
    }

    // ---------- account configuration ----------

    @Test
    void seededConfigurationOverridesAndDefaults() throws Exception {
        mvc.perform(get("/api/iam/accounts/9/configuration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(9))
                .andExpect(jsonPath("$.achWithdrawalEnabled").value(false))
                .andExpect(jsonPath("$.achDepositEnabled").value(true))
                .andExpect(jsonPath("$.updatedBy").value("system"))
                .andExpect(jsonPath("$.updatedAt", notNullValue()));
        mvc.perform(get("/api/iam/accounts/13/configuration")).andExpect(jsonPath("$.achDepositEnabled").value(false));
        mvc.perform(get("/api/iam/accounts/11/configuration")).andExpect(jsonPath("$.transfersSuspended").value(true));
        mvc.perform(get("/api/iam/accounts/1/configuration"))
                .andExpect(jsonPath("$.achDepositEnabled").value(true))
                .andExpect(jsonPath("$.achWithdrawalEnabled").value(true))
                .andExpect(jsonPath("$.journalsInEnabled").value(true))
                .andExpect(jsonPath("$.journalsOutEnabled").value(true))
                .andExpect(jsonPath("$.securitiesTransferOutEnabled").value(true))
                .andExpect(jsonPath("$.thirdPartyTransfersEnabled").value(true))
                .andExpect(jsonPath("$.transfersSuspended").value(false));
        mvc.perform(get("/api/iam/accounts/999/configuration")).andExpect(status().isNotFound());
    }

    @Test
    void onlyAnActiveHomeOfficeUserMayChangeConfiguration() throws Exception {
        for (String user : List.of("fa-anna", "client-a", "fa-intern", "nobody")) {
            patch("/api/iam/accounts/1/configuration", "{\"achWithdrawalEnabled\":false,\"updatedBy\":\"" + user + "\"}")
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("HO_REQUIRED"));
        }
        patch("/api/iam/accounts/1/configuration", "{\"achWithdrawalEnabled\":false}")
                .andExpect(status().isForbidden());
        // HO impersonating an advisor gets the advisor's rights
        mvc.perform(MockMvcRequestBuilders.patch("/api/iam/accounts/1/configuration").contentType(MediaType.APPLICATION_JSON)
                        .header("X-User", "ho-helen").header("X-Impersonate", "fa-anna")
                        .content("{\"achWithdrawalEnabled\":false}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("HO_REQUIRED"));
        mvc.perform(get("/api/iam/accounts/1/configuration")).andExpect(jsonPath("$.achWithdrawalEnabled").value(true));
        assertThat(outbox.count()).isZero();
    }

    @Test
    void homeOfficeChangesConfigurationAndItIsPublished() throws Exception {
        patch("/api/iam/accounts/1/configuration",
                "{\"achWithdrawalEnabled\":false,\"transfersSuspended\":true,\"achDepositEnabled\":true,\"updatedBy\":\"ho-helen\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.achWithdrawalEnabled").value(false))
                .andExpect(jsonPath("$.transfersSuspended").value(true))
                .andExpect(jsonPath("$.achDepositEnabled").value(true))
                .andExpect(jsonPath("$.updatedBy").value("ho-helen"));
        List<OutboxMessage> rows = rows("iam.account-configuration.changed");
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getType()).isEqualTo("AccountConfigurationChanged");
        JsonNode p = payload(rows.get(0));
        assertThat(p.get("accountId").asLong()).isEqualTo(1);
        assertThat(p.get("changedBy").asText()).isEqualTo("ho-helen");
        assertThat(p.get("changedFields")).extracting(JsonNode::asText)
                .containsExactly("achWithdrawalEnabled", "transfersSuspended");   // achDeposit was already true
        // a no-op patch publishes nothing
        patch("/api/iam/accounts/1/configuration", "{\"achWithdrawalEnabled\":false,\"updatedBy\":\"ho-helen\"}")
                .andExpect(status().isOk());
        assertThat(rows("iam.account-configuration.changed")).hasSize(1);
    }

    @Test
    void accountInfoCarriesConfigurationWithoutAuditFields() throws Exception {
        mvc.perform(get("/api/iam/accounts/9"))
                .andExpect(jsonPath("$.configuration.achWithdrawalEnabled").value(false))
                .andExpect(jsonPath("$.configuration.achDepositEnabled").value(true))
                .andExpect(jsonPath("$.configuration.transfersSuspended").value(false))
                .andExpect(jsonPath("$.configuration.updatedBy").doesNotExist())
                .andExpect(jsonPath("$.configuration.accountId").doesNotExist());
        mvc.perform(get("/api/iam/accounts"))
                .andExpect(jsonPath("$[10].id").value(11))
                .andExpect(jsonPath("$[10].configuration.transfersSuspended").value(true));
        patch("/api/iam/accounts/3/configuration", "{\"journalsOutEnabled\":false,\"updatedBy\":\"ho-helen\"}")
                .andExpect(status().isOk());
        mvc.perform(get("/api/iam/accounts/3")).andExpect(jsonPath("$.configuration.journalsOutEnabled").value(false));
    }

    @Test
    void newAccountStartsWithDefaultConfiguration() throws Exception {
        post("/api/iam/accounts", "{\"accountType\":\"BROKERAGE\",\"registrationType\":\"INDIVIDUAL\","
                + "\"settlementCurrency\":\"USD\",\"owners\":[{\"partyId\":5,\"role\":\"PRIMARY\"}]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.configuration.achDepositEnabled").value(true))
                .andExpect(jsonPath("$.configuration.transfersSuspended").value(false));
        mvc.perform(get("/api/iam/accounts/100/configuration"))
                .andExpect(jsonPath("$.updatedBy").value("system"));
        // and can link a bank account in the owner's name
        post("/api/iam/accounts/100/bank-relationships", bank("Mihail Gavrilița", "026009593", "4242"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.accountNumberLast4").value("4242"));
    }
}
