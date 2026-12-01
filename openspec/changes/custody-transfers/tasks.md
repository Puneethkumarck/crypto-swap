# Tasks

## 1. Contracts and messaging plumbing

- [x] 1.1 Add `RequestTransferCommand`, `TransferPurpose`, `TransferSettledEvent`, `TransferOutcome`, `ReleaseDepositAddressCommand`, `NetworkFeeResponse` and `CustodyTopics` to `custody-service-api`, with fixtures and invalid-request providers; verify `RequestValidationTest` covers each field constraint (`RequestTransferTest` covers each purpose's required and forbidden fields)
- [x] 1.2 Add `inbound` to `EventRouting`, drop the binder-wide `key.serializer`, send the outbox key as UTF-8 bytes; verify `EventRoutingTest`, `CustodyOutboxHandlerTest` and `OutboxEventPublisherIntegrationTest` pass
- [x] 1.3 Copy `PayloadValidatingConsumer`, `NonRetryableMessageException`, `DeadLetterConsumer` and `EventHandler` from venue-service; verify their unit tests

## 2. Deposit Address release

- [x] 2.1 `DepositAddress.release()` and `DepositAddressCommandHandler.handle(ReleaseDepositAddress)`; verify unit tests for held, released twice, reassigned and reservation-only slots
- [x] 2.2 `releaseDepositAddress` binding and its dead-letter binding; verify a business test that a record frees the address and a bad record is dead-lettered

## 3. Transfer aggregate

- [x] 3.1 Copy `domain.statemachine` from venue-service; verify `StateMachineTest`
- [x] 3.2 `Transfer`, `StatusHistory`, `TransferChangeResult`, `TransferSettled`, `TransferStateMachineException`, `Asset.feeAsset()`; verify unit tests for every transition, the listed-transitions test and the status map
- [x] 3.3 `V3__22_create_transfer.sql`, entities, mapper and `TransferRepositoryAdapter`; verify an integration test that saves and reads back a transfer with its history and refuses a second reference

## 4. Wallet sends and fee estimates

- [x] 4.1 Extend `BitGoProperties` (passphrases, holding wallet, fee estimate size) with redacted `toString`; verify a unit test that no secret is printed
- [x] 4.2 `Wallet.send`, `Wallet.findSent`, `Wallet.estimateNetworkFee` in the BitGo adapter with stub definitions for sendcoins, transfer by sequenceId and tx/fee; verify integration tests for each answer: success, refusal, unavailable, broken, not found, pending approval

## 5. Transfer flow

- [x] 5.1 `TransferCommandHandler` (record, complete, fail) and `TransferService` (checks, reconcile, send); verify unit tests for new, finished, in-flight found, in-flight not found, refusal, unavailable, unconfirmed, invalid destination and each return-deposit check
- [x] 5.2 `TransferEventPublisher` and the result mapper; verify the result reaches the topic keyed by the Exchange ID or Deposit Address
- [x] 5.3 `requestTransfer` binding and its dead-letter binding; verify a business test that the consumer retries a 503, then dead-letters and counts it

## 6. Fee estimate route

- [x] 6.1 `InternalNetworkFeeController` on `/internal/v1/network-fees/{asset}` with error mapping; verify a controller integration test (200, 400, 503, 500)
- [x] 6.2 `CustodyServiceClient.estimateNetworkFee`; verify the client integration test

## 7. Business tests and docs

- [x] 7.1 `TransferBusinessTest` and `DepositAddressReleaseBusinessTest`, and the fee estimate through the client; verify every spec scenario they name passes
- [x] 7.2 Update `docs/agents/harness.md` (custody-service row and messaging) and the local profile; verify `make check` exits 0

## Workflow follow-up

- Review with fresh agents, record learnings, archive the change, open the pull request and leave it for a human (custody-service, funds out).
