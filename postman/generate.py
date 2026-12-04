#!/usr/bin/env python3
"""Generates the Postman collection and environment next to this script.

    python3 postman/generate.py

Edit this file (not the JSON) and re-run it: requests are described as plain tuples below.
"""
import json
import re
import pathlib
import uuid

HERE = pathlib.Path(__file__).parent

IAM, PF, EL, AL = "{{iamUrl}}", "{{portfolioUrl}}", "{{eligibilityUrl}}", "{{alertUrl}}"


def js(*lines):
    return [line for line in "\n".join(lines).split("\n")]


def request(name, method, url, body=None, tests=None, pre=None, desc=None, headers=None, query=None):
    raw = url + ("?" + "&".join(f"{k}={v}" for k, v in query.items()) if query else "")
    host, _, path = raw.partition("}}")
    path_only, _, qs = path.partition("?")
    item = {
        "name": name,
        "request": {
            "method": method,
            "header": [{"key": k, "value": v} for k, v in (headers or {}).items()],
            "url": {
                "raw": raw,
                "host": [host + "}}"],
                "path": [p for p in path_only.split("/") if p],
            },
        },
    }
    if qs:
        item["request"]["url"]["query"] = [
            {"key": kv.partition("=")[0], "value": kv.partition("=")[2]} for kv in qs.split("&")]
    if desc:
        item["request"]["description"] = desc
    if body is not None:
        raw_body = re.sub(r'"(\{\{rand\w+\}\})"', r"\1", json.dumps(body, indent=2, ensure_ascii=False))
        item["request"]["body"] = {"mode": "raw", "raw": raw_body,
                                   "options": {"raw": {"language": "json"}}}
    events = []
    if pre:
        events.append({"listen": "prerequest", "script": {"type": "text/javascript", "exec": js(*pre)}})
    if tests:
        events.append({"listen": "test", "script": {"type": "text/javascript", "exec": js(*tests)}})
    if events:
        item["event"] = events
    return item


def folder(name, items, desc=None):
    f = {"name": name, "item": items}
    if desc:
        f["description"] = desc
    return f


def ok(code=200):
    return [f"pm.test('HTTP {code}', () => pm.response.to.have.status({code}));"]


def as_user(user, impersonate=None):
    """Pre-request: send this one request as another user (runs after the collection script, so it wins)."""
    lines = [f"pm.request.headers.upsert({{ key: 'X-User', value: '{user}' }});"]
    if impersonate:
        lines.append(f"pm.request.headers.upsert({{ key: 'X-Impersonate', value: '{impersonate}' }});")
    else:
        lines.append("pm.request.headers.remove('X-Impersonate');")
    return lines


# ---------------------------------------------------------------- eligibility demo scenarios
def scenario(name, frm, to, asset, qty, decision, codes=(), desc=None, legs=None):
    body = {"fromAccountId": frm, "toAccountId": to}
    if legs:
        body["legs"] = [{"assetCode": a, "quantity": q} for a, q in legs]
    else:
        body.update({"assetCode": asset, "quantity": qty})
    tests = ok() + [
        "const r = pm.response.json();",
        f"pm.test('decision is {decision}', () => pm.expect(r.decision).to.eql('{decision}'));",
    ]
    for c in codes:
        tests.append(f"pm.test('reason {c}', () => pm.expect(r.reasons.map(x => x.code)"
                     f".concat(r.reasons.map(x => x.message))).to.satisfy(all => all.some(s => String(s).includes('{c}'))));")
    return request(name, "POST", EL + "/api/eligibility/check", body, tests, desc=desc)


