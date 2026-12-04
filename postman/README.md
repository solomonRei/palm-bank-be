# Postman

- `palm-transactions.postman_collection.json` — 90 requests for IAM (8081), EsPortfolio (8082), Eligibility (8083), Alert (8084).
- `palm-local.postman_environment.json` — local URLs and the user (`ho-helen`).
- `generate.py` — source of both files: edit it and run `python3 postman/generate.py`.

Import both files into Postman (File → Import) and select the environment **Palm — local (docker compose)**.

Every request gets `X-User` (variable `user`), optional `X-Impersonate` (variable `impersonate`) and a fresh
`X-Correlation-Id` from the collection pre-request script.

Folders:

1. IAM: accounts, profiles, configuration, documents, banks. **1b** changes demo data (each request has an undo).
2. EsPortfolio: holdings, valuation, market, ledger, rebalancing, business window.
3. Eligibility demo scenarios: dry runs with tests on the expected decision and reason codes. Nothing is stored.
4. Order lifecycle: a journal #3 → #6 with 3 transactions, submit, settles in ~5 s (business hours only).
5. Documents: third party #15 → #16, HO override, ADA flow (FA uploads, HO approves, revoke).
6. Roles and impersonation: HO / FA / acting as a client, 403 IMPERSONATION_DENIED.
7. Orders, ACH, policies, audit.
8. Alerts (SSE stream: `curl -N localhost:8084/api/alerts/stream -H 'X-User: ho-helen'`).

From the command line (requires newman):

```bash
npx newman run postman/palm-transactions.postman_collection.json -e postman/palm-local.postman_environment.json --folder "3. Eligibility — demo scenarios (dry run)"
```
