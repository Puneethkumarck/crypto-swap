#!/usr/bin/env bash
# Runs crypto-swap on a laptop against vendor test environments (#220): the compose stack, the five
# services from their boot jars, and the website's dev server behind http://localhost:3100.
#
#   local/sandbox.sh up       start everything and wait until each service is healthy
#   local/sandbox.sh status   show what is running
#   local/sandbox.sh down     stop the services and the website, then the compose stack
#
# Secrets come from SANDBOX_ENV_FILE (default ~/.crypto-swap-sandbox.env); values are never printed.
set -euo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)
LOCAL="$ROOT/local"
RUN="$LOCAL/.run"
ENV_FILE=${SANDBOX_ENV_FILE:-$HOME/.crypto-swap-sandbox.env}
SERVICES=(ledger compliance custody venue exchange)

# The services need Java 25: SANDBOX_JAVA, else the first Java 25 found (java_home, SDKMAN, the PATH).
java_bin() {
  if [[ -n "${SANDBOX_JAVA:-}" ]]; then echo "$SANDBOX_JAVA"; return; fi
  local candidate
  for candidate in "$(/usr/libexec/java_home -v 25 2> /dev/null)/bin/java" \
    $(ls -d "$HOME"/.sdkman/candidates/java/25* 2> /dev/null | sed 's#$#/bin/java#') java; do
    if "$candidate" -version 2>&1 | grep -q 'version "25'; then echo "$candidate"; return; fi
  done
  echo "No Java 25 found; set SANDBOX_JAVA" >&2
  exit 1
}

port_of() {
  case $1 in
    exchange) echo 8070 ;; custody) echo 8071 ;; venue) echo 8072 ;; ledger) echo 8073 ;; compliance) echo 8074 ;;
  esac
}

load_env() {
  if [[ ! -f "$ENV_FILE" ]]; then
    echo "No env file at $ENV_FILE; see local/README.md" >&2
    exit 1
  fi
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
  local missing=()
  for name in BITGO_ACCESS_TOKEN BITGO_WEBHOOK_SECRET DIDIT_API_KEY BITGO_ETH_WALLET_ID BITGO_ETH_WALLET_PASSPHRASE \
    BITGO_ETH_HOLDING_WALLET_ID BITGO_ETH_HOLDING_ADDRESS BITGO_ETH_HOLDING_WALLET_PASSPHRASE STUB_ETH_FUNDING_ADDRESS; do
    [[ -n "${!name:-}" ]] || missing+=("$name")
  done
  if ((${#missing[@]})); then
    echo "Missing from $ENV_FILE: ${missing[*]}" >&2
    exit 1
  fi
}

service_env() {
  local service=$1 port
  port=$(port_of "$service")
  local common=(
    SPRING_PROFILES_ACTIVE=local
    SERVER_PORT="$port"
    MANAGEMENT_PORT=$((port + 1000))
    DATABASE_HOST=localhost
    DATABASE_PASSWORD="${LOCAL_DATABASE_PASSWORD:-local-only}"
    API_ERROR_DOCS_URL="http://localhost:3100/errors"
  )
  case $service in
    exchange)
      common+=(ESTIMATE_MARGIN="${ESTIMATE_MARGIN:-0.005}" WEBSITE_URL="http://localhost:3100") ;;
    custody)
      common+=(
        BITGO_ETH_COIN=hteth
        BITGO_USDT_ERC20_COIN=hteth:tusdt
        BITGO_USDC_ERC20_COIN=hteth:tusdc
        # BTC cannot run on testnet yet (custody accepts only mainnet BTC addresses), so its wallets are
        # placeholders; their webhook reconciliation fails and logs, and the Ethereum wallets carry on.
        BITGO_BTC_COIN="${BITGO_BTC_COIN:-tbtc4}"
        BITGO_BTC_WALLET_ID="${BITGO_BTC_WALLET_ID:-000000000000000000000000000000ff}"
        BITGO_BTC_WALLET_PASSPHRASE="${BITGO_BTC_WALLET_PASSPHRASE:-unused}"
        BITGO_BTC_HOLDING_WALLET_ID="${BITGO_BTC_HOLDING_WALLET_ID:-000000000000000000000000000000fe}"
        BITGO_BTC_HOLDING_ADDRESS="${BITGO_BTC_HOLDING_ADDRESS:-unused}"
        BITGO_BTC_HOLDING_WALLET_PASSPHRASE="${BITGO_BTC_HOLDING_WALLET_PASSPHRASE:-unused}"
      ) ;;
    venue)
      common+=(BINANCE_BASE_URL="http://localhost:8090" BINANCE_API_KEY=stub BINANCE_SECRET_KEY=stub) ;;
  esac
  printf '%s\n' "${common[@]}"
}