scenarios = folder("3. Eligibility — demo scenarios (dry run)", [
    scenario("01 Own accounts: #3 Astafi → #6 Joint, AAPL — ELIGIBLE", 3, 6, "AAPL", 1, "ELIGIBLE",
             desc="First-party: Astafi owns both accounts. Nothing is stored (dry run)."),
    scenario("02 Account type: #3 → #18 Fistic (CURRENT), AAPL", 3, 18, "AAPL", 1, "INELIGIBLE",
             ["RECEIVER_DOES_NOT_SUPPORT_ASSET"], "A CURRENT account holds money only."),
    scenario("03 Third party, no document: #15 Burlacu → #16 Cojuhari", 15, 16, "AAPL", 1, "INELIGIBLE",
             ["DOCUMENT_REQUIRED"], "Needs a LOA/SLOA naming the payee. Fixable: the order can be saved as a draft."),
    scenario("04 Third party with SLOA: #7 Gogoi → #3 Astafi — ELIGIBLE", 7, 3, "AAPL", 1, "ELIGIBLE",
             desc="SLOA on file covers this payee; the result names the document in `authorization`."),
    scenario("05 Joint needs all signatures: #6 → #2 Client-B, 100 USD", 6, 2, "USD", 100, "INELIGIBLE",
             ["ALL_OWNER_SIGNATURES_REQUIRED"], "LOA on file, but not signed by every owner of the JOINT account."),
    scenario("06 SLOA within limit: #1 Astafi → #2 Client-B, 500 USD", 1, 2, "USD", 500, "ELIGIBLE",
             desc="May turn INELIGIBLE (DAILY_LIMIT_EXCEEDED) if #1 already sent close to 5 000 USD today."),
    scenario("07 KYC pending: #8 Gavrilița → #3", 8, 3, "SPY", 1, "INELIGIBLE", ["KYC_NOT_VERIFIED"]),
    scenario("08 AML hold: #11 Client-B → #3", 11, 3, "TSLA", 1, "INELIGIBLE",
             ["ACCOUNT_RESTRICTED", "TRANSFERS_SUSPENDED"]),
    scenario("09 UTMA: #9 (minor) → #11 custodian", 9, 11, "VTI", 1, "INELIGIBLE", ["UTMA_BENEFIT_RULE"],
             "Chain of Responsibility keeps going: three reasons from three rules."),
    scenario("10 IRA in-kind contribution: #7 → #5 Roth, AAPL", 7, 5, "AAPL", 1, "INELIGIBLE",
             ["IRA_INKIND_CONTRIBUTION"]),
    scenario("11 IRA annual limit: #7 → #5 Roth, 9 000 USD", 7, 5, "USD", 9000, "INELIGIBLE",
             ["IRA_CONTRIBUTION_LIMIT_EXCEEDED"]),
    scenario("12 Roth → Traditional of another owner: #5 Gogoi → #4 Bostan", 5, 4, "MSFT", 1, "INELIGIBLE",
             ["IRA_OWNER_MISMATCH", "IRA_ROTH_TO_PRE_TAX"]),
    scenario("13 SIMPLE IRA 2-year rule: #12 → #5", 12, 5, "VTI", 1, "INELIGIBLE", ["SIMPLE_IRA_TWO_YEAR_RULE"]),
    scenario("14 Inherited IRA distribution: #13 → #14 Bostan", 13, 14, "VOO", 1, "INELIGIBLE", ["DOCUMENT_REQUIRED"]),
    scenario("15 Multi-asset dry run: #3 → #6, USD + AAPL + KO", 3, 6, None, None, "ELIGIBLE",
             legs=[("USD", 50), ("AAPL", 1), ("KO", 2)]),
], "Each request is POST /api/eligibility/check — nothing is stored. Tests assert the expected decision.")

