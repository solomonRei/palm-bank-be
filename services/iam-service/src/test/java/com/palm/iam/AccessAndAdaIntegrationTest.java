package com.palm.iam;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HO / FA / CLIENT roles, impersonation, account visibility, ADA review and the correlation id header. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AccessAndAdaIntegrationTest {

    @Autowired
    MockMvc mvc;

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder b, String user, String impersonate) {
        b.header("X-User", user);
        if (impersonate != null) b.header("X-Impersonate", impersonate);
        return b.contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    void correlationIdIsEchoedOrGenerated() throws Exception {
        mvc.perform(get("/api/iam/accounts/1").header("X-Correlation-Id", "abc-123"))
                .andExpect(header().string("X-Correlation-Id", "abc-123"));
        mvc.perform(get("/api/iam/accounts/1"))
                .andExpect(header().string("X-Correlation-Id", notNullValue()));
    }

    @Test
    void impersonationRules() throws Exception {
        mvc.perform(get("/api/iam/users/ho-helen/impersonable"))
                .andExpect(jsonPath("$[*].username", containsInAnyOrder(
                        "fa-anna", "fa-boris", "client-a", "client-b", "client-c", "client-d")));
        // fa-anna advises accounts of Client A and Client B (incl. the joint/custodial ones)
        mvc.perform(get("/api/iam/users/fa-anna/impersonable"))
                .andExpect(jsonPath("$[*].username", containsInAnyOrder("client-a", "client-b")));
        mvc.perform(get("/api/iam/users/client-a/impersonable")).andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(get("/api/iam/users/ho-helen/impersonation/client-c")).andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(get("/api/iam/users/fa-anna/impersonation/client-c")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("IMPERSONATION_DENIED"));
        mvc.perform(get("/api/iam/users/fa-anna/impersonation/ho-helen")).andExpect(status().isForbidden());
        mvc.perform(get("/api/iam/users/ho-helen/impersonation/ho-victor")).andExpect(status().isForbidden());
    }

    @Test
    void accountListIsScopedToTheEffectiveUser() throws Exception {
        mvc.perform(as(get("/api/iam/accounts"), "ho-helen", null)).andExpect(jsonPath("$", hasSize(18)));
        mvc.perform(as(get("/api/iam/accounts"), "fa-anna", null))
                .andExpect(jsonPath("$[*].id", contains(1, 2, 3, 6, 9, 15, 16)))
                .andExpect(jsonPath("$[0].advisor").value("fa-anna"));
        // Client A owns 1, 3 and is joint owner of 6
        mvc.perform(as(get("/api/iam/accounts"), "client-a", null)).andExpect(jsonPath("$[*].id", contains(1, 3, 6)));
        // HO acting as client-a sees what client-a sees
        mvc.perform(as(get("/api/iam/accounts"), "ho-helen", "client-a")).andExpect(jsonPath("$[*].id", contains(1, 3, 6)));
        // an advisor cannot borrow another advisor's client
        mvc.perform(as(get("/api/iam/accounts"), "fa-anna", "client-c")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("IMPERSONATION_DENIED"));
        mvc.perform(get("/api/iam/users/fa-boris/accounts")).andExpect(jsonPath("$", not(hasItem(1))));
    }

    @Test
    void adaLifecycle() throws Exception {
        String loa = "{\"type\":\"LOA\",\"payeeAccountId\":2,\"maxAmount\":500,\"signedByAllOwners\":true}";
        // a client cannot upload for an account they do not own
        mvc.perform(as(post("/api/iam/accounts/7/authorizations"), "client-a", null).content(loa))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_ACCESS_DENIED"));
        mvc.perform(as(post("/api/iam/accounts/3/authorizations"), "ho-helen", "client-a").content(loa))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(102))
                .andExpect(jsonPath("$.status").value("ADA_PENDING"))
                .andExpect(jsonPath("$.uploadedBy").value("client-a"));
        // pending documents do not count and cannot be used
        mvc.perform(get("/api/iam/accounts/3/authorizations").param("activeAt", "2027-01-01T00:00:00Z"))
                .andExpect(jsonPath("$[*].id", not(hasItem(102))));
        mvc.perform(post("/api/iam/authorizations/102/consume").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transferRef\":\"T-1\"}"))
                .andExpect(status().isConflict());
        // only Home Office reviews; an advisor (or HO acting as one) may not
        mvc.perform(as(post("/api/iam/authorizations/102/ada/approve"), "fa-anna", null).content("{}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("HO_REQUIRED"));
        mvc.perform(as(post("/api/iam/authorizations/102/ada/approve"), "ho-helen", "fa-anna").content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(as(post("/api/iam/authorizations/102/ada/reject"), "ho-helen", null).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(as(post("/api/iam/authorizations/102/ada/approve"), "ho-victor", null).content("{\"note\":\"ok\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADA_APPROVED"))
                .andExpect(jsonPath("$.reviewedBy").value("ho-victor"))
                .andExpect(jsonPath("$.reviewNote").value("ok"));
        mvc.perform(as(post("/api/iam/authorizations/102/ada/reject"), "ho-helen", null).content("{\"note\":\"x\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ADA_NOT_PENDING"));
        mvc.perform(get("/api/iam/accounts/3/authorizations").param("activeAt", "2027-01-01T00:00:00Z"))
                .andExpect(jsonPath("$[*].id", hasItem(102)));
        // the seed has one pending and one rejected document
        mvc.perform(get("/api/iam/authorizations/100")).andExpect(jsonPath("$.status").value("ADA_PENDING"));
        mvc.perform(get("/api/iam/authorizations/101")).andExpect(jsonPath("$.status").value("ADA_REJECTED"))
                .andExpect(jsonPath("$.reviewNote").value("Withholding election is not signed"));
    }

    @Test
    void uploaderCannotReviewOwnDocument() throws Exception {
        mvc.perform(as(post("/api/iam/accounts/7/authorizations"), "ho-helen", null)
                        .content("{\"type\":\"SLOA\",\"payeeAccountId\":2,\"signedByAllOwners\":true}"))
                .andExpect(status().isCreated());
        mvc.perform(as(post("/api/iam/authorizations/102/ada/approve"), "ho-helen", null).content("{}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ADA_FOUR_EYES"));
    }
}
