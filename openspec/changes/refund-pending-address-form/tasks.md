# Tasks

## 1. The Exchange aggregate

- [x] 1.1 Test first in `ExchangeTest`. The Stage-to-Status test maps `REFUND_ADDRESS_MISSING` to `REFUND_PENDING`. The transition test lists `REFUND_ADDRESS_MISSING` to `REFUND_TRIGGERED`, to `REFUND_FAILED` and to `REFUND_UNAVAILABLE`, and `isDelayed` is false in `REFUND_ADDRESS_MISSING`. Then change `Exchange.Stage.status()`, the table (each new change with `statusChanged`), `isDelayed` and the class comments. Verify with `ExchangeTest`.
- [x] 1.2 Test first in `ExchangeRefundTest`. Cover `awaitsRefundAddress` and `isRefundDecided` in each case: no address, address given, other refund Stages and before the refund. Cover `giveRefundAddress`: it records the address with a `RefundAddressGiven` event and no Stage change, and throws `RefundAddressNotWantedException` outside `REFUND_ADDRESS_MISSING` or with an address on file. Cover `refundSteps` from `REFUND_ADDRESS_MISSING`, with the whole expected `ExchangeChangeResult` list (Status change to Failed, then the `RefundRequested` to the given address), plus `stopRefundUnavailable` and `failRefundRequest` from it. Then implement them, with `RefundAddressGiven` in `model.events` and `RefundAddressNotWantedException` in `domain.exceptions`. Add a lifecycle fixture `RefundFixtures.refundAddressMissingExchange` (and `refundAddressGivenExchange`) that walks the transitions. Verify with `ExchangeRefundTest`.
- [x] 1.3 Test first in `ActionSecretHashTest`. `matches` is true for the secret that made the hash and false for any other, and compares with `MessageDigest.isEqual`. Then implement it. Verify with `ActionSecretHashTest`.

## 2. Domain services

- [x] 2.1 Test first in `ExchangeCommandHandlerTest.RefundTests`. `stopWithoutRefundAddress` logs at INFO (no ERROR), and its Status change is Refund Pending. `requestRefund` from `REFUND_ADDRESS_MISSING` with an address publishes the Status change and the transfer request, or moves to `REFUND_UNAVAILABLE`. `refundUnrequested` moves an Exchange with the address given to `REFUND_FAILED`, and changes nothing with no address. `giveRefundAddress` saves and publishes `RefundAddressGiven`, and throws when no address is wanted. Each new or changed method gets a `shouldWriteNothing...` run-twice test. Then implement them. Verify with `ExchangeCommandHandlerTest`.
- [x] 2.2 Test first in `RefundRequesterTest`. Two cases: an Exchange in `REFUND_ADDRESS_MISSING` with an address reads the fee estimate (BTC) and requests the refund, while one without an address reads nothing and changes nothing. Then switch the guard to `isRefundDecided`. Verify with `RefundRequesterTest`.
- [x] 2.3 Test first in a new `RefundAddressServiceTest`. Cover the order: unknown Exchange is 404; wrong secret is `ActionSecretRefusedException`, with no validator call and no write; no address wanted is 409, with no validator call. An invalid address throws `InvalidAddressException` with role `REFUND` and writes nothing; a valid address is given through the handler. Then implement `RefundAddressService` and `ActionSecretRefusedException`. Verify with `RefundAddressServiceTest`.
- [x] 2.4 `ExchangeRepositoryAdapter` translates `OptimisticLockingFailureException` to `ConcurrentChangeException.ofExchange`. Prove it test first in `ExchangeRepositoryAdapterIntegrationTest` with a stale version.

## 3. Outbox, signal and Workflow

- [x] 3.1 Test first in `ExchangeWorkflowImplTest`, as a new `@Nested` group. When `requestRefund` gives null and `isRefundPending` is true, the Workflow keeps running after 30 days on the time-skipping environment. Once signalled, it requests the refund again and goes on to the result and Posting until it completes. A second null after the signal completes it, with an explicit `willReturn(null)`. A signal sent twice requests one refund. When `isRefundPending` is false (nothing to refund, failed), it completes without waiting. Then add `ExchangeWorkflow.refundAddressGiven`, `RefundActivities.isRefundPending` with its `RefundActivitiesImpl` test, and the wait in `refund()`, removing `TODO(#31)`. Verify with `ExchangeWorkflowImplTest` and `RefundActivitiesImplTest`.
- [x] 3.2 Test first in `TemporalExchangeWorkflowSignalsTest`. `refundAddressGiven` signals the Workflow, retries on a not-started Workflow or an unavailable Temporal, and logs at ERROR when the Workflow has closed. Then add it to the `ExchangeWorkflowSignals` port and the adapter. Verify with `TemporalExchangeWorkflowSignalsTest`.
- [x] 3.3 Test first in `ExchangeOutboxHandlerTest` and the `OutboxEventPublisher` test: `RefundAddressGiven` is scheduled as a `RefundAddressSignalEntry` keyed by the Exchange ID, and the handler hands that entry to `refundAddressGiven`, throwing when that throws. Then implement it. Verify with both tests, and with `ExchangeOutboxHandlerIntegrationTest` signalling a running Workflow.

## 4. Guest route and read

