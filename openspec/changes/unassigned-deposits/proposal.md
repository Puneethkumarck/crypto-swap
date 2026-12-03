## Why

custody-service already publishes a deposit to an address no Exchange holds, keyed by the Deposit Address and with no Exchange ID, and can return such a deposit (`RETURN_DEPOSIT`). Today exchange-service drops it with a log line, so the sender's coins sit in custody unseen and unrecorded (#3, story 80; #44). The human decided on #44 how the Ledger records them and how much a return sends.

## What Changes

- exchange-service consumes deposit notifications and deposit drops that carry no Exchange ID. Each one becomes an **unassigned deposit**, identified by the vendor's transfer ID and its Deposit Address. It has a state-machine lifecycle in exchange-service's database (ADR-0011) and no timers of its own.
- Once it has the confirmations its Asset needs, the deposit is recorded in the Ledger: `DEBIT CUSTODY / CREDIT OWED_TO_UNKNOWN_SENDERS`.
- New Ops Console routes:
  - `GET /ops/v1/unassigned-deposits` lists unassigned deposits newest first, a page at a time. Each entry carries the vendor's transfer ID, and a returned deposit carries its return and the return's hash.
  - `POST /ops/v1/unassigned-deposits/{unassignedDepositId}/return` returns a deposit to an address the operator gives. It takes an `Idempotency-Key`, and custody-service validates the address for the deposit's Asset.
- How much is returned:
  - BTC and ETH: the whole deposit less custody-service's current network fee estimate. A deposit no larger than its fee is refused.
  - USDT and USDC: the whole token amount, and we pay the ETH fee.
- The return is sent to custody-service as a `RETURN_DEPOSIT` transfer request. Its reference is derived from the transfer ID and the Deposit Address, plus an attempt number, so it is sent once and a failed return can be sent again. The request and its operator action commit in one transaction (ADR-0026).
- exchange-service consumes custody-service's transfer results for these returns. A completed return records its hash and is recorded in the Ledger: `DEBIT OWED_TO_UNKNOWN_SENDERS / CREDIT CUSTODY` and a network fee `DEBIT NETWORK_FEES / CREDIT CUSTODY` in the fee's Asset. For BTC and ETH, the fee estimate withheld from the sender is credited to `NETWORK_FEES`.
- ledger-service contract (**BREAKING** for the `-api` records; no baseline is published, so japicmp is skipped):
  - `PostingRequestedEvent` and `PostingProcessedEvent` get a nullable `exchangeId` and a new nullable `depositAddress`. A request needs at least one of them.
  - A Posting with no Exchange is keyed by its Deposit Address, and `posting.exchange_id` and `posting_refusal.exchange_id` become nullable.
  - New account `OWED_TO_UNKNOWN_SENDERS` (credit side).
- exchange-service's Posting-result consumer routes a result with no Exchange ID to the unassigned deposit it names, instead of dead-lettering it.
- ADR-0014's one exception is amended to cover Posting requests and results for a deposit no Exchange holds, and to record that custody-service's `RETURN_DEPOSIT` transfers already follow it. CONTEXT.md's Ledger entry names the new account.

## Capabilities

### New Capabilities
- `unassigned-deposits`: covers exchange-service's handling of deposits to addresses no Exchange holds:
  - their lifecycle from notification to Ledger record;
  - the Ops Console list and return action;
  - the return amount and fee rule;
  - the transfer request and result;
  - the Posting of the return.

### Modified Capabilities
- `ledger-postings`:
  - an eighth account;
  - a Posting carries an Exchange ID or a Deposit Address;
  - results and outbox records are keyed by the Deposit Address when there is no Exchange;
  - a request with neither is dead-lettered.
- `exchange-deposit`:
  - a deposit notification or drop with no Exchange ID is no longer skipped but goes to the unassigned deposits;
  - a Posting result with no Exchange ID goes to them instead of the dead-letter topic.
- `operator-audit-trail`: a new subject type for an unassigned deposit and a new action for its return.

## Impact

- **ledger-service**: `ledger-service-api` (`Account`, `PostingRequestedEvent`, `PostingProcessedEvent` and their fixtures), the domain Posting types, persistence (Flyway V3), the outbox key, and tests.
- **exchange-service**:
  - a new `unassigneddeposit` aggregate with its repository, view, handlers and consumers (deposit, drop, transfer result, Posting result);
  - Ops Console routes, error codes and the `exchange-service-api` response types;
  - an outbound route for `RequestTransferCommand` and an inbound binding for `custody.transfer-results.v1` with its dead-letter topic;
  - a custody-service fee-estimate adapter;
  - Flyway V5, and tests at every tier.
- **Docs**: ADR-0014, CONTEXT.md, `docs/agents/harness.md` (the exchange-service and ledger-service rows) and `docs/agents/learnings.md` (the entry about a Posting needing an Exchange ID).
- **Review**: the pull request touches `ledger-service/` and sends funds out, so it waits for a human at merge (`/issue-to-pr` step 8.3).