service_args() {
  # With a public URL for BitGo's webhooks, custody registers them (application-local.yml turns that off).
  if [[ $1 == custody && -n "${BITGO_WEBHOOK_BASE_URL:-}" ]]; then
    echo "--application.schedule.transfer-webhook-reconciliation.enabled=true"
  fi
}

jar_of() {
  ls "$ROOT/$1-service/$1-service/build/libs/$1-service-"*-SNAPSHOT.jar 2>/dev/null | grep -v -e plain -e fixtures | head -1
}

wait_healthy() {
  local service=$1 url
  url="http://localhost:$(($(port_of "$service") + 1000))/actuator/health"
  for _ in $(seq 1 90); do
    if curl -fs "$url" > /dev/null 2>&1; then
      echo "  $service healthy"
      return 0
    fi
    if ! kill -0 "$(cat "$RUN/$service.pid")" 2> /dev/null; then
      echo "  $service exited; last lines of $RUN/$service.log:" >&2
      tail -20 "$RUN/$service.log" >&2
      return 1
    fi
    sleep 2
  done
  echo "  $service not healthy after 3 minutes; see $RUN/$service.log" >&2
  return 1
}

up() {
  load_env
  mkdir -p "$RUN"
  echo "Starting the compose stack"
  docker compose -f "$LOCAL/compose.yaml" up -d --wait mysql kafka
  docker compose -f "$LOCAL/compose.yaml" up -d temporal bitgo-express binance-stub proxy
  echo "Building the service jars"
  (cd "$ROOT" && ./gradlew -q $(for s in "${SERVICES[@]}"; do printf ':%s-service:%s-service:bootJar ' "$s" "$s"; done))
  for service in "${SERVICES[@]}"; do
    if [[ -f "$RUN/$service.pid" ]] && kill -0 "$(cat "$RUN/$service.pid")" 2> /dev/null; then
      echo "  $service already running"
      continue
    fi
    local env_lines=() args=()
    while IFS= read -r line; do env_lines+=("$line"); done < <(service_env "$service")
    while IFS= read -r line; do [[ -n $line ]] && args+=("$line"); done < <(service_args "$service")
    nohup env "${env_lines[@]}" "$(java_bin)" -jar "$(jar_of "$service")" ${args[@]+"${args[@]}"} < /dev/null \
      > "$RUN/$service.log" 2>&1 &
    echo $! > "$RUN/$service.pid"
    echo "  $service starting on port $(port_of "$service")"
  done
  for service in "${SERVICES[@]}"; do
    wait_healthy "$service"
  done
  if ! { [[ -f "$RUN/website.pid" ]] && kill -0 "$(cat "$RUN/website.pid")" 2> /dev/null; }; then
    (cd "$ROOT/website" && NEXT_PUBLIC_EXCHANGE_API_URL="" nohup npm run dev < /dev/null > "$RUN/website.log" 2>&1 &
      echo $! > "$RUN/website.pid")
    for _ in $(seq 1 60); do curl -fs -o /dev/null http://localhost:3000/ && break; sleep 2; done
  fi
  echo "Ready: http://localhost:3100 (Temporal UI http://localhost:8233, stub switches http://localhost:8090/__stub/config)"
}

status() {
  docker compose -f "$LOCAL/compose.yaml" ps --format 'table {{.Service}}\t{{.Status}}'
  for service in "${SERVICES[@]}" website; do
    if [[ -f "$RUN/$service.pid" ]] && kill -0 "$(cat "$RUN/$service.pid")" 2> /dev/null; then
      echo "$service running (pid $(cat "$RUN/$service.pid"))"
    else
      echo "$service stopped"
    fi
  done
}

down() {
  for service in website "${SERVICES[@]}"; do
    if [[ -f "$RUN/$service.pid" ]]; then
      pkill -P "$(cat "$RUN/$service.pid")" 2> /dev/null || true
      kill "$(cat "$RUN/$service.pid")" 2> /dev/null || true
      rm -f "$RUN/$service.pid"
      echo "  $service stopped"
    fi
  done
  docker compose -f "$LOCAL/compose.yaml" down
}

case ${1:-} in
  up) up ;;
  status) status ;;
  down) down ;;
  *) echo "usage: local/sandbox.sh up|status|down" >&2; exit 2 ;;
esac
