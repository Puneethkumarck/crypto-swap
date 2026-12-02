# Tasks

## 1. A send reaches BitGo once

- [ ] 1.1 Add `stubSendCoinsEmptyResponse` to `BitGoStubs` (WireMock `Fault.EMPTY_RESPONSE`), and an integration test in `BitGoSendIntegrationTest` asserting one `sendcoins` POST and a `WalletServerException`, never `SendNotTakenException`. Verify it fails on the default client (two POSTs).
- [ ] 1.2 Add `io.github.openfeign:feign-java11` to `custody-service/custody-service/build.gradle` and a `feign.Client` bean (`Http2Client` on HTTP/1.1) to `BitGoFeignConfiguration`. Verify test 1.1 passes.
- [ ] 1.3 Add a business test in `TransferBusinessTest`: the first send is answered with `EMPTY_RESPONSE`, the look-up finds the transfer, a completed result is published, there is one `sendcoins` POST and one look-up. Verify it passes.

## 2. A refused connection is still not sent

- [ ] 2.1 Add an integration test that builds the BitGo client with `FeignClientBuilder` (same client name) against a closed local port, wraps it in a `BitGoWalletAdapter`, and asserts a send throws `SendNotTakenException`. Verify it passes on the JDK client.
- [ ] 2.2 Add `HttpTimeoutException` and `HttpConnectTimeoutException` rows (both not taken) to `BitGoSendNotTakenTest`, and update the comment on `isNotTaken` to name the client that sends a POST once. Verify the unit test passes.

## 3. Docs and the full gate

- [ ] 3.1 Record in `docs/agents/harness.md` that custody-service's BitGo client runs on `feign-java11` (#91), and update the learnings entry that says it still runs on the default client. Verify by reading both.
- [ ] 3.2 Run `make check` and verify it exits 0. The existing tests of every other BitGo call (addresses, transfers, look-ups, fees, webhooks) pass on the new client.