# ---------------------------------------------------------------- order lifecycle
lifecycle = folder("4. Order lifecycle — journal #3 → #6 (settles in ~5 s)", [
    request("1 Create order (3 transactions)", "POST", EL + "/api/transfers",
            {"fromAccountId": 3, "toAccountId": 6, "createdBy": "{{user}}",
             "legs": [{"assetCode": "USD", "quantity": "{{randUsd}}"}, {"assetCode": "AAPL", "quantity": 1},
                      {"assetCode": "KO", "quantity": 1}]},
            ok(201) + ["const o = pm.response.json();",
                       "pm.collectionVariables.set('orderId', o.id);",
                       "pm.collectionVariables.set('orderRef', o.orderRef);",
                       "pm.test('3 legs', () => pm.expect(o.legs).to.have.length(3));"],
            pre=["pm.collectionVariables.set('randUsd', 5 + Math.floor(Math.random() * 95));"],
            desc="Stores `orderId` / `orderRef` for the next requests. The USD amount is random: an identical "
                 "transfer within 10 minutes is refused as DUPLICATE_TRANSFER (try it: send the same body twice)."),
    request("2 Run eligibility", "POST", EL + "/api/orders/{{orderId}}/eligibility", None,
            ok() + ["pm.test('ELIGIBLE', () => pm.expect(pm.response.json().decision).to.eql('ELIGIBLE'));"]),
    request("3 Submit (Idempotency-Key)", "POST", EL + "/api/orders/{{orderId}}/submit", None,
            ["pm.test('HTTP 202', () => pm.response.to.have.status(202));",
             "pm.test('accepted', () => pm.expect(pm.response.json().accepted).to.be.true);"],
            pre=["pm.collectionVariables.set('idempotencyKey', 'pm-' + pm.collectionVariables.get('orderId') + '-' + Date.now());"],
            headers={"Idempotency-Key": "{{idempotencyKey}}"},
            desc="Send it twice with the same key: the second call does not queue the order again."),
    request("4 Order right after submit (QUEUED/PROCESSING)", "GET", EL + "/api/orders/{{orderId}}", None,
            ok() + ["const o = pm.response.json();",
                    "pm.test('in flight', () => pm.expect(['QUEUED','PROCESSING','COMPLETED']).to.include(o.status));",
                    "console.log('status', o.status, 'expected settlement', o.expectedSettlementAt);"]),
    request("5 Ledger transaction of leg 1", "GET", PF + "/api/portfolio/transactions/by-order/{{orderRef}}-1", None,
            ok() + ["console.log(pm.response.json().status, pm.response.json().expectedSettlementAt);"],
            pre=["setTimeout(() => {}, 1500);"],
            desc="EsPortfolio creates the transaction asynchronously (RabbitMQ), hence the short wait."),
    request("6 Wait 7 s, then order is COMPLETED", "GET", EL + "/api/orders/{{orderId}}", None,
            ok() + ["const o = pm.response.json();",
                    "pm.test('COMPLETED', () => pm.expect(o.status).to.eql('COMPLETED'));",
                    "pm.test('all legs SETTLED', () => o.legs.forEach(l => pm.expect(l.transactionStatus).to.eql('SETTLED')));"],
            pre=["setTimeout(() => {}, 7000);"],
            desc="Outside business hours (09:30–16:00 New York) the order waits for the next window and this test fails by design."),
], "Run the folder top to bottom (Runner). Moves real (demo) holdings from #3 to #6.")

