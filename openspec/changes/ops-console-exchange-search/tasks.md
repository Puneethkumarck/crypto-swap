# Tasks

## 1. Contracts and fixtures

- [x] 1.1 Add `SubjectType.EXCHANGE` to the domain and `exchange-service-api` enums, with a mapper test
- [x] 1.2 Add `OpsRoutes` constants, `ExchangeStage` and the ops response records to `exchange-service-api`, with response fixtures in exchange-service's `OpsExchangeFixtures`
- [x] 1.3 Add a Posting response and a page of Postings to `ledger-service-api`'s `PostingFixtures`, and `ComplianceRecordFixtures` to `compliance-service-api`'s test fixtures

## 2. Domain

- [x] 2.1 `ListExchangesQuery` with page, size and length bounds, unit-tested
- [x] 2.2 `ExchangeSummary`, `ExchangeSummaryPage`, and `ExchangeRepository.search` / `existsByPublicId`
- [x] 2.3 `ExchangeQueryHandler.search`: Status to Stages from `Stage.status()`, an empty page for a Status no Stage maps to, unit-tested
- [x] 2.4 Ledger models (`Posting`, `PostingEntry`, `PostingPage`, `LedgerAccount`, `EntrySide`, `ListPostingsQuery`) and `PostingProvider`
- [x] 2.5 Compliance models (`ComplianceRecord` and its parts, `ScreeningResult`, `ReviewOutcome`) and `ComplianceRecordProvider`
- [x] 2.6 `ExchangeQueryHandler.postingsOf` / `complianceRecordOf`: not transactional, 404 before any call for an unknown Exchange, unit-tested

## 3. Persistence

- [x] 3.1 Migration `V4__36_exchange_search.sql`: the stored generated hash column (with a comment on the table rewrite), the search indexes and `exchange_search_view` without the secret hash, email or idempotency key
- [x] 3.2 `ExchangeSearchViewEntity`, its Specification repository and `ExchangeRepositoryAdapter.search` / `existsByPublicId`, with integration tests for each filter, case-insensitive address and hash, whole-value match, combined filters and newest-first paging

## 4. Clients

- [x] 4.1 Add `ledger-service-client` to exchange-service, `application.clients.ledger.url` in the main, local and test configuration, and `@EnableResilientMethods`
- [x] 4.2 `PostingsStubDefinition` and `LedgerServiceStubs`; `ComplianceRecordStubDefinition` on `ComplianceServiceStubs`
- [x] 4.3 `LedgerServicePostingAdapter` with its mapper: success, page passed on, three tries then 503 on 5xx and reset, recovery after one 503, 4xx once then 500, another Exchange's Posting refused
- [x] 4.4 `ComplianceServiceRecordAdapter` with its mapper: success, empty record, three tries then 503, 4xx once then 500, another Exchange's record refused
- [x] 4.5 Generalise `SERVICE_UNAVAILABLE`'s comment and the 503 handler's log line from creation to any request

## 5. Ops Console routes

- [x] 5.1 `OpsExchangeMapper`, unit-tested
- [x] 5.2 `OpsExchangeController` with the four routes and their bounds
- [x] 5.3 Controller integration tests: search by each filter, invalid parameters, view with and without a deposit, 404, non-UUID, Postings and compliance record through the stubs with each failure answer, 401 on each route, no action secret hash in any body, and no operator action recorded by the reads
- [x] 5.4 Operator actions read under `EXCHANGE` (integration test with a recorded Exchange action and a creation action)
- [x] 5.5 Pin the four new routes in `RouteAdmissionIntegrationTest`

## 6. Business test and docs

- [x] 6.1 `OpsExchangeBusinessTest`: a Guest creates an Exchange and its deposit is confirmed; an operator finds it by Deposit Address and by transaction hash, views its Stage history and deposit, and reads its Postings and compliance record from the stubs
- [x] 6.2 `docs/agents/harness.md`: the new routes and the `ledger-service-client` line
- [ ] 6.3 `make check-changed` passes
