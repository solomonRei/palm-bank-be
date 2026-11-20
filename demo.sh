#!/usr/bin/env bash
# Demonstration scenario for the defence. Start the app first:  java -jar jar/target/palm-transactions.jar
# Usage: ./demo.sh [base-url]      (default http://localhost:8080)
# The scenario uses the Flyway training data, so run it on a freshly started application.
set -euo pipefail
BASE="${1:-http://localhost:8080}/api"
pretty() { if command -v python3 >/dev/null; then python3 -m json.tool 2>/dev/null || cat; else cat; fi; }
step() { printf '\n\033[1;34m=== %s\033[0m\n' "$*"; }
get()  { curl -s "$BASE$1" | pretty; }
post() { curl -s -X POST -H 'Content-Type: application/json' ${3:+-H "Idempotency-Key: $3"} -d "${2:-}" "$BASE$1" | pretty; }
id_of() { python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])'; }

step "1. Training accounts (Client-A has 700 USD, Client-B 150 USD)"
get /accounts/1; get /accounts/2

step "2. Request 1000 USD from account 1 to account 2 -> expected INELIGIBLE (Chain + Strategy + Builder)"
T1=$(curl -s -H 'Content-Type: application/json' -d '{"fromAccountId":1,"toAccountId":2,"assetCode":"USD","quantity":1000}' "$BASE/transfers" | id_of)
post "/transfers/$T1/eligibility"

step "3. Several independent errors at once (closed sender, custody receiver, negative amount)"
T2=$(curl -s -H 'Content-Type: application/json' -d '{"fromAccountId":6,"toAccountId":7,"assetCode":"USD","quantity":-5}' "$BASE/transfers" | id_of)
post "/transfers/$T2/eligibility"

step "4. New request: 500 USD -> expected ELIGIBLE"
T3=$(curl -s -H 'Content-Type: application/json' -d '{"fromAccountId":1,"toAccountId":2,"assetCode":"USD","quantity":500}' "$BASE/transfers" | id_of)
post "/transfers/$T3/eligibility"

step "5. Execute the simulation (Factory Method -> CashProcessor), Idempotency-Key demo-1"
post "/transfers/$T3/execute" "" demo-1

step "6. Retry with the same key -> idempotent replay (200, replayed=true)"
post "/transfers/$T3/execute" "" demo-1
step "   Retry without the key -> 409 TRANSFER_ALREADY_EXECUTED"
post "/transfers/$T3/execute"

step "7. New balances: account 1 = 200 USD, account 2 = 650 USD"
get /accounts/1; get /accounts/2

step "8. Security transfer: 10 EDU-ACME from account 3 to account 4 (SecurityStrategy + SecurityProcessor)"
T4=$(curl -s -H 'Content-Type: application/json' -d '{"fromAccountId":3,"toAccountId":4,"assetCode":"EDU-ACME","quantity":10}' "$BASE/transfers" | id_of)
post "/transfers/$T4/eligibility"
post "/transfers/$T4/execute"

step "8a. Rules v2: suspended asset EDU-HALT -> ASSET_SUSPENDED; frozen account 8 cannot send"
T5=$(curl -s -H 'Content-Type: application/json' -d '{"fromAccountId":3,"toAccountId":4,"assetCode":"EDU-HALT","quantity":1}' "$BASE/transfers" | id_of)
post "/transfers/$T5/eligibility"
T6=$(curl -s -H 'Content-Type: application/json' -d '{"fromAccountId":8,"toAccountId":3,"assetCode":"USD","quantity":10}' "$BASE/transfers" | id_of)
post "/transfers/$T6/eligibility"

step "8b. Four eyes: 3000 USD from account 3 created by op-anna -> ELIGIBLE with APPROVAL_REQUIRED"
T7=$(curl -s -H 'Content-Type: application/json' -d '{"fromAccountId":3,"toAccountId":4,"assetCode":"USD","quantity":3000,"createdBy":"op-anna"}' "$BASE/transfers" | id_of)
post "/transfers/$T7/eligibility"
step "    execute without approval -> 409 APPROVAL_REQUIRED"
post "/transfers/$T7/execute"
step "    op-anna approves her own transfer -> 409 FOUR_EYES_VIOLATION"
post "/transfers/$T7/approve" '{"approvedBy":"op-anna"}'
step "    op-boris approves -> 200, then execute -> 200"
post "/transfers/$T7/approve" '{"approvedBy":"op-boris"}'
post "/transfers/$T7/execute"

step "8c. Same transfer again right away -> DUPLICATE_TRANSFER"
T8=$(curl -s -H 'Content-Type: application/json' -d '{"fromAccountId":3,"toAccountId":4,"assetCode":"EDU-ACME","quantity":10}' "$BASE/transfers" | id_of)
post "/transfers/$T8/eligibility"

step "9. Prototype: copy template 1 for receiver 2; the template itself stays unchanged"
post /transfer-templates/1/copy '{"toAccountId":2,"additionalInstruction":"Copy for Client-B"}'
get /transfer-templates/1

step "10. Transfer details with audit history (Observer -> AuditListener)"
get "/transfers/$T3"

step "11. Decorator metrics of the account source and Observer statistics"
get /metrics/account-source
get /metrics/transfer-statistics

step "12. Full audit log"
get /audit-events