documents = folder("5. Documents — third party #15 → #16 with HO override", [
    request("1 Create draft (needs LOA)", "POST", EL + "/api/transfers",
            {"fromAccountId": 15, "toAccountId": 16, "assetCode": "USD", "quantity": "{{randUsd}}", "createdBy": "{{user}}"},
            ok(201) + ["pm.collectionVariables.set('docOrderId', pm.response.json().id);"],
            pre=["pm.collectionVariables.set('randUsd', 5 + Math.floor(Math.random() * 495));"]),
    request("2 Eligibility → DOCUMENT_REQUIRED", "POST", EL + "/api/orders/{{docOrderId}}/eligibility", None,
            ok() + ["pm.test('needs a document', () => pm.expect(JSON.stringify(pm.response.json())).to.include('LOA_REQUIRED'));"]),
    request("3 HO override of LOA_REQUIRED", "POST", EL + "/api/orders/{{docOrderId}}/document-overrides",
            {"conditionCode": "LOA_REQUIRED", "reason": "Signed LOA received by mail (demo)", "grantedBy": "{{user}}"},
            ok(), desc="Home Office only (X-User must be an HO user)."),
    request("4 Submit", "POST", EL + "/api/orders/{{docOrderId}}/submit", None,
            ["pm.test('HTTP 202', () => pm.response.to.have.status(202));"],
            pre=["pm.collectionVariables.set('idempotencyKey', 'pm-doc-' + Date.now());"],
            headers={"Idempotency-Key": "{{idempotencyKey}}"}),
    request("5 FA uploads a SLOA for #15 → #16 (ADA_PENDING)", "POST",
            IAM + "/api/iam/accounts/15/authorizations",
            {"type": "SLOA", "payeeAccountId": 16, "assetCode": None, "maxAmount": 10000,
             "validFrom": "2026-01-01T00:00:00Z", "validUntil": "2027-12-31T23:59:59Z",
             "signedByAllOwners": True, "medallionGuaranteed": False},
            ["pm.test('created', () => pm.expect(pm.response.code).to.be.oneOf([200, 201]));",
             "pm.collectionVariables.set('authId', pm.response.json().id);"],
            pre=as_user("fa-anna"), desc="Uploaded by the advisor: the uploader may not review it (four eyes)."),
    request("6 HO approves the document (ADA)", "POST", IAM + "/api/iam/authorizations/{{authId}}/ada/approve",
            {"note": "Signatures verified", "reviewedBy": "{{user}}"}, ok(),
            desc="As ho-helen. Now #15 → #16 is ELIGIBLE without an override (check with scenario 03)."),
    request("7 Document by id", "GET", IAM + "/api/iam/authorizations/{{authId}}", None, ok()),
    request("8 Revoke the document (cleanup)", "DELETE", IAM + "/api/iam/authorizations/{{authId}}", None, ok(),
            desc="Restores scenario 03 (DOCUMENT_REQUIRED)."),
    request("Alt: HO rejects instead of approving (ADA)", "POST", IAM + "/api/iam/authorizations/{{authId}}/ada/reject",
            {"note": "Signature missing", "reviewedBy": "{{user}}"}, None,
            desc="Use instead of step 6 on a freshly uploaded document; the note is required."),
])

access = folder("6. Roles & impersonation", [
    request("HO sees all accounts", "GET", IAM + "/api/iam/accounts", None,
            ok() + ["pm.test('18 accounts', () => pm.expect(pm.response.json()).to.have.length(18));"],
            pre=as_user("ho-helen")),
    request("FA fa-anna sees only her book", "GET", IAM + "/api/iam/accounts", None,
            ok() + ["pm.test('own clients only', () => pm.expect(pm.response.json().map(a => a.id)).to.eql([1,2,3,6,9,15,16]));"],
            pre=as_user("fa-anna")),
    request("HO acting as client-a (Valentina Astafi)", "GET", IAM + "/api/iam/accounts", None,
            ok() + ["pm.test('Astafi accounts', () => pm.expect(pm.response.json().map(a => a.id)).to.eql([1,3,6]));"],
            pre=as_user("ho-helen", "client-a")),
    request("FA cannot impersonate another advisor's client → 403", "GET", IAM + "/api/iam/accounts", None,
            ["pm.test('403 IMPERSONATION_DENIED', () => { pm.response.to.have.status(403);"
             " pm.expect(pm.response.json().code).to.eql('IMPERSONATION_DENIED'); });"],
            pre=as_user("fa-anna", "client-c")),
    request("Users", "GET", IAM + "/api/iam/users", None, ok()),
    request("Who can ho-helen impersonate", "GET", IAM + "/api/iam/users/ho-helen/impersonable", None, ok()),
    request("Check impersonation fa-anna → client-a", "GET", IAM + "/api/iam/users/fa-anna/impersonation/client-a", None, ok()),
    request("Accounts of a user", "GET", IAM + "/api/iam/users/client-a/accounts", None, ok()),
])

