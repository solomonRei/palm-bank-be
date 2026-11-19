package com.palm.transactions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Small helpers so every test creates its own accounts and does not depend on other tests. */
abstract class ApiTestSupport {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper json;

    protected record Response(int status, JsonNode body) {
        String text(String field) {
            return body.path(field).asText();
        }
    }

    protected Response call(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult result = mvc.perform(request).andReturn();
        String content = result.getResponse().getContentAsString();
        return new Response(result.getResponse().getStatus(), content.isEmpty() ? json.nullNode() : json.readTree(content));
    }

    protected Response postJson(String url, String body) throws Exception {
        return call(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected long createAccount(String type, String ccy) throws Exception {
        Response r = postJson("/api/accounts",
                "{\"ownerAlias\":\"Test-" + type + "\",\"type\":\"" + type + "\",\"settlementCurrency\":\"" + ccy + "\"}");
        if (r.status() != 201) throw new IllegalStateException(r.toString());
        return r.body().get("id").asLong();
    }

    protected void setPosition(long accountId, String asset, String quantity) throws Exception {
        Response r = call(put("/api/accounts/" + accountId + "/positions/" + asset)
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":" + quantity + "}"));
        if (r.status() != 200) throw new IllegalStateException(r.toString());
    }

    protected BigDecimal balance(long accountId, String asset) throws Exception {
        JsonNode positions = call(get("/api/accounts/" + accountId)).body().get("positions");
        for (JsonNode p : positions) {
            if (p.get("assetCode").asText().equals(asset)) return p.get("quantity").decimalValue();
        }
        return BigDecimal.ZERO;
    }

    protected long createTransfer(long from, long to, String asset, String quantity) throws Exception {
        return createTransfer(from, to, asset, quantity, "operator");
    }

    protected long createTransfer(long from, long to, String asset, String quantity, String createdBy) throws Exception {
        Response r = postJson("/api/transfers", "{\"fromAccountId\":" + from + ",\"toAccountId\":" + to
                + ",\"assetCode\":\"" + asset + "\",\"quantity\":" + quantity
                + ",\"createdBy\":\"" + createdBy + "\"}");
        if (r.status() != 201) throw new IllegalStateException(r.toString());
        return r.body().get("id").asLong();
    }

    protected Response check(long transferId) throws Exception {
        return call(post("/api/transfers/" + transferId + "/eligibility"));
    }

    protected Response execute(long transferId, String idempotencyKey) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/transfers/" + transferId + "/execute");
        if (idempotencyKey != null) request.header("Idempotency-Key", idempotencyKey);
        return call(request);
    }

    protected static java.util.List<String> reasonCodes(Response r) {
        java.util.List<String> codes = new java.util.ArrayList<>();
        r.body().get("reasons").forEach(n -> codes.add(n.get("code").asText()));
        return codes;
    }
}
