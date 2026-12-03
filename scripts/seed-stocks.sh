#!/usr/bin/env bash
# Seeds the PostgreSQL database (docker compose) with real stocks and their latest market price
# from Yahoo Finance, plus test investor accounts holding those stocks.
#
#   docker compose up -d --build      # start DB + app (Flyway creates the schema)
#   ./scripts/seed-stocks.sh          # load quotes and test portfolios
#   TICKERS="AAPL IBM" ./scripts/seed-stocks.sh
#
# If EsPortfolio (microservice, :8082) is running, the same quotes are loaded there through its API
# and the IAM test accounts 3, 6, 10 and 14 receive stock positions (only positions they do not have yet).
#
# Re-running is safe: prices are refreshed, accounts and positions that already exist are kept.
# Requires: curl, jq, docker compose.
set -euo pipefail

cd "$(dirname "$0")/.."

TICKERS=${TICKERS:-"AAPL MSFT GOOGL AMZN NVDA TSLA META JPM V KO"}
APP_URL=${APP_URL:-http://localhost:8080}
QUOTE_URL="https://query1.finance.yahoo.com/v8/finance/chart"
PORTFOLIO_URL=${PORTFOLIO_URL:-http://localhost:8082}
PSQL=(docker compose exec -T postgres psql -U postgres -d transactions -v ON_ERROR_STOP=1 -q)

for bin in curl jq docker; do
  command -v "$bin" >/dev/null || { echo "error: '$bin' is required" >&2; exit 1; }
done

echo "==> Waiting for the application to finish migrations ($APP_URL)"
for _ in $(seq 1 60); do
  curl -sf "$APP_URL/api/assets" >/dev/null && break
  sleep 2
done
curl -sf "$APP_URL/api/assets" >/dev/null || { echo "error: app is not reachable at $APP_URL" >&2; exit 1; }

sql_file=$(mktemp)
trap 'rm -f "$sql_file"' EXIT
echo "BEGIN;" >"$sql_file"

echo "==> Fetching quotes from Yahoo Finance"
loaded=()
quotes=()
for t in $TICKERS; do
  json=$(curl -sf -m 15 -A "Mozilla/5.0" "$QUOTE_URL/$t?range=1d&interval=1d" || true)
  row=$(jq -r --arg t "$t" '
      .chart.result[0].meta // empty
      | select(.regularMarketPrice != null and .instrumentType == "EQUITY")
      | [$t, ((.longName // .shortName // $t) | .[0:120] | gsub("'"'"'"; "'"''"'")),
         (.currency | ascii_upcase), (.regularMarketPrice | tostring), (.regularMarketTime | tostring)]
      | @tsv' <<<"${json:-{\}}" 2>/dev/null || true)
  if [[ -z "$row" ]]; then
    echo "   ! $t: no quote, skipped" >&2
    continue
  fi
  IFS=$'\t' read -r code name currency price ts <<<"$row"
  printf "   %-6s %10s %s  %s\n" "$code" "$price" "$currency" "$name"
  cat >>"$sql_file" <<SQL
INSERT INTO asset (code, type, name, currency, quantity_scale, status, last_price, price_as_of)
VALUES ('$code', 'SECURITY', '$name', '$currency', 0, 'ACTIVE', $price, to_timestamp($ts))
ON CONFLICT (code) DO UPDATE SET name = EXCLUDED.name, currency = EXCLUDED.currency,
    last_price = EXCLUDED.last_price, price_as_of = EXCLUDED.price_as_of;
SQL
  loaded+=("$code")
  quotes+=("$code|$name|$currency|$price|$ts")
done

if [[ ${#loaded[@]} -eq 0 ]]; then
  echo "error: no quotes were loaded (no internet access?)" >&2
  exit 1
fi

# Test investors: account number, owner, type, status, USD cash (BROKERAGE only).
accounts=(
  "MD200001S|Investor-Anna|BROKERAGE|ACTIVE|25000"
  "MD200002S|Investor-Boris|BROKERAGE|ACTIVE|8000"
  "MD200003S|Fund-Custody|CUSTODY|ACTIVE|0"
  "MD200004S|Investor-Frozen|BROKERAGE|FROZEN|1500"
)

echo "==> Creating test portfolios"
i=0
for a in "${accounts[@]}"; do
  IFS='|' read -r num owner type status cash <<<"$a"
  cat >>"$sql_file" <<SQL
INSERT INTO account (account_num, owner_alias, account_type, status, settlement_currency)
VALUES ('$num', '$owner', '$type', '$status', 'USD') ON CONFLICT (account_num) DO NOTHING;
SQL
  if [[ "$cash" != "0" ]]; then
    cat >>"$sql_file" <<SQL
INSERT INTO account_position (account_id, asset_code, quantity)
SELECT id, 'USD', $cash FROM account WHERE account_num = '$num'
ON CONFLICT (account_id, asset_code) DO NOTHING;
SQL
  fi
  # Deterministic quantities: every account holds a different subset of the stocks.
  j=0
  for code in "${loaded[@]}"; do
    if (( (i + j) % 3 != 2 )); then
      qty=$(( (j + 1) * 10 + i * 25 ))
      cat >>"$sql_file" <<SQL
INSERT INTO account_position (account_id, asset_code, quantity)
SELECT id, '$code', $qty FROM account WHERE account_num = '$num'
ON CONFLICT (account_id, asset_code) DO NOTHING;
SQL
    fi
    j=$((j + 1))
  done
  echo "   $num $owner ($type, $status)"
  i=$((i + 1))
done

echo "COMMIT;" >>"$sql_file"
"${PSQL[@]}" <"$sql_file"

echo "==> Portfolio market value (positions x last price)"
"${PSQL[@]}" -P pager=off <<'SQL'
SELECT a.id, a.account_num, a.owner_alias, a.account_type, a.status,
       COUNT(*) FILTER (WHERE s.type = 'SECURITY')                        AS stocks,
       ROUND(SUM(p.quantity * s.last_price) FILTER (WHERE s.type = 'SECURITY'), 2) AS stocks_value_usd,
       COALESCE(MAX(p.quantity) FILTER (WHERE s.code = 'USD'), 0)          AS cash_usd
FROM account a
JOIN account_position p ON p.account_id = a.id
JOIN asset s ON s.code = p.asset_code
WHERE a.account_num LIKE 'MD2000%'
GROUP BY a.id ORDER BY a.id;
SQL
if curl -sf "$PORTFOLIO_URL/api/portfolio/assets" >/dev/null; then
  echo "==> EsPortfolio ($PORTFOLIO_URL): loading the same quotes"
  for q in "${quotes[@]}"; do
    IFS='|' read -r code name currency price ts <<<"$q"
    body=$(jq -n --arg n "${name//\'\'/\'}" --arg c "$currency" --argjson p "$price" --argjson t "$ts" \
      '{type:"SECURITY", name:$n, currency:$c, quantityScale:0, status:"ACTIVE", lastPrice:$p, priceAsOf:($t|todate)}')
    curl -sf -X PUT -H 'Content-Type: application/json' -d "$body" "$PORTFOLIO_URL/api/portfolio/assets/$code" >/dev/null \
      && printf "   %-6s %10s\n" "$code" "$price"
  done
  # End-of-day history: one month of daily bars (a bar of a session still in progress is skipped) (official close = EOD price, adjusted close for splits/dividends).
  # The last bar becomes eodClose/eodDate, the one before it previousClose.
  echo "==> EsPortfolio: daily bars (1 month) for EOD prices"
  for code in "${loaded[@]}"; do
    bars=$(curl -sf -m 15 -A "Mozilla/5.0" "$QUOTE_URL/$code?range=1mo&interval=1d" | jq -c '
      .chart.result[0] as $r | ($r.meta.gmtoffset // 0) as $off
      | ($r.meta.currentTradingPeriod.regular // {start: 0, end: 0}) as $session
      | [range(0; ($r.timestamp | length)) as $i
         # today'"'"'s bar is not an end-of-day bar until the regular session has closed
         | select($r.timestamp[$i] < $session.start or now >= $session.end)
         | {date: ((($r.timestamp[$i] + $off) | todate)[0:10]),
            open: $r.indicators.quote[0].open[$i], high: $r.indicators.quote[0].high[$i],
            low: $r.indicators.quote[0].low[$i], close: $r.indicators.quote[0].close[$i],
            adjClose: ($r.indicators.adjclose[0].adjclose[$i] // null), volume: $r.indicators.quote[0].volume[$i]}
         | select(.open != null and .high != null and .low != null and .close != null)
         | .open |= (. * 100 | round / 100) | .high |= (. * 100 | round / 100)
         | .low |= (. * 100 | round / 100) | .close |= (. * 100 | round / 100)
         | .adjClose |= (if . == null then null else (. * 100 | round / 100) end)]' 2>/dev/null || true)
    if [[ -n "$bars" && "$bars" != "[]" ]]; then
      curl -sf -X PUT -H 'Content-Type: application/json' -d "$bars" "$PORTFOLIO_URL/api/portfolio/market/bars/$code" \
        | jq -r '"   \(.code): \('"$(jq 'length' <<<"$bars")"') bars, EOD close \(.eodClose) on \(.eodDate), previous \(.previousClose), session \(.session)"' \
        || echo "   $code: bars rejected"
    else
      echo "   $code: no bar history from Yahoo, skipped"
    fi
  done
  # IAM accounts: 3 Client-A brokerage, 6 joint A+B, 10 Edu-Trust custody, 14 Client-C brokerage.
  i=0
  for acc in 3 6 10 14; do
    have=$(curl -s "$PORTFOLIO_URL/api/portfolio/accounts/$acc/positions" | jq -r '.[].assetCode')
    j=0
    for code in "${loaded[@]}"; do
      if (( (i + j) % 3 != 2 )) && ! grep -qx "$code" <<<"$have"; then
        qty=$(( (j + 1) * 5 + i * 10 ))
        curl -sf -X PUT -H 'Content-Type: application/json' -d "{\"quantity\":$qty}" \
          "$PORTFOLIO_URL/api/portfolio/accounts/$acc/positions/$code" >/dev/null
      fi
      j=$((j + 1))
    done
    i=$((i + 1))
  done
  echo "==> EsPortfolio valuation"
  for acc in 3 6 10 14; do
    curl -s "$PORTFOLIO_URL/api/portfolio/accounts/$acc/valuation" \
      | jq -r '"   account \(.accountId): \(.positions|length) positions, total \(.totalsByCurrency)"'
  done
fi
echo "Done. Assets: $APP_URL/api/assets   Accounts: $APP_URL/api/accounts   Swagger: $APP_URL/swagger-ui.html"