iam = folder("1. IAM — accounts, parties, documents, banks", [
    request("Accounts", "GET", IAM + "/api/iam/accounts", None, ok()),
    request("Account #6 (joint)", "GET", IAM + "/api/iam/accounts/6", None, ok()),
    request("Parties", "GET", IAM + "/api/iam/parties", None, ok()),
    request("Party profile #1 (Valentina Astafi)", "GET", IAM + "/api/iam/parties/1/profile", None, ok()),
    request("Update profile #1 (risk tolerance)", "PATCH", IAM + "/api/iam/parties/1/profile",
            {"riskTolerance": "MEDIUM", "updatedBy": "{{user}}"}, ok()),
    request("Account configuration #3", "GET", IAM + "/api/iam/accounts/3/configuration", None, ok()),
    request("Disable third-party transfers on #3", "PATCH", IAM + "/api/iam/accounts/3/configuration",
            {"thirdPartyTransfersEnabled": False, "updatedBy": "{{user}}"}, ok(),
            desc="Run the next request to switch it back."),
    request("Enable third-party transfers on #3", "PATCH", IAM + "/api/iam/accounts/3/configuration",
            {"thirdPartyTransfersEnabled": True, "updatedBy": "{{user}}"}, ok()),
    request("Documents (LOA/SLOA) of #3", "GET", IAM + "/api/iam/accounts/3/authorizations", None, ok()),
    request("Bank relationships of #3", "GET", IAM + "/api/iam/accounts/3/bank-relationships", None, ok()),
    request("Link a bank to #15", "POST", IAM + "/api/iam/accounts/15/bank-relationships",
            {"accountOwnerName": "Natalia Burlacu", "bankName": "Demo Federal Bank", "routingNumber": "011000015",
             "accountNumber": "1234567890", "bankAccountType": "CHECKING", "nickname": "Salary"},
            ["pm.test('created, or one is already active', () => pm.expect(pm.response.code).to.be.oneOf([201, 409]));",
             "if (pm.response.code === 201) pm.collectionVariables.set('bankId', pm.response.json().id);"],
            desc="409 BANK_RELATIONSHIP_EXISTS on a second run: one active relationship per account."),
    request("Bank relationships of #15 (remembers the active one)", "GET",
            IAM + "/api/iam/accounts/15/bank-relationships", None,
            ok() + ["const b = pm.response.json().find(r => ['PENDING', 'APPROVED'].includes(r.status));",
                    "if (b) pm.collectionVariables.set('bankId', b.id);"]),
    request("Sandbox micro-deposit amounts", "GET",
            IAM + "/api/iam/bank-relationships/{{bankId}}/sandbox/micro-deposits", None, ok()),
    request("Verify micro-deposits", "POST", IAM + "/api/iam/bank-relationships/{{bankId}}/verify",
            {"amounts": [0.12, 0.34]}, None, desc="Paste the amounts returned by the previous request."),
])

admin = folder("1b. IAM — admin (changes demo data, each has an undo)", [
    request("KYC #5 Gavrilița → VERIFIED", "PUT", IAM + "/api/iam/parties/5/kyc", {"kycStatus": "VERIFIED"}, ok()),
    request("KYC #5 Gavrilița → PENDING (undo)", "PUT", IAM + "/api/iam/parties/5/kyc", {"kycStatus": "PENDING"}, ok()),
    request("Legal hold on #17", "POST", IAM + "/api/iam/accounts/17/restrictions",
            {"code": "LEGAL_HOLD", "reason": "Demo"}, None),
    request("Remove legal hold on #17 (undo)", "DELETE", IAM + "/api/iam/accounts/17/restrictions/LEGAL_HOLD", None, None),
    request("Freeze #17", "PUT", IAM + "/api/iam/accounts/17/status", {"status": "FROZEN"}, ok()),
    request("Activate #17 (undo)", "PUT", IAM + "/api/iam/accounts/17/status", {"status": "ACTIVE"}, ok()),
])

