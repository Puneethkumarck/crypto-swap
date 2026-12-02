# Design

## Context

exchange-service already serves the Ops Console under `/ops/v1/**`, admitted by an operator's key (ADR-0025), with an audit trail of operator actions read by subject (ADR-0026, #35). The Exchange record holds its addresses, its Stage history and, as one JSON column, its recorded deposit (#18). ledger-service answers an Exchange's Postings at `GET /internal/v1/exchanges/{exchangeId}/postings` and compliance-service its compliance record at `GET /internal/v1/compliance-records/{exchangeId}`, each through its `-client` (ADR-0017). #3 allows the Ops Console these synchronous reads ("Synchronous reads": data needed to finish the request).

## Goals / Non-Goals

**Goals:**

- Find an Exchange by Exchange ID, Status, any of its three addresses or its deposit's transaction hash.
- Show one Exchange with its Stage, Stage history and deposit, and, beside it, its Postings, its compliance record and the operator actions taken on it.
- Never show the action secret or its hash (ADR-0009).

**Non-Goals:**

- Venue Orders and transfers (#3, story 72): exchange-service keeps no copy of them yet; the issues that add them extend this view.
- Any operator action on an Exchange: the reads record nothing.
- An Ops Console client in `exchange-service-client` or any screen.
- Showing the Guest's email or the creation's idempotency key: an operator does not need them to locate coins, and leaving them out keeps personal data off the view. A later action that needs the email (#78) adds it with its own reason.

## Decisions

### Four routes, not one aggregated answer

`GET /ops/v1/exchanges` (search), `GET /ops/v1/exchanges/{id}` (the Exchange), `GET /ops/v1/exchanges/{id}/postings` and `GET /ops/v1/exchanges/{id}/compliance-record`, with the operator actions on the existing `GET /ops/v1/operator-actions?subjectType=EXCHANGE`. Every list route pages (Architecture standard; learning from #35): an Exchange's Postings can exceed one page of ledger-service's 100, and operator actions grow. Separate routes also keep the Exchange record readable while ledger-service or compliance-service is down. *Alternative:* one answer embedding everything; it would need unbounded lists or nested paging, and one outage would hide the whole view.

### Search over a database view with a Specification

Migration `V4__36_exchange_search.sql`:

- adds `deposit_transaction_hash VARCHAR(128) GENERATED ALWAYS AS (LEFT(deposit->>'$.transactionHash', 128)) STORED` with `COLLATE utf8mb4_0900_ai_ci`, so the hash compares as the address columns do, and keeps the hash's first 128 characters (the longest a search takes) so a longer hash never fails the deposit's write;
- adds indexes on `deposit_address`, `recipient_address`, `refund_address`, `deposit_transaction_hash`, `stage` and `(created_at, id)`;
- creates `exchange_search_view` selecting `id, public_id, stage, send_asset, receive_asset, send_amount, receive_amount, deposit_address, recipient_address, refund_address, deposit_transaction_hash, created_at`. It does not select `action_secret_hash`, `email` or `idempotency_key`.

`ExchangeSearchViewEntity` (`@Immutable`) maps the view; `ExchangeSearchViewJpaRepository` extends `JpaSpecificationExecutor`, and the adapter builds one predicate per filter given, AND-ed, ordered `created_at desc, id desc`. Filter-by-filter Specifications avoid JPQL's `:param is null` with a collection parameter, which Hibernate handles poorly.

Case: the columns use MySQL 8.4's default `utf8mb4_0900_ai_ci`, so equality ignores letter case. That suits Ethereum addresses and hashes (checksum casing varies) and is harmless for Base58 Bitcoin addresses, where two addresses differing only in case are not a practical risk. Matching is the whole value; no prefix or substring search.

### Status filter resolved in the domain

`Exchange.Stage.status()` is the only mapping from Stage to Status (ADR-0011). `ListExchangesQuery` carries an optional `Exchange.Status`; `ExchangeQueryHandler.search` turns it into the set of Stages that map to it and passes that set to the repository, and returns an empty page for a Status no Stage maps to yet (such as `FINISHED`) without querying. No SQL `CASE` duplicates the mapping, so a Stage added by another issue (#24) is found under its Status without touching the view.

### Domain shapes

- `domain.exchange.model.query.ListExchangesQuery(exchangeId?, status?, address?, transactionHash?, page, size)` with `DEFAULT_SIZE` 20, `MAX_SIZE` 100, `MAX_PAGE = Integer.MAX_VALUE / MAX_SIZE` (learning from #35), and `MAX_VALUE_LENGTH` 128, checked in its constructor.
- `domain.exchange.model.ExchangeSummary` and `ExchangeSummaryPage`: what the view gives.
- `ExchangeRepository.search(ListExchangesQuery, Set<Stage>)` and `existsByPublicId(UUID)`.
- `domain.exchange.PostingProvider` (`PostingPage postingsOf(ListPostingsQuery)`) and `domain.exchange.ComplianceRecordProvider` (`ComplianceRecord complianceRecordOf(UUID)`), named `{Resource}Provider` for reads (Architecture standard).
- `domain.exchange.model.ledger`: `Posting`, `PostingEntry`, `PostingPage`, `LedgerAccount`, `EntrySide`; `ListPostingsQuery(exchangeId, page, size)` with the same bounds. Amounts are `CryptoAmount` (ADR-0013).
- `domain.exchange.model.compliance`: `ComplianceRecord` with `RecipientAddressScreening`, `DepositScreening`, `ReviewDecision`, `KycDocument`, and enums `ScreeningResult`, `ReviewOutcome`; the decision reuses `ScreeningDecision`.

### Remote reads outside any transaction

`ExchangeQueryHandler.postingsOf` and `complianceRecordOf` are not `@Transactional`: they check `existsByPublicId` (its own short read-only transaction) and only then call the provider, so no connection or transaction is held across an HTTP call (Architecture standard, transaction boundaries), and an unknown Exchange is answered 404 without calling anyone.

### Adapters, errors and retries

`LedgerServicePostingAdapter` (`infrastructure.client.ledger`) and `ComplianceServiceRecordAdapter` (`infrastructure.client.compliance`) are the only callers of their clients, each with a MapStruct mapper in its `mapper` package. Each classifies a failure as `ComplianceServiceScreeningAdapter` does: an answer that broke off (`BrokenOffAnswers`), no status or a 5xx is `DependencyUnavailableException` (503 `CSW-EXC-0020`); so is an answer that cannot be used, a 2xx whose body cannot be read or lacks a required field (`DependencyUnavailableException.unusableAnswer`), as ADR-0019 says; a 4xx is `DependencyRefusedException` (sanitised 500), and so is an answer that names another Exchange. `ComplianceServiceScreeningAdapter` at creation still answers an unusable answer 500; it is left as it is here, since changing it changes creation. Each read carries `@Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)`, the standard's read retry, switched on by `@EnableResilientMethods` on `ExchangeConfiguration` as venue-service does. `ErrorCodes.SERVICE_UNAVAILABLE` and the handler's log line are generalised from "creation" to "the request"; creation keeps its code, so `exchange-creation` does not change.

The ledger client keeps its own 2 s connect and 5 s read timeouts. Three tries can take about 22 s at worst (2 s connect and 5 s read each, plus the back-off), acceptable for an operator's read and bounded.

### Contract types

`exchange-service-api` gains `OpsRoutes.EXCHANGES`, `EXCHANGE`, `EXCHANGE_POSTINGS`, `EXCHANGE_COMPLIANCE_RECORD`; `ExchangeStage` (every Stage, mapped by MapStruct so a Stage missing from it fails the build); `OpsExchangeSummaryResponse`, `OpsExchangeResponse`, `OpsDepositResponse`, `StageHistoryResponse`, `OpsPostingResponse`, `OpsPostingEntryResponse`, `OpsComplianceRecordResponse` with its nested records; and `SubjectType.EXCHANGE`. All are additions, so japicmp holds. A new `OpsExchangeController` and `OpsExchangeMapper` serve them; lists answer `PagedModel` as the existing ops routes do. The responses are allow-lists: no field for the action secret exists in any of them.

### Test data from the other services' `-api` fixtures

`PostingFixtures` in `ledger-service-api` gains a Posting response and a page of them; `compliance-service-api` gains `ComplianceRecordFixtures`. exchange-service's stubs answer with them (Testing standard; learning from #8 and #21). This puts a path under `ledger-service/` in the diff, so the pull request stays open for a human.

## Risks / Trade-offs

- [The generated column is `STORED`, so adding it rewrites the `exchange` table] → acceptable while the table is small (pre-launch); noted in the migration.
- [Case-insensitive matching on Base58 addresses could list two Exchanges for one search] → the operator sees both with their full addresses; a test proves an upper-case address still matches.
- [#24 adds Stages in parallel] → `ExchangeStage` and the MapStruct enum mapping fail the build if a Stage is missing, so the merge of `main` shows it; the Status filter needs no change.
- [ledger-service or compliance-service down] → only their route answers 503; the Exchange view still answers. A test per service proves the 503 after three tries and the recovery after one failure.
- [A compliance or ledger answer about another Exchange] → refused as unusable, with a test per adapter.
- [A compliance or ledger answer that is not JSON or lacks a field] → unavailable (ADR-0019): tried three times, then 503, with a test per adapter and per route.
