# Tasks

## 1. The BitGo client sends a POST once

- [x] 1.1 Add an integration test that asserts the `bitgo` Feign context's `feign.Client` (from `FeignClientFactory`) is an `Http2Client`. Verify that it fails on the default client.
- [x] 1.2 Add `io.github.openfeign:feign-java11` to `custody-service/custody-service/build.gradle`, and a `feign.Client` bean (`Http2Client` on HTTP/1.1) to `BitGoFeignConfiguration`. Verify that test 1.1 passes.
- [x] 1.3 Add `stubSendCoinsEmptyResponse` to `BitGoStubs` (WireMock `Fault.EMPTY_RESPONSE`), and an integration test in `BitGoSendIntegrationTest`. It asserts one `sendcoins` POST and a `WalletServerException`, never a `SendNotTakenException`. Verify that it passes on the JDK client.
- [x] 1.4 Add a business test to `TransferBusinessTest`. The first send is answered with `EMPTY_RESPONSE` and the look-up finds the transfer. It asserts that a completed result is published, with one `sendcoins` POST and one look-up. Verify that it passes.

## 2. A refused connection is still not sent

- [x] 2.1 Add an integration test that builds the BitGo client with `FeignClientBuilder` (same client name) against a closed local port, and wraps it in a `BitGoWalletAdapter`. It asserts that a send throws `SendNotTakenException`. Verify that it passes on the JDK client.
- [x] 2.2 Add `HttpTimeoutException` and `HttpConnectTimeoutException` rows to `BitGoSendNotTakenTest`, both reported as taken. Update the comment on `isNotTaken` to name the client that sends a POST once. Verify that the unit test passes.

## 3. Every call ends within its timeouts

- [x] 3.1 Add `DeadlineClientTest` with a `StalledBodyServer` test fixture (headers and one byte of a promised body, then the connection held). It asserts an `HttpTimeoutException` within the timeouts, the whole answer handed over when the body comes, and a refused connection's `ConnectException`. Verify that the stalled call hangs on a bare `Http2Client`.
- [x] 3.2 Add `DeadlineClient` and wrap the `Http2Client` bean in it. Update `BitGoFeignConfigurationIntegrationTest` to assert the wrapper around the JDK client. Verify that 3.1 passes.
- [x] 3.3 Add an integration test in `BitGoSendIntegrationTest`: a send answered with a stalled body reaches the server once and is reported as `WalletServerException`. Verify that it passes.

## 3a. Review round 2

- [x] 3a.1 Add a gzip variant to `StalledBodyServer` (`Content-Encoding: gzip`, no body bytes) and a `DeadlineClientTest` on it. Verify that it hangs: `Http2Client` reads the gzip header inside `execute`, before the old deadline started.
- [x] 3a.2 Add a `DeadlineClientTest` of a POST answered 307, with options that follow redirects. Verify that it fails: `Http2Client` rebuilds its `HttpClient` from the Feign options and follows the redirect.
- [x] 3a.3 Run the call and the body's read together under one deadline in `DeadlineClient`, and hand the delegate options that never follow a redirect. Verify that 3a.1 and 3a.2 pass.
- [x] 3a.4 Add `stubSendCoinsRedirecting` to `BitGoStubs` and integration tests in `BitGoSendIntegrationTest`: a send answered 301, 302, 303, 307 or 308 reaches BitGo once, nothing reaches the Location, and it is reported as `TransferUnconfirmedException`; a gzipped answer that stalls is reported as `WalletServerException`. Verify that they pass.
- [x] 3a.5 Compare `DeadlineClientTest`'s whole answer with one recursive comparison.

## 4. Docs and the full gate

- [x] 4.1 Record in `docs/agents/harness.md` that custody-service's BitGo client runs on `feign-java11` (#91). Sharpen the #25 learnings entry: the default client resends a POST without a body, and Feign streams a body, which `HttpURLConnection` never resends. Verify by reading both.
- [x] 4.2 Run `make check` and verify that it exits 0. The existing tests of every other BitGo call (addresses, transfers, look-ups, fees, webhooks) pass on the new client.