- [x] 4.1 Add `RefundAddressRequest` (redacted `toString`) and `GuestRoutes.REFUND_ADDRESS` to `exchange-service-api`, with fixtures in its `testFixtures` (`GuestExchangeFixtures`). Add the `CreateExchangeRequestTest`-style validation test for the new record. Verify with that test and japicmp in `make check-changed`.
- [x] 4.2 Test first in `GuestMapper`'s test: `NO_REFUND_ADDRESS` only while a Refund Address is wanted, and `REFUNDING` with no amount once one is given. Then change `toRefundResponse`. Verify with the mapper test.
- [x] 4.3 Add `ErrorCodes.ACTION_SECRET_REFUSED` (27) and `REFUND_ADDRESS_NOT_WANTED` (28) and the `GlobalExceptionHandler` mappings (403, 409, and 409 for `ConcurrentChangeException` as now). Add `POST` to `GuestExchangeController`. Test first in `GuestExchangeControllerIntegrationTest`, covering 200 with the read body, 400 `CSW-EXC-0001` (no secret, blank or long address), 400 `CSW-EXC-0016`, 403 `CSW-EXC-0027` (also for an Exchange that wants no address), 404, 409 `CSW-EXC-0028`, and 503 when custody-service is unavailable. No answer body may carry the secret, its hash or the address. Verify with that test.
- [x] 4.4 Update `RouteAdmissionIntegrationTest`'s pinned routes and regenerate `exchange-service/openapi/guest-api.json` from `OpenApiDriftIntegrationTest`'s output. Verify with both tests.

## 5. Business test

- [x] 5.1 In `ExchangeRefundBusinessTest`, the no-Refund-Address case runs end to end with stubs. The deposit outside the limits reads Refund Pending, `NO_REFUND_ADDRESS`, `delayed` false, with no transfer request. A POST with a wrong secret answers 403 and changes nothing. A POST with the secret answers 200 `REFUNDING`. Then the transfer request is for the deposit less the fee estimate, to the given address, and the custody and ledger results lead to Refunded with the hash. The Status topic carries Confirming, Refund Pending, Failed and Refunded, in order. Shared steps go in `common/` helpers. Verify with `ExchangeRefundBusinessTest`.

## 6. Website

- [x] 6.1 Regenerate the client (`npm run generate:api` with the downloaded Node, or the Gradle task) and add `giveRefundAddress` to `guest-api.ts`. Test first in `guest-api.test.ts`: the POST body carries the address and secret, and the 403, 409 and 503 answers map to `Result`. Verify with `./gradlew :website:unitTest`.
- [x] 6.2 Test first in `ExchangeStatus.test.tsx`. Cover:
  - Refund Pending with the secret: reason, fees and no-Margin note, form with the Asset's network.
  - Without the secret: no form, and the saved-link sentence.
  - `REFUNDING` in Refund Pending.
  - A submit sending the trimmed address and secret, then showing the answer.
  - The 400 message kept with the address.
  - The 403 sentence.
  - The 409 re-read.
  - The 503 retry message.
  - An empty submit sending nothing.
  - The button disabled in flight.
  - No `name` on the input.
  - The Failed section no longer showing `NO_REFUND_ADDRESS`.

  Then implement the `RefundPending` section and the form in `ExchangeStatus.tsx`, and update its top comment. Verify with `./gradlew :website:unitTest`.

## 7. Docs and checks

- [x] 7.1 Rewrite the exchange-service and website rows of `docs/agents/harness.md`'s Layout table for Refund Pending, the route, the signal and the form, and grep the repo for leftover `TODO(#31)`, "#31's" and `REFUND_ADDRESS_MISSING` comments that say "waits for an operator". Verify with `grep -rn "TODO(#31)" exchange-service website/src` returning nothing.
- [x] 7.2 Run `make fast`, then `make check-changed`, the full check since an `-api` module and the OpenAPI document changed, and fix what fails. Verify that `make check-changed` exits 0.

## 8. Review fixes

- [x] 8.1 The route takes an `Idempotency-Key`, stored on the Exchange (V10): a replay with the same key and address answers the Exchange as it is, the same key with another address 422. Test first in `ExchangeRefundTest`, `RefundAddressServiceTest`, `ExchangeCommandHandlerTest`, `ExchangeEntityMapperTest`, `ExchangeRepositoryAdapterIntegrationTest` and `GuestExchangeControllerIntegrationTest`; regenerate `guest-api.json` and the website client.
- [x] 8.2 `ExchangeServiceClient.giveRefundAddress`, tested in `ExchangeServiceClientTest`; `ExchangeRefundBusinessTest` gives the address through it, and sends it twice to see one refund.
- [x] 8.3 The closed-Workflow ERROR says an operator must send the refund (`TemporalExchangeWorkflowSignalsTest`).
- [x] 8.4 `InvalidRefundAddressRequestProvider` in testFixtures, shared by `RefundAddressRequestTest` and the controller test; the controller tests compare the saved Exchange whole.
- [x] 8.5 The website form sends one key per address, caps the field at 128, asks to check the address on any other refusal, and keeps an action's answer over an older read (`ExchangeStatus.test.tsx`, `guest-api.test.ts`, `creation-secrets.test.ts`).
