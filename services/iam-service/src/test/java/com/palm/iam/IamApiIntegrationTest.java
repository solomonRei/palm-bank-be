package com.palm.iam;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class IamApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    private ResultActions post(String url, String json) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void traditionalIraAccountInfoHasOwnerWithBirthDate() throws Exception {
        mvc.perform(get("/api/iam/accounts/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.accountNum").value("MD100004D"))
                .andExpect(jsonPath("$.accountType").value("BROKERAGE"))
                .andExpect(jsonPath("$.registrationType").value("IRA_TRADITIONAL"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.settlementCurrency").value("USD"))
                .andExpect(jsonPath("$.openedAt").value("2018-04-02"))
                .andExpect(jsonPath("$.owners", hasSize(1)))
                .andExpect(jsonPath("$.owners[0].partyId").value(3))
                .andExpect(jsonPath("$.owners[0].alias").value("Viorel Bostan"))
                .andExpect(jsonPath("$.owners[0].partyType").value("PERSON"))
                .andExpect(jsonPath("$.owners[0].role").value("PRIMARY"))
                .andExpect(jsonPath("$.owners[0].dateOfBirth").value("1962-07-01"))
                .andExpect(jsonPath("$.owners[0].kycStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.restrictions", hasSize(0)));
    }

    @Test
    void jointAndCustodialAccountsListAllOwnersWithRoles() throws Exception {
        mvc.perform(get("/api/iam/accounts/6"))
                .andExpect(jsonPath("$.registrationType").value("JOINT"))
                .andExpect(jsonPath("$.owners[*].partyId", contains(1, 2)))
                .andExpect(jsonPath("$.owners[*].role", contains("PRIMARY", "JOINT")));
        mvc.perform(get("/api/iam/accounts/9"))
                .andExpect(jsonPath("$.registrationType").value("CUSTODIAL_UTMA"))
                .andExpect(jsonPath("$.owners[*].role", contains("CUSTODIAN", "MINOR")))
                .andExpect(jsonPath("$.owners[1].dateOfBirth").value("2014-09-09"));
        mvc.perform(get("/api/iam/accounts/10"))
                .andExpect(jsonPath("$.registrationType").value("TRUST"))
                .andExpect(jsonPath("$.owners[0].partyType").value("ENTITY"))
                .andExpect(jsonPath("$.owners[0].dateOfBirth").value(nullValue()));
    }

    @Test
    void seededAmlHoldIsVisibleAndAllFourteenAccountsExist() throws Exception {
        mvc.perform(get("/api/iam/accounts/11"))
                .andExpect(jsonPath("$.restrictions", hasSize(1)))
                .andExpect(jsonPath("$.restrictions[0].code").value("AML_HOLD"))
                .andExpect(jsonPath("$.restrictions[0].since").value("2026-11-01T00:00:00Z"));
        mvc.perform(get("/api/iam/accounts")).andExpect(jsonPath("$", hasSize(18)));
        mvc.perform(get("/api/iam/parties/5")).andExpect(jsonPath("$.kycStatus").value("PENDING"));
    }

    @Test
    void unknownAccountReturnsUniformErrorBody() throws Exception {
        mvc.perform(get("/api/iam/accounts/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value(containsString("999")))
                .andExpect(jsonPath("$.path").value("/api/iam/accounts/999"))
                .andExpect(jsonPath("$.timestamp").exists());
        mvc.perform(get("/api/iam/users/nobody"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    }

    @Test
    void activeAtFiltersByStatusAndValidityWindow() throws Exception {
        mvc.perform(get("/api/iam/accounts/3/authorizations"))
                .andExpect(jsonPath("$[*].id", contains(2, 6)));
        mvc.perform(get("/api/iam/accounts/1/authorizations").param("activeAt", "2026-12-03T10:00:00Z"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].type").value("SLOA"))
                .andExpect(jsonPath("$[0].payeeAccountId").value(2))
                .andExpect(jsonPath("$[0].assetCode").value("USD"))
                .andExpect(jsonPath("$[0].maxAmount").value(1000))
                .andExpect(jsonPath("$[0].signedByAllOwners").value(true))
                .andExpect(jsonPath("$[0].medallionGuaranteed").value(false))
                .andExpect(jsonPath("$[0].validUntil").value("2027-12-31T23:59:59Z"));
        mvc.perform(get("/api/iam/accounts/1/authorizations").param("activeAt", "2028-06-01T00:00:00Z"))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/iam/accounts/1/authorizations").param("activeAt", "2024-06-01T00:00:00Z"))
                .andExpect(jsonPath("$", hasSize(0)));
        // standing IRA form without expiry
        mvc.perform(get("/api/iam/accounts/4/authorizations").param("activeAt", "2099-01-01T00:00:00Z"))
                .andExpect(jsonPath("$[0].type").value("IRA_DISTRIBUTION_FORM"))
                .andExpect(jsonPath("$[0].payeeAccountId").value(nullValue()));
    }

    @Test
    void loaLifecycleConsumeRepeatConflictReleaseConsumeAgain() throws Exception {
        post("/api/iam/authorizations/2/consume", "{\"transferRef\":\"TR-1\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("USED"))
                .andExpect(jsonPath("$.consumedByTransferRef").value("TR-1"));
        post("/api/iam/authorizations/2/consume", "{\"transferRef\":\"TR-1\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("USED"));
        post("/api/iam/authorizations/2/consume", "{\"transferRef\":\"TR-2\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AUTHORIZATION_NOT_AVAILABLE"));
        // a used LOA is not active any more
        mvc.perform(get("/api/iam/accounts/3/authorizations").param("activeAt", "2026-12-03T10:00:00Z"))
                .andExpect(jsonPath("$[*].id", contains(6)));
        post("/api/iam/authorizations/2/release", "{\"transferRef\":\"TR-2\"}")
                .andExpect(status().isConflict());
        post("/api/iam/authorizations/2/release", "{\"transferRef\":\"TR-1\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADA_APPROVED"))
                .andExpect(jsonPath("$.consumedByTransferRef").value(nullValue()));
        post("/api/iam/authorizations/2/release", "{\"transferRef\":\"TR-1\"}")
                .andExpect(status().isOk());
        post("/api/iam/authorizations/2/consume", "{\"transferRef\":\"TR-2\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consumedByTransferRef").value("TR-2"));
    }

    @Test
    void standingDocumentsAreNotConsumed() throws Exception {
        post("/api/iam/authorizations/1/consume", "{\"transferRef\":\"TR-1\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADA_APPROVED"))
                .andExpect(jsonPath("$.consumedByTransferRef").value(nullValue()));
        post("/api/iam/authorizations/3/consume", "{\"transferRef\":\"TR-1\"}")
                .andExpect(jsonPath("$.status").value("ADA_APPROVED"));
        post("/api/iam/authorizations/1/consume", "{\"transferRef\":\"TR-2\"}")
                .andExpect(status().isOk());
    }

    @Test
    void revokedAuthorizationCannotBeConsumed() throws Exception {
        mvc.perform(delete("/api/iam/authorizations/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));
        post("/api/iam/authorizations/4/consume", "{\"transferRef\":\"TR-9\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AUTHORIZATION_NOT_AVAILABLE"));
        post("/api/iam/authorizations/77/consume", "{\"transferRef\":\"TR-9\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("AUTHORIZATION_NOT_FOUND"));
    }

    @Test
    void createAuthorizationValidatesPayeeAmountAndDates() throws Exception {
        post("/api/iam/accounts/7/authorizations", "{\"type\":\"LOA\",\"signedByAllOwners\":true}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        post("/api/iam/accounts/7/authorizations", "{\"type\":\"SLOA\",\"payeeAccountId\":7}")
                .andExpect(status().isBadRequest());
        post("/api/iam/accounts/7/authorizations", "{\"type\":\"LOA\",\"payeeAccountId\":999}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
        post("/api/iam/accounts/7/authorizations", "{\"type\":\"LOA\",\"payeeAccountId\":2,\"maxAmount\":0}")
                .andExpect(status().isBadRequest());
        post("/api/iam/accounts/7/authorizations", "{\"type\":\"LOA\",\"payeeAccountId\":2,"
                + "\"validFrom\":\"2026-12-01T00:00:00Z\",\"validUntil\":\"2026-11-01T00:00:00Z\"}")
                .andExpect(status().isBadRequest());
        post("/api/iam/accounts/7/authorizations", "{\"type\":\"IRA_DISTRIBUTION_FORM\",\"payeeAccountId\":2}")
                .andExpect(status().isBadRequest());
        post("/api/iam/accounts/7/authorizations", "{\"type\":\"BOGUS\"}")
                .andExpect(status().isBadRequest());

        post("/api/iam/accounts/7/authorizations", "{\"type\":\"LOA\",\"payeeAccountId\":2,\"assetCode\":\"usd\","
                + "\"maxAmount\":250.5,\"signedByAllOwners\":true}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(102))   // 100, 101 are the ADA seed documents
                .andExpect(jsonPath("$.accountId").value(7))
                .andExpect(jsonPath("$.assetCode").value("USD"))
                .andExpect(jsonPath("$.maxAmount").value(250.5))
                .andExpect(jsonPath("$.status").value("ADA_PENDING"))
                .andExpect(jsonPath("$.validFrom").exists())
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    void restrictionsCanBeAddedIdempotentlyAndRemoved() throws Exception {
        post("/api/iam/accounts/7/restrictions", "{\"code\":\"ACATS_IN_PROGRESS\",\"reason\":\"Full transfer out\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restrictions[0].code").value("ACATS_IN_PROGRESS"))
                .andExpect(jsonPath("$.restrictions[0].reason").value("Full transfer out"));
        post("/api/iam/accounts/7/restrictions", "{\"code\":\"ACATS_IN_PROGRESS\"}")
                .andExpect(jsonPath("$.restrictions", hasSize(1)));
        mvc.perform(delete("/api/iam/accounts/7/restrictions/ACATS_IN_PROGRESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restrictions", hasSize(0)));
        mvc.perform(get("/api/iam/accounts/7")).andExpect(jsonPath("$.restrictions", hasSize(0)));
    }

    @Test
    void usersExposeRolesAndActiveFlag() throws Exception {
        mvc.perform(get("/api/iam/users/fa-anna"))
                .andExpect(jsonPath("$.username").value("fa-anna"))
                .andExpect(jsonPath("$.roles", contains("FA")))
                .andExpect(jsonPath("$.supervisor").value("ho-helen"))
                .andExpect(jsonPath("$.active").value(true));
        mvc.perform(get("/api/iam/users/ho-helen")).andExpect(jsonPath("$.roles", contains("HO")));
        mvc.perform(get("/api/iam/users/client-a"))
                .andExpect(jsonPath("$.roles", contains("CLIENT")))
                .andExpect(jsonPath("$.partyId").value(1))
                .andExpect(jsonPath("$.partyAlias").value("Valentina Astafi"));
        mvc.perform(get("/api/iam/users/fa-intern")).andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/iam/users")).andExpect(jsonPath("$", hasSize(9)));
    }

    @Test
    void createPartyAndAccountThenChangeStatusAndKyc() throws Exception {
        post("/api/iam/parties", "{\"alias\":\"Client-Z\",\"partyType\":\"PERSON\",\"dateOfBirth\":\"1970-01-01\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.kycStatus").value("PENDING"));
        mvc.perform(put("/api/iam/parties/100/kyc").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kycStatus\":\"VERIFIED\"}"))
                .andExpect(jsonPath("$.kycStatus").value("VERIFIED"));
        post("/api/iam/accounts", "{\"accountType\":\"BROKERAGE\",\"registrationType\":\"IRA_ROTH\","
                + "\"settlementCurrency\":\"USD\",\"owners\":[{\"partyId\":100,\"role\":\"PRIMARY\"}]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.accountNum", matchesPattern("MD\\d{6}[A-Z]")))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.owners[0].alias").value("Client-Z"));
        post("/api/iam/accounts", "{\"accountType\":\"BROKERAGE\",\"registrationType\":\"INDIVIDUAL\","
                + "\"settlementCurrency\":\"USD\",\"owners\":[{\"partyId\":555,\"role\":\"PRIMARY\"}]}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARTY_NOT_FOUND"));
        post("/api/iam/accounts", "{\"accountType\":\"BROKERAGE\",\"registrationType\":\"INDIVIDUAL\","
                + "\"settlementCurrency\":\"usd\",\"owners\":[]}")
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/iam/accounts/2/status").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"FROZEN\"}"))
                .andExpect(jsonPath("$.status").value("FROZEN"));
    }
}