portfolio = folder("2. EsPortfolio — holdings, market, ledger, rebalancing", [
    request("Business window (open now? next opening, EOD cutoff)", "GET", PF + "/api/portfolio/business-window", None,
            ok() + ["const w = pm.response.json(); console.log('open', w.open, 'next', w.nextOpen, 'closes', w.closesAt);"]),
    request("Assets", "GET", PF + "/api/portfolio/assets", None, ok()),
    request("Asset AAPL", "GET", PF + "/api/portfolio/assets/AAPL", None, ok()),
    request("Positions #15 Burlacu", "GET", PF + "/api/portfolio/accounts/15/positions", None, ok()),
    request("Valuation #3 (LAST prices)", "GET", PF + "/api/portfolio/accounts/3/valuation", None, ok(),
            query={"priceBasis": "LAST"}),
    request("Valuation #3 (EOD prices)", "GET", PF + "/api/portfolio/accounts/3/valuation", None, ok(),
            query={"priceBasis": "EOD"}),
    request("Cash balances #3 (incl. holds)", "GET", PF + "/api/portfolio/accounts/3/cash", None, ok()),
    request("Quotes", "GET", PF + "/api/portfolio/market/quotes", None, ok(), query={"codes": "AAPL,MSFT,KO"}),
    request("Bars AAPL", "GET", PF + "/api/portfolio/market/bars/AAPL", None, ok()),
    request("Close the day (EOD)", "POST", PF + "/api/portfolio/market/eod/close", None, None),
    request("Ledger transactions of #3", "GET", PF + "/api/portfolio/transactions", None, ok(), query={"accountId": "3"}),
    request("Models", "GET", PF + "/api/portfolio/models", None, ok()),
    request("Drift #14 Bostan vs model", "GET", PF + "/api/portfolio/accounts/14/drift", None, None),
    request("Rebalance proposal #14", "POST", PF + "/api/portfolio/accounts/14/rebalance/proposal", None, None),
    request("Rebalance evaluations #14", "GET", PF + "/api/portfolio/accounts/14/rebalance/evaluations", None, ok()),
])

orders_misc = folder("7. Orders, ACH, policies, audit", [
    request("Orders (all)", "GET", EL + "/api/orders", None, ok()),
    request("Orders of account #3", "GET", EL + "/api/orders", None, ok(), query={"accountId": "3"}),
    request("Order by id", "GET", EL + "/api/orders/{{orderId}}", None, ok()),
    request("Cancel order", "POST", EL + "/api/orders/{{orderId}}/cancel", {"canceledBy": "{{user}}"}, None,
            desc="Only drafts / not yet submitted orders can be canceled."),
    request("Approve order (four eyes)", "POST", EL + "/api/orders/{{orderId}}/approve", {"approvedBy": "ho-victor"}, None),
    request("ACH deposit dry run: bank → #3, 200 USD", "POST", EL + "/api/ach-transfers/check",
            {"accountId": 3, "bankRelationshipId": 2, "direction": "INCOMING", "amount": 200}, ok()),
    request("ACH withdrawal dry run: #3 → bank, 100 USD", "POST", EL + "/api/ach-transfers/check",
            {"accountId": 3, "bankRelationshipId": 2, "direction": "OUTGOING", "amount": 100}, ok()),
    request("Create ACH deposit", "POST", EL + "/api/ach-transfers",
            {"accountId": 3, "bankRelationshipId": 2, "direction": "INCOMING", "amount": 200, "createdBy": "{{user}}"},
            ["pm.test('created', () => pm.response.to.have.status(201));"]),
    request("Policy catalog", "GET", EL + "/api/policies", None, ok()),
    request("Effective policies for #1", "GET", EL + "/api/policies/effective", None, ok(), query={"accountId": "1"}),
    request("Override: Medallion threshold 1 000 (GLOBAL)", "PUT", EL + "/api/policies/MEDALLION_THRESHOLD",
            {"scope": "GLOBAL", "value": 1000, "updatedBy": "{{user}}"}, ok(),
            desc="Then scenario 04/06 with a bigger amount asks for a Medallion guarantee. Undo with the next request."),
    request("Remove the override (undo)", "DELETE", EL + "/api/policies/MEDALLION_THRESHOLD", None, None,
            query={"scope": "GLOBAL", "deletedBy": "{{user}}"}),
    request("Audit events", "GET", EL + "/api/audit-events", None, ok()),
    request("Transfer statistics", "GET", EL + "/api/metrics/transfer-statistics", None, ok()),
])

