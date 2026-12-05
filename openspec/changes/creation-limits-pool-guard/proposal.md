# Proposal

## Why

Anyone can create an Exchange without an account, and each Exchange takes a Deposit Address from a bounded pool per Asset, so one script can create Exchanges until the pool is empty and every Guest is refused (#46, story of #3). Today an empty pool also answers a sanitised 500, so the website shows a broken page instead of saying why. ADR-0027 settles how the service knows who is asking: one header the ingress sets, counted in exchange-service's MySQL, stored only as a keyed hash.

## What Changes

- exchange-service reads the Guest's address only from the `X-Client-IP` header the ingress sets (ADR-0027). A creation without it, or with a value that is not one IP address literal, is refused with 400 `CSW-EXC-0001`. `X-Forwarded-For`, `Forwarded` and the connection's remote address are never read.
- The address is reduced to an IP key: an HMAC-SHA256 under a configured secret, of the IPv4 address or of the IPv6 address's /64 prefix. The key is never logged, put in an event or Workflow input, answered or shown on the Ops Console.
- Creation is limited per IP key, after a replay is answered and after the pause check, and before the Estimate or any other service call:
  - **Rate limit**: each creation attempt that reaches the check is recorded with its key and time. One that finds more than the configured number of attempts in the configured window, its own included, is refused with 409 `CSW-EXC-0027`.
  - **Open-Exchange cap**: an Exchange keeps its creator's IP key until it is funded (its first deposit is recorded) or expired. A creation is refused with 409 `CSW-EXC-0028` when the configured number of Exchanges already carry the key.
  - A ShedLock job deletes attempt records older than the window. This is exchange-service's first ShedLock job, so ShedLock and its table are added.
- An empty Deposit Address pool (custody-service's 409 `CSW-CUS-0002`) now refuses creation with 409 `CSW-EXC-0029`, naming the Asset, and no Exchange is left behind. Any other refusal by custody-service stays a sanitised 500. custody-service-client turns that 409 into its own exception. exchange-service-client's `createExchange` takes the client address and sends it as `X-Client-IP`.
- custody-service raises an alert when an Asset's pool falls below a configured level. It publishes the gauges `deposit.address.pool.remaining` and `deposit.address.pool.low` per Asset, and logs at ERROR each assignment that leaves the pool below its level.
- The website shows its own message beside the Review button when creation is refused for being over either limit, for an empty pool, or because an operator paused creation (`CSW-EXC-0021`, which today falls under "Other refusal"). Every entry is kept.
- `docs/agents/harness.md`'s Layout rows for exchange-service, custody-service and the website say what changed.

## Capabilities

### New Capabilities
- `creation-limits`: per-IP limits on creating Exchanges in exchange-service. Covers where the address comes from, the IP key and what may never hold it, the rate limit and the open-Exchange cap, when the key is cleared, and the clean-up of attempt records.

### Modified Capabilities
- `exchange-creation`: "Other services unavailable at creation". Custody-service's empty-pool 409 is no longer a sanitised 500 but 409 `CSW-EXC-0029`. Creation requires the `X-Client-IP` header.
- `deposit-address-pool`: a new requirement for the low-pool alert against a configured level per Asset.
- `exchange-creation-website`: "Refusals are shown inline with the entries kept" gains its own messages for the limits, the empty pool and a paused creation.

## Impact

- **exchange-service**:
  - A Flyway migration (V10 on today's main): the `exchange_creation_attempt` table, a nullable `creation_ip_key` column on `exchange` with an index, and the `shedlock` table.
  - New configuration: the HMAC secret is a new required secret (`CREATION_IP_KEY_SECRET`), and the limits and the job's schedule are configuration.
  - New error codes 27 to 29. The guest OpenAPI document gains no parameter for the header.
- **exchange-service-client**: `createExchange` gains a `clientIp` parameter. This is a source-incompatible change for its callers, which today are only this repo's tests.
- **custody-service and custody-service-client**: new low-level configuration per Asset, two gauges, and `DepositAddressPoolEmptyException` in the client. **Because the change touches `custody-service/`, the pull request waits for a human at step 8** (as the hand-off comment said).
- **Website**: four messages in `ExchangeFlow`.
- **Deployment**: the ingress must strip and set `X-Client-IP` (ADR-0027). Until it does, every creation is refused with 400.
