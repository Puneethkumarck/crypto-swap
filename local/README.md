# Running crypto-swap on a laptop

`local/sandbox.sh up` runs the whole system against vendor test environments, for manual testing (#220). The website and exchange-service share one origin at http://localhost:3100, as in production (ADR-0023). The CI side of vendor checks is #47.

| Part | Where it runs | Port |
| --- | --- | --- |
| Website (Next.js dev server), behind an nginx proxy | host, compose | 3000, proxy 3100 |
| exchange-service | host | 8070 (management 9070) |
| custody-service | host | 8071 (management 9071) |
| venue-service | host | 8072 (management 9072) |
| ledger-service | host | 8073 (management 9073) |
| compliance-service | host | 8074 (management 9074) |
| MySQL 8.4, one database and user per service | compose | 3307 |
| Kafka | compose | 9092 |
| Temporal dev server and its UI | compose | 7233, UI 8233 |
| BitGo Express, against BitGo's test environment | compose | 3080 |
| Binance stub | compose | 8090 |

## Vendors

- **BitGo:** the real test environment, with Hoodi testnet Ether (`hteth`) and its test tokens (`hteth:tusdt`, `hteth:tusdc`).
- **Didit:** the real sandbox, Transaction monitoring product.
- **Binance:** a stub (`binance-stub/stub.py`). Binance's Spot testnet serves only `/api`, not the `/sapi` wallet endpoints that venue-service calls for every quote, so venue-service cannot run against it.
- **Postmark:** the test token `POSTMARK_API_TEST`, which accepts mail and delivers none.

What the Binance stub does:

- **Prices and fees** come from its tables. A price can be changed with `STUB_PRICE_<SYMBOL>`.
- **Deposit addresses** are your `STUB_ETH_FUNDING_ADDRESS`, so testnet coins that custody-service sweeps there stay yours.
- **Deposit amounts** are read from the chain by transaction hash.
- **Orders** fill at the table price.
- **Withdrawals** complete after 20 seconds with a made-up hash. Nothing reaches the chain, so payouts are not real.

To force a test case while the stub runs, change its switches:

```bash
curl -s localhost:8090/__stub/config                                   # show
curl -s localhost:8090/__stub/config -d '{"fill_ratio": "0.6"}'        # part-filled orders
curl -s localhost:8090/__stub/config -d '{"reject_orders": true}'      # refused orders
curl -s localhost:8090/__stub/config -d '{"withdraw_status": 5}'       # failed withdrawals
```

## Setup

1. Install Docker, a Java 25 JDK (or set `SANDBOX_JAVA`) and the website's Node version.
2. Copy `local/sandbox.env.example` to `~/.crypto-swap-sandbox.env`, `chmod 600` it, and fill it in. The file lives outside the repo; set `SANDBOX_ENV_FILE` to use another path.

| Variable | Where it comes from |
| --- | --- |
| `BITGO_ACCESS_TOKEN` | BitGo test: Personal Settings, Access Tokens. Wallet View all, Spend and Full Administrative Access, with a spending limit |
| `BITGO_WEBHOOK_SECRET` | `POST /api/v2/webhook/secret` for the enterprise, called with a short-lived token that has Enterprise Full Administrative Access |
| `BITGO_ETH_WALLET_ID`, `BITGO_ETH_HOLDING_WALLET_ID` | The two Hoodi wallets' IDs (Self-Custody, Multi-Signature) |
| `BITGO_ETH_HOLDING_ADDRESS` | The holding wallet's receive address |
| `BITGO_ETH_WALLET_PASSPHRASE`, `BITGO_ETH_HOLDING_WALLET_PASSPHRASE` | The wallet passwords chosen when creating them |
| `BITGO_WEBHOOK_BASE_URL` | A public HTTPS URL that reaches port 8071, from a tunnel such as `ngrok http 8071` or `cloudflared tunnel --url http://localhost:8071` |
| `DIDIT_API_KEY` | Didit console: the sandbox API key (`sk_test_…`) |
| `STUB_ETH_FUNDING_ADDRESS` | An Ethereum address you control on Hoodi, such as a browser wallet. Not a BitGo wallet that custody-service uses: custody registers webhooks on those, so a sweep to "Binance" would arrive as a deposit into custody's own wallet |

New BitGo wallets need test Ether: the enterprise gas tank (at least 0.01) and one first deposit per wallet. The Hoodi proof-of-work faucet at hoodi-faucet.pk910.de works when the others are empty.

Every variable in the env file reaches every service, so it can also shorten exchange-service's timers and limits for a test day. Defaults are in its `application.yml`:

| Variable | Default | For |
| --- | --- | --- |
| `EXCHANGE_DEPOSIT_WINDOW` | `PT24H` | Deposit window (late deposits, DP scenarios) |
| `EXCHANGE_LATE_DEPOSIT_WINDOW`, `EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN`, `EXCHANGE_HOLDING_MOVE_DELAY` | `P7D` | Cooldown deposits and holding-wallet moves |
| `EXCHANGE_APPROVAL_THRESHOLD`, `EXCHANGE_APPROVAL_TIMEOUT` | `0.02`, `PT24H` | Awaiting Approval |
| `EXCHANGE_SWEEP_TIMEOUT`, `EXCHANGE_VENUE_CREDIT_TIMEOUT`, `EXCHANGE_PAYOUT_TIMEOUT`, `EXCHANGE_REFUND_TIMEOUT` | `PT2H` | "Taking longer than usual" |
| `CREATION_MAX_OPEN_UNFUNDED`, `CREATION_RATE_MAX_ATTEMPTS` | `3`, `10` | Creation limits. Every request through the proxy comes from one address, so raise these for a test day |
| `DEPOSIT_CONFIRMATIONS_ETH` | `12` | Confirmations before a deposit counts |

## Run

```bash
local/sandbox.sh up       # compose stack, jars, services, website; waits for health
local/sandbox.sh status
local/sandbox.sh down     # stops the services and the website, then the compose stack (data volumes stay)
```

Logs are in `local/.run/<service>.log`. The Ops Console uses the local operator key in exchange-service's `application-local.yml`.

## Evidence

Request and response payloads for each test case are recorded in two places:

- **Your calls:** `python3 -I local/capture.py <case-id> <METHOD> <url> [json-body] [-H 'Name: value']` sends one request and appends it, with its answer, to `local/.run/evidence/<case-id>.jsonl`. Authorization headers and `actionSecret` are redacted. Example: `python3 -I local/capture.py HP-02 GET 'http://localhost:3100/v1/guest/estimates?send=ETH&receive=USDT&side=SEND&amount=0.1'`.
- **Binance:** the stub appends every call it receives, with its answer, to `local/.run/binance-stub.jsonl`.

## Known limits

- **BTC cannot run on testnet.** custody-service, exchange-service and compliance-service accept only mainnet BTC address formats, so custody's BTC wallets are placeholders here. Their webhook reconciliation logs an error every 10 minutes, and the Ethereum wallets carry on.
- **No webhooks without a tunnel.** If `BITGO_WEBHOOK_BASE_URL` is empty, custody-service registers no webhooks at BitGo and no deposit is ever seen. With a URL, it registers them on start (`application-local.yml` leaves that off for plain laptop runs).
- **Payouts are not real.** Binance withdrawals are stubbed.
- **Old deposits need an archive node.** The stub reads a multisig sweep from the balance change in its block. The default public RPC serves balances for about the last 128 blocks (25 minutes), and venue-service asks within 30 seconds, so this is enough unless the stub was down. Set `STUB_ETH_RPC_URL` to an archive endpoint otherwise.
- **Hoodi token decimals are assumed to be 6** for `hteth:tusdt` and `hteth:tusdc` (the stub's `TOKEN_DECIMALS`). Check when minting test tokens.
