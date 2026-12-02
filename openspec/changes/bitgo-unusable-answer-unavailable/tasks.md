# Tasks

## 1. An unusable answer is an unavailable failure

- [x] 1.1 Change `WalletExceptionsTest` to expect `WalletResponseException` to be a `RetryableException` and not an `InternalException` (red), then make it extend `RuntimeException` and implement `RetryableException`, and fix its comment; verify the test passes
- [x] 1.2 Add `PayloadValidatingConsumerTest` cases showing a `WalletResponseException` is rethrown for the binder to try again, not dead-lettered at once; verify it passes
- [x] 1.3 Add a `TransferServiceTest` case: a `WalletResponseException` from the address check, and from the look-up's replacement read, leaves the transfer unfailed, gives up the claim without forgetting the send attempt, and goes back to the consumer; verify it passes
- [x] 1.4 Update the comments that say a broken answer is a 500 (`Wallet`, `BitGoWalletAdapter.fetchReplacement`, `GlobalExceptionHandler`) and check `CONTEXT.md` and `docs/agents/harness.md` for the same claim

## 2. Routes answer 503

- [x] 2.1 In `BitGoWebhookControllerIntegrationTest`, add a parameterized test that the webhook's transfer read answered 200 with a body that cannot be read, 200 without the transfer's ID, and 302 is answered 503 with `CSW-CUS-0006` and no vendor text (red); make `GlobalExceptionHandler.custodyVendorUnavailable` handle `WalletResponseException` too; verify it passes
- [x] 2.2 In `BitGoWebhookControllerIntegrationTest`, add a test that a replaced send whose replacement read answers 200 with a body that cannot be read, or 302, is answered 503 with `CSW-CUS-0006`; verify it passes
- [x] 2.3 Split `InternalNetworkFeeControllerIntegrationTest`'s broken-estimate case: a 4xx stays a sanitised 500, an estimate without its rate is 503 with `CSW-CUS-0006`; verify it passes
- [x] 2.4 Add to `InternalAddressControllerIntegrationTest` and `InternalDepositAddressControllerIntegrationTest` a broken BitGo answer (no `isValid`; no address) answered 503 with `CSW-CUS-0006`, and for the assignment the slot released; verify they pass

## 3. Business tests

- [x] 3.1 In `TransferConfirmationBusinessTest`, change the `200, not json` row of `shouldAnswerAnErrorAndChangeNothingWhenTheReplacementsReadFails` to expect 503 and fix its comment; verify it passes
- [x] 3.2 In `TransferConfirmationBusinessTest`, add a test that a webhook whose replacement read cannot be read is answered 503 and publishes nothing, and its redelivery, once the replacement reads confirmed, is answered 200 and publishes one completed result; verify it passes
- [x] 3.3 In `DepositNotificationBusinessTest`, add a test that a webhook whose transfer read answers a body that cannot be read is answered 503 and publishes nothing, and its redelivery is answered 200 and publishes the deposit once; verify it passes
- [x] 3.4 In `TransferBusinessTest`, add a test that a destination check answered without `isValid` once and then answered is tried again, neither failed nor dead-lettered, and sent once and accepted (add a `BitGoStubs` stub for a broken check then an answer); verify it passes
- [x] 3.5 In `TransferBusinessTest`, add a test that a send answered 200 with a body that cannot be read is not failed, and the next attempt's look-up by `sequenceId` completes it with one result and one send; verify it passes and that the existing send tests (`BitGoSendIntegrationTest`, `TransferServiceTest`, `TransferBusinessTest`) pass unchanged

## 4. Verification

- [ ] 4.1 Run `make check` and verify it exits 0
