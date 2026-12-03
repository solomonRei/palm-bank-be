#!/usr/bin/env bash
# End-to-end scenario across the services (docker compose up -d --build first, then scripts/seed-stocks.sh).
#   IAM 8081 · EsPortfolio 8082 · EligibilityService 8083 · AlertService 8084 · RabbitMQ 5672/15672
# v3: an order is checked and approved synchronously, then SUBMITTED to a queue (202 QUEUED);
# EsPortfolio executes it and reports transaction statuses back over RabbitMQ, so the script waits.
# Each step prints the result; the script exits non-zero if an expectation fails.
set -uo pipefail

IAM=${IAM_URL:-http://localhost:8081}/api/iam
PF=${PORTFOLIO_URL:-http://localhost:8082}/api/portfolio
EL=${ELIGIBILITY_URL:-http://localhost:8083}/api
AL=${ALERT_URL:-http://localhost:8084}/api/alerts
RUN=$(date +%s)
# cents unique per run, so a repeated run is not rejected as DUPLICATE_TRANSFER (10-minute window).
# 11..96: never one of the "magic" return cents .01-.04/.10 of the ACH simulator.
CC=$(printf "%02d" $(( RUN % 86 + 11 )))
FAILED=0

jpost() { curl -s -X POST -H 'Content-Type: application/json' "$@"; }

expect() { # expect <label> <actual> <expected>
  if [[ "$2" == "$3" ]]; then printf "  \033[32mok\033[0m  %-64s %s\n" "$1" "$2"
  else printf "  \033[31mFAIL\033[0m %-63s got '%s', expected '%s'\n" "$1" "$2" "$3"; FAILED=1; fi
}

create() { # create <from> <to> <asset> <qty> [createdBy] -> id
  jpost "$EL/transfers" -d "{\"fromAccountId\":$1,\"toAccountId\":$2,\"assetCode\":\"$3\",\"quantity\":$4,\"createdBy\":\"${5:-ho-victor}\"}" | jq -r .id
}
ach() { # ach <account> <bankRelationshipId> <INCOMING|OUTGOING> <amount> [iraTaxYear] -> id
  jpost "$EL/ach-transfers" -d "{\"accountId\":$1,\"bankRelationshipId\":$2,\"direction\":\"$3\",\"amount\":$4,\"createdBy\":\"ho-victor\"${5:+,\"iraTaxYear\":$5}}" | jq -r .id
}
check() { jpost "$EL/orders/$1/eligibility"; }
submit() { curl -s -X POST -H "Idempotency-Key: demo-$RUN-$1-${2:-a}" "$EL/orders/$1/submit"; }
dry() { # dry <from> <to> <asset> <qty> -> compact decision
  jpost "$EL/eligibility/check" -d "{\"fromAccountId\":$1,\"toAccountId\":$2,\"assetCode\":\"$3\",\"quantity\":$4}" \
    | jq -r '[.decision, .category, ((.reasons + .conditions + .warnings) | map(.code) | join(","))] | join(" ")'
}
dryach() { # dryach <account> <bank> <direction> <amount> [iraTaxYear] -> compact decision
  jpost "$EL/ach-transfers/check" -d "{\"accountId\":$1,\"bankRelationshipId\":$2,\"direction\":\"$3\",\"amount\":$4${5:+,\"iraTaxYear\":$5}}" \
    | jq -r '[.decision, ((.reasons + .conditions) | map(.code) | join(","))] | join(" ")'
}
status() { curl -s "$EL/orders/$1" | jq -r .status; }
wait_order() { # wait_order <id> <status> [seconds] -> final status
  local deadline=$(( $(date +%s) + ${3:-10} )) s
  while :; do
    s=$(status "$1")
    [[ "$s" == "$2" || $(date +%s) -ge $deadline ]] && { echo "$s"; return; }
    case "$s" in REJECTED|RETURNED|FAILED|CANCELED) [[ "$s" != "$2" ]] && { echo "$s"; return; } ;; esac
    sleep 1
  done
}
usd() { curl -s "$PF/accounts/$1/positions" | jq -r '[.[] | select(.assetCode=="USD") | .quantity] | first // 0'; }
alerts() { # alerts <accountId> <type> -> count
  curl -s "$AL?accountId=$1&type=$2" | jq 'length'
}

echo "== Services"
for u in "$IAM/accounts/1" "$PF/assets/USD" "$EL/orders" "$AL/summary"; do
  curl -sf "$u" >/dev/null || { echo "not reachable: $u (docker compose up -d --build)"; exit 1; }
done
echo "  IAM, EsPortfolio, EligibilityService and AlertService are up"

echo "== 1. First-party journal 3 -> 1 through the queue: DRAFT -> ELIGIBLE -> QUEUED -> COMPLETED"
before=$(usd 1)
id=$(create 3 1 USD "25.$CC")
expect "decision" "$(check "$id" | jq -r '.decision + " " + .category + " docs=" + (.missingDocuments|length|tostring)')" "ELIGIBLE STANDARD docs=0"
r=$(submit "$id")
expect "submit answers 202 with QUEUED" "$(jq -r '(.accepted|tostring) + " " + .order.status + " " + .order.orderRef' <<<"$r")" "true QUEUED ORD-$id"
expect "repeat with the same Idempotency-Key is a replay" "$(submit "$id" | jq -r .replayed)" "true"
expect "EsPortfolio executed it (transaction SETTLED)" "$(wait_order "$id" COMPLETED)" "COMPLETED"
expect "balance of account 1 grew by 25.$CC" "$(echo "$(usd 1) - $before" | bc)" "25.${CC}00"
expect "status history" "$(curl -s "$EL/orders/$id" | jq -r '[.statusHistory[].to] | join(">")')" "DRAFT>ELIGIBLE>QUEUED>PROCESSING>COMPLETED"
expect "transaction in EsPortfolio by order ref" "$(curl -s "$PF/transactions/by-order/ORD-$id" | jq -r .status)" "SETTLED"
expect "cancel after submission is refused" "$(jpost "$EL/orders/$id/cancel" -d '{"canceledBy":"ho-victor"}' | jq -r .code)" "ORDER_NOT_CANCELABLE"

echo "== 2. Standing LOA (SLOA 1 -> 2, up to 1000 USD)"
id=$(create 1 2 USD "30.$CC")
expect "authorization used" "$(check "$id" | jq -r '.authorization.type')" "SLOA"
submit "$id" >/dev/null
expect "completed" "$(wait_order "$id" COMPLETED)" "COMPLETED"

echo "== 3. Third party without a document -> INELIGIBLE (DOCUMENT_REQUIRED); upload a LOA, ADA review by Home Office"
id=$(create 7 2 USD "40.$CC")
expect "ineligible" "$(check "$id" | jq -r '.decision + " " + .reasons[0].code + " " + (.missingDocuments | join(","))')" "INELIGIBLE DOCUMENT_REQUIRED LOA_REQUIRED"
expect "submit blocked" "$(submit "$id" | jq -r .code)" "TRANSFER_NOT_ELIGIBLE"
loa=$(jpost "$IAM/accounts/7/authorizations" -H 'X-User: fa-boris' -d '{"type":"LOA","payeeAccountId":2,"assetCode":"USD","maxAmount":40.'"$CC"',"signedByAllOwners":true,"medallionGuaranteed":false}' | jq -r .id)
expect "uploaded LOA waits for ADA review" "$(check "$id" | jq -r '.documents[0].status')" "PENDING_ADA"
expect "an advisor cannot do ADA review" "$(jpost "$IAM/authorizations/$loa/ada/approve" -H 'X-User: fa-boris' -d '{}' | jq -r .code)" "HO_REQUIRED"
expect "Home Office approves (ADA)" "$(jpost "$IAM/authorizations/$loa/ada/approve" -H 'X-User: ho-helen' -d '{"note":"signatures checked"}' | jq -r .status)" "ADA_APPROVED"
expect "re-check finds the new LOA" "$(check "$id" | jq -r '.authorization.type + " " + (.authorization.id|tostring)')" "LOA $loa"
submit "$id" >/dev/null
expect "completed" "$(wait_order "$id" COMPLETED)" "COMPLETED"
expect "LOA consumed in IAM by the order ref" "$(curl -s "$IAM/accounts/7/authorizations" | jq -r ".[] | select(.id==$loa) | .status + \" \" + .consumedByTransferRef")" "USED ORD-$id"

echo "== 3b. Document override: Home Office waives LOA_REQUIRED for one order"
id=$(create 7 2 USD "41.$CC")
expect "ineligible without a document" "$(check "$id" | jq -r .decision)" "INELIGIBLE"
expect "override by HO" "$(jpost "$EL/orders/$id/document-overrides" -H 'X-User: ho-victor' -d '{"conditionCode":"LOA_REQUIRED","reason":"Original LOA on file at the branch"}' | jq -r '.status + " " + .lastEligibility.warnings[0].code')" "ELIGIBLE DOCUMENT_OVERRIDDEN"
jpost "$EL/orders/$id/cancel" -d '{}' >/dev/null

echo "== 4. Four-eyes approval (HO), impersonation, then cancel of a draft"
id=$(create 3 1 USD "3500.$CC" fa-anna)
expect "approval required" "$(check "$id" | jq -r .approvalRequired)" "true"
expect "submit before approval" "$(submit "$id" | jq -r .code)" "APPROVAL_REQUIRED"
expect "an advisor cannot approve" "$(jpost "$EL/orders/$id/approve" -H 'X-User: fa-anna' -d '{}' | jq -r .code)" "APPROVER_NOT_AUTHORIZED"
expect "HO acting as the advisor cannot approve either" "$(jpost "$EL/orders/$id/approve" -H 'X-User: ho-helen' -H 'X-Impersonate: fa-anna' -d '{}' | jq -r .code)" "APPROVER_NOT_AUTHORIZED"
expect "an advisor cannot impersonate Home Office" "$(curl -s -H 'X-User: fa-anna' -H 'X-Impersonate: ho-helen' "$EL/orders" | jq -r .code)" "IMPERSONATION_DENIED"
expect "ho-helen approves" "$(jpost "$EL/orders/$id/approve" -H 'X-User: ho-helen' -H 'X-Correlation-Id: demo-approve-1' -d '{}' | jq -r .approvedBy)" "ho-helen"
submit "$id" >/dev/null
expect "completed" "$(wait_order "$id" COMPLETED)" "COMPLETED"
id=$(create 3 1 USD "12.$CC")
expect "a DRAFT can be canceled" "$(jpost "$EL/orders/$id/cancel" -d '{"canceledBy":"ho-victor"}' | jq -r .status)" "CANCELED"

echo "== 5. Account configuration and registration rules (dry run)"
expect "AML hold + transfers suspended (account 11)" "$(dry 11 2 USD 100)" "INELIGIBLE STANDARD ACCOUNT_RESTRICTED,TRANSFERS_SUSPENDED"
expect "UTMA -> custodian's account" "$(dry 9 2 USD 100)" "INELIGIBLE STANDARD UTMA_BENEFIT_RULE"
expect "contribution over 7 500 (owner 25)" "$(dry 7 5 USD 8000)" "INELIGIBLE IRA_CONTRIBUTION IRA_CONTRIBUTION_LIMIT_EXCEEDED"
expect "Roth IRA -> owner (25): early penalty" "$(dry 5 7 USD 100)" "ELIGIBLE IRA_DISTRIBUTION EARLY_DISTRIBUTION_PENALTY"
expect "legended security (Rule 144)" "$(dry 10 14 EDU-LOCK 5)" "INELIGIBLE STANDARD RESTRICTED_SECURITY"

echo "== 6. Prices: last trade vs end-of-day close"
q=$(curl -s "$PF/market/quotes/AAPL")
if [[ $(jq -r '.eodClose // empty' <<<"$q") != "" ]]; then
  jq -r '"  AAPL last \(.lastPrice) (\(.lastTradeAt)), EOD close \(.eodClose) on \(.eodDate), previous \(.previousClose), change \(.changePct)%, session \(.session)"' <<<"$q"
  expect "valuation of account 3 priced at EOD close" "$(curl -s "$PF/accounts/3/valuation?priceBasis=EOD" | jq -r .priceBasis)" "EOD"
else
  echo "  (no AAPL bars yet - run scripts/seed-stocks.sh to load prices and daily bars)"
fi

echo "== 7. ACH relationships: link a bank with micro-deposits (account 6, joint A+B)"
for rid in $(curl -s "$IAM/accounts/6/bank-relationships" | jq -r '.[] | select(.status=="PENDING" or .status=="APPROVED") | .id'); do
  curl -s -X DELETE "$IAM/bank-relationships/$rid" >/dev/null # previous demo run
done
rel=$(jpost "$IAM/accounts/6/bank-relationships" -d '{"accountOwnerName":"Anna Client-A","bankName":"Demo Federal Bank","routingNumber":"011000015","accountNumber":"000123456'"$CC"'","bankAccountType":"CHECKING","nickname":"Joint checking"}')
rid=$(jq -r .id <<<"$rel")
expect "created PENDING, name matches an owner, number masked" "$(jq -r '.status + " " + (.ownerNameMatches|tostring) + " " + .accountNumberLast4' <<<"$rel")" "PENDING true 56$CC"
expect "deposit before verification" "$(dryach 6 "$rid" INCOMING 100)" "INELIGIBLE BANK_RELATIONSHIP_NOT_APPROVED"
expect "wrong micro-deposit amounts" "$(jpost "$IAM/bank-relationships/$rid/verify" -d '{"amounts":[0.99,0.98]}' | jq -r .code)" "VERIFICATION_FAILED"
amounts=$(curl -s "$IAM/bank-relationships/$rid/sandbox/micro-deposits" | jq -c '{amounts: .amounts}')
expect "verified with the micro-deposits" "$(jpost "$IAM/bank-relationships/$rid/verify" -d "$amounts" | jq -r .status)" "APPROVED"
expect "deposit to the new link" "$(dryach 6 "$rid" INCOMING 100)" "ELIGIBLE "
expect "withdrawal to a link approved today" "$(dryach 6 "$rid" OUTGOING 10)" "INELIGIBLE BANK_COOLING_OFF"
expect "bank account in another name (rel 6)" "$(dryach 14 6 INCOMING 100)" "INELIGIBLE THIRD_PARTY_BANK_ACCOUNT,BANK_RELATIONSHIP_NOT_APPROVED"
expect "withdrawals disabled by IAM configuration (UTMA 9)" "$(dryach 9 1 OUTGOING 100)" "INELIGIBLE ACH_DIRECTION_DISABLED,BANK_RELATIONSHIP_NOT_FOUND"
expect "Roth IRA contribution for 2025 after April 15" "$(dryach 5 7 INCOMING 1000 2025)" "INELIGIBLE IRA_TAX_YEAR_INVALID"
expect "Roth IRA withdrawal 2600 (policy: approval from 2500)" "$(dryach 5 7 OUTGOING 2600 | cut -d' ' -f2)" "APPROVAL_REQUIRED"

echo "== 8. ACH deposit: queue -> bank clearing (~15 s) -> funds on hold"
dep=$(ach 1 1 INCOMING "500.$CC")
check "$dep" >/dev/null
submit "$dep" >/dev/null
expect "sent to clearing" "$(wait_order "$dep" PROCESSING 5)" "PROCESSING"
expect "settled after clearing" "$(wait_order "$dep" COMPLETED 40)" "COMPLETED"
c=$(curl -s "$PF/accounts/1/cash" | jq '.[] | select(.currency=="USD")')
jq -r '"  account 1: cash \(.cash), withdrawable \(.withdrawable), holds \(.holds | map(.amount) | add // 0)"' <<<"$c"
expect "deposit is on hold (not withdrawable yet)" "$(jq -r "[.holds[] | select(.amount == 500.$CC)] | length > 0" <<<"$c")" "true"
over=$(jq -r '.withdrawable + 1' <<<"$c")
expect "withdraw more than withdrawable" "$(dryach 1 1 OUTGOING "$over" | cut -d' ' -f2)" "INSUFFICIENT_WITHDRAWABLE"
wd=$(ach 1 1 OUTGOING "20.$CC")
check "$wd" >/dev/null
submit "$wd" >/dev/null
expect "withdrawal settled" "$(wait_order "$wd" COMPLETED 40)" "COMPLETED"

echo "== 9. ACH return R01 (insufficient funds at the bank): magic cents .01"
ret=$(ach 7 4 INCOMING "77.01")
expect "eligible" "$(check "$ret" | jq -r .decision)" "ELIGIBLE"
submit "$ret" >/dev/null
expect "bank returned it before completion -> REJECTED" "$(wait_order "$ret" REJECTED 40)" "REJECTED"
expect "return code on the order" "$(curl -s "$EL/orders/$ret" | jq -r .reasonCode)" "R01"
expect "withdrawals blocked after a return" "$(dryach 7 4 OUTGOING 10 | cut -d' ' -f2)" "RECENT_ACH_RETURN"

echo "== 10. Policies: configuration over code"
curl -s "$EL/policies/effective?accountId=5" | jq -r '.[] | select(.key | startswith("ach.")) | "  \(.key) = \(.value)  [\(.source)]"'
expect "only Home Office may change a policy" "$(curl -s -X PUT -H 'Content-Type: application/json' -H 'X-User: fa-anna' "$EL/policies/ach.single-limit" -d '{"scope":"GLOBAL","value":5}' | jq -r .code)" "HO_REQUIRED"

echo "== 11. Securities journal -> rebalance check of the model portfolio (account 3, model Growth)"
sec=$(curl -s "$PF/accounts/3/positions" | jq -r '[.[] | select(.assetType=="SECURITY" and .quantity >= 10)] | first | .assetCode // empty')
if [[ -n "$sec" ]]; then
  evals=$(curl -s "$PF/accounts/3/rebalance/evaluations" | jq 'length')
  id=$(create 3 6 "$sec" $(( RUN % 5 + 1 ))) # to the joint account A+B: first-party, brokerage
  check "$id" >/dev/null
  submit "$id" >/dev/null
  expect "JNLS completed ($sec)" "$(wait_order "$id" COMPLETED)" "COMPLETED"
  sleep 2
  expect "drift evaluated after the transfer" "$(( $(curl -s "$PF/accounts/3/rebalance/evaluations" | jq 'length') > evals ))" "1"
  sleep 1
  expect "REBALANCE_REQUIRED alert for account 3" "$(( $(alerts 3 REBALANCE_REQUIRED) > 0 ))" "1"
  curl -s "$PF/accounts/3/drift" | jq -r '"  rebalance required: \(.rebalanceRequired)", (.drifts // .positions // [] | .[] | "    \(.assetCode) target \(.targetPct)% actual \(.actualPct)% drift \(.driftPp) pp\(if .outsideBand then "  OUTSIDE BAND" else "" end)")'
else
  echo "  (account 3 holds no securities yet - run scripts/seed-stocks.sh)"
fi

echo "== 12. Alerts (AlertService)"
sleep 2
expect "TRANSFER_RECEIVED for the ACH deposit (account 1)" "$(( $(alerts 1 TRANSFER_RECEIVED) > 0 ))" "1"
expect "ACH_RETURNED for account 7" "$(( $(alerts 7 ACH_RETURNED) > 0 ))" "1"
expect "NEW_BANK_LINKED for account 6" "$(( $(alerts 6 NEW_BANK_LINKED) > 0 ))" "1"
curl -s "$AL" | jq -r '.[0:6][] | "  [\(.severity)] \(.type)  account \(.accountId // "-")  \(.orderRef // "")  \(.title)"'
curl -s "$AL/summary" | jq -c .

echo "== 13. Audit trail and statistics"
curl -s "$EL/audit-events" | jq -r '.[0:4][] | "  \(.action)  \(.description)"'
curl -s "$EL/metrics/transfer-statistics" | jq -c .

if [[ $FAILED -ne 0 ]]; then echo "Some expectations FAILED"; exit 1; fi
echo "All expectations met."