alerts = folder("8. Alerts", [
    request("Alerts (open)", "GET", AL + "/api/alerts", None,
            ok() + ["const a = pm.response.json(); if (a.length) pm.collectionVariables.set('alertId', a[0].id);"],
            query={"status": "OPEN"}),
    request("Summary", "GET", AL + "/api/alerts/summary", None, ok()),
    request("Acknowledge alert", "POST", AL + "/api/alerts/{{alertId}}/acknowledge", {"acknowledgedBy": "{{user}}"}, None),
], "Live stream: GET {{alertUrl}}/api/alerts/stream (Server-Sent Events) — open it in a browser or with curl -N.")

collection = {
    "info": {
        "_postman_id": str(uuid.uuid5(uuid.NAMESPACE_URL, "palm-transactions")),
        "name": "Palm Transactions",
        "description": (
            "Requests for the four services (IAM 8081, EsPortfolio 8082, Eligibility 8083, Alert 8084).\n\n"
            "Every request carries `X-User` (signed-in user), optional `X-Impersonate` and a fresh "
            "`X-Correlation-Id` — set by the collection pre-request script from the `user` / `impersonate` "
            "variables.\n\nStart with folder 3 (dry runs, nothing stored), then 4 (a real journal that settles in "
            "~5 s within business hours). Generated by postman/generate.py."),
        "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
    },
    "event": [{"listen": "prerequest", "script": {"type": "text/javascript", "exec": js(
        "pm.request.headers.upsert({ key: 'X-User', value: pm.variables.get('user') || 'ho-helen' });",
        "const as = pm.variables.get('impersonate');",
        "if (as) pm.request.headers.upsert({ key: 'X-Impersonate', value: as });",
        "else pm.request.headers.remove('X-Impersonate');",
        "pm.request.headers.upsert({ key: 'X-Correlation-Id', value: pm.variables.replaceIn('{{$guid}}') });",
    )}}],
    "variable": [
        {"key": "iamUrl", "value": "http://localhost:8081"},
        {"key": "portfolioUrl", "value": "http://localhost:8082"},
        {"key": "eligibilityUrl", "value": "http://localhost:8083"},
        {"key": "alertUrl", "value": "http://localhost:8084"},
        {"key": "user", "value": "ho-helen"},
        {"key": "impersonate", "value": ""},
        {"key": "orderId", "value": ""},
        {"key": "orderRef", "value": ""},
        {"key": "docOrderId", "value": ""},
        {"key": "authId", "value": ""},
        {"key": "bankId", "value": ""},
        {"key": "alertId", "value": ""},
        {"key": "idempotencyKey", "value": ""},
    ],
    "item": [iam, admin, portfolio, scenarios, lifecycle, documents, access, orders_misc, alerts],
}

environment = {
    "id": str(uuid.uuid5(uuid.NAMESPACE_URL, "palm-transactions-local")),
    "name": "Palm — local (docker compose)",
    "values": [
        {"key": "iamUrl", "value": "http://localhost:8081", "enabled": True},
        {"key": "portfolioUrl", "value": "http://localhost:8082", "enabled": True},
        {"key": "eligibilityUrl", "value": "http://localhost:8083", "enabled": True},
        {"key": "alertUrl", "value": "http://localhost:8084", "enabled": True},
        {"key": "user", "value": "ho-helen", "enabled": True},
        {"key": "impersonate", "value": "", "enabled": True},
    ],
    "_postman_variable_scope": "environment",
}

(HERE / "palm-transactions.postman_collection.json").write_text(
    json.dumps(collection, indent=2, ensure_ascii=False) + "\n")
(HERE / "palm-local.postman_environment.json").write_text(json.dumps(environment, indent=2, ensure_ascii=False) + "\n")
print("written", sum(len(f["item"]) for f in collection["item"]), "requests")
