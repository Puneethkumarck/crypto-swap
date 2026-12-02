# Design

## Context

The BitGo adapter sorts every failed vendor call into three exceptions of the domain: `WalletServerException` (timeout, I/O, 5xx, 429/418), `WalletClientException` (another 4xx) and `WalletResponseException` (a 2xx body that cannot be read or lacks a field, or a 3xx). `WalletResponseException` extends `InternalException`, which `GlobalExceptionHandler` answers with a sanitised 500, and it is not a `RetryableException`, so `PayloadValidatingConsumer` dead-letters a transfer request that meets it at once. ADR-0019 counts such an answer as unavailable. See proposal.md for why.

## Goals / Non-Goals

**Goals:**
- An answer BitGo gave that custody-service cannot use is answered 503 with `CSW-CUS-0006` on every route, and is tried again by the transfer consumer, exactly as an unavailable BitGo is.

**Non-Goals:**
- Which answers count as broken: the adapter's classification (`isUnavailable`, `isRefusal`, the rest broken) stays as it is.
- The send itself: an unreadable answer to `sendcoins`, and an unusable answer to the look-up by `sequenceId`, already throw `TransferUnconfirmedException` (outcome unknown, ADR-0022), and keep doing so.
- exchange-service and `custody-service-client`: no code change (see the callers below).

## Decisions

### `WalletResponseException` becomes an unavailable failure, keeping its name

It extends `RuntimeException` and implements `RetryableException`, as `WalletServerException` does, and is no longer an `InternalException`. Its name and factories stay, so the adapter, the reconciliation job's multi-catches and the adapter's integration tests (`isInstanceOf(WalletResponseException.class)`) are unchanged, and the send tests pass unchanged (#102's third criterion).

- Alternative: throw `WalletServerException` from the adapter for a broken answer. Rejected: it loses the distinction in logs and tests between "BitGo is down" and "BitGo answered something we cannot read", which an operator reads differently.
- Alternative: subclass `WalletServerException`. Rejected: its constructor is private and the multi-catches `WalletServerException | WalletResponseException` in `TransferWebhookService` would no longer compile (alternatives in a multi-catch may not be subclasses of each other).

### One 503 handler for both

`GlobalExceptionHandler.custodyVendorUnavailable` handles `WalletServerException` and `WalletResponseException` alike: 503, `CSW-CUS-0006`, the same message naming no vendor, the exception logged at ERROR.

### The transfer consumer tries a broken answer again

Being a `RetryableException`, a `WalletResponseException` is rethrown by `PayloadValidatingConsumer`, so the binder tries the request again within its five attempts and then dead-letters it, as it does for 503. `TransferService.HeldClaim` gives up the claim without forgetting a recorded send attempt, so the next attempt looks the send up first. This is what ADR-0019 says ("a caller may retry") and what the custody-transfers spec already describes for a replacement that cannot be read ("tried again, then dead-lettered").

### Every caller of `WalletResponseException`, and what changes for it

| Caller | Before | After |
| --- | --- | --- |
| Webhook route, the transfer read (`TransferNoticeService` → `fetchTransfer`) | 500 `CSW-CUS-0004` | 503 `CSW-CUS-0006`; BitGo delivers again |
| Webhook route, the read of a send's replacement (`fetchTransfer` → `fetchReplacement`) | 500 | 503 |
| Deposit Address assignment (`DepositAddressService` → `issueDepositAddress`) | 500, slot released | 503, slot released |
| Address validation route (`AddressValidator` → `isValidAddress`) | 500 | 503 |
| Network fee route (`NetworkFeeQueryHandler` → `estimateNetworkFee`) | 500 | 503 |
| Transfer consumer: the destination check (`TransferService.refusalOf` → `AddressValidator`) | dead-lettered at once, transfer in flight | tried again, then dead-lettered; transfer in flight |
| Transfer consumer: the replacement read under `findSent` and `send` | dead-lettered at once | tried again, then dead-lettered |
| Transfer consumer: the look-up of an accepted send (`lookUpAccepted` → `findSent`) | dead-lettered at once | tried again, then dead-lettered |
| Webhook reconciliation job (`TransferWebhookService`) | caught with the other two, counted as a failed call | unchanged |
| exchange-service (`CustodyServiceAddressAdapter`, through `custody-service-client`) | custody's 500 → `DependencyUnavailableException.of` | custody's 503 `CSW-CUS-0006` → `CustodyServiceUnavailableException` → `DependencyUnavailableException.vendorUnavailable`; still unavailable to the Guest, no code change |

## Risks / Trade-offs

- [A broken answer that is a lasting fault (BitGo changes a field) now costs five attempts and about 40 s before the request is dead-lettered, instead of none] → Same budget as a 503, within `max.poll.interval.ms` (`TransferRetryBudgetTest`); the dead letter still reaches the operator, and the ERROR log names the request.
- [The webhook route answers 503 for a lasting fault, so BitGo keeps delivering] → Unchanged in kind: BitGo already delivered again on the sanitised 500, since any answer but 2xx is a failed delivery to it; only the status and code it sees change.
- `TransferConfirmationService` also injects the Wallet, but only for `holdingAddressOf`, which calls no vendor, so it meets no `WalletResponseException`.
