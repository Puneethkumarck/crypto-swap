# Proposal

## Why

custody-service's BitGo client runs on Feign's default client, which is built on `HttpURLConnection`. When a connection ends before an answer arrives, `HttpURLConnection` sends a request again by itself, POST included (`sun.net.http.retryPost`, on by default). #25 found this for Binance in venue-service and fixed it there (PR #89). A send sent twice that way would reach BitGo before ADR-0022's guards (the claim, and the `sequenceId` look-up before any resend) see anything.

While writing this change we found that today's `sendcoins` already goes out once. A WireMock `EMPTY_RESPONSE` test shows one POST on the default client. The reason is that Feign's default client streams a request body (`DefaultClient` sets fixed-length streaming mode when `disableRequestBuffering` is on, its default), and `HttpURLConnection` never resends a streamed request (`sun.net.www.http.HttpClient`). Binance's order POST has no body, so venue-service did see the resend. So the BitGo guarantee rests on a default of Feign's client that nothing pins. This change pins it by moving the client onto one that sends any request once (#91, parent #3). It is hardening, not a fix of an observed double send.

## What Changes

- The BitGo Feign client runs on the JDK HTTP client (`feign-java11`'s `Http2Client`, pinned to HTTP/1.1), as venue-service's Binance client does. That client sends a request once and retries only a connection it could not make.
- A send whose connection BitGo closes without an answer reaches BitGo once. Its outcome is unknown, so the transfer stays in flight, and the next attempt looks the send up under its dedupe key instead of sending again.
- A refused connection still means BitGo never took the send, so the attempt is forgotten and the transfer may be sent again.
- Every other BitGo call keeps its current behaviour on the new client: issuing and checking an address, reading a transfer, the look-up by `sequenceId`, the fee estimate, and listing, adding and removing webhooks.
- `docs/agents/harness.md` records the new dependency, and the learnings entry that says the BitGo client still runs on the default client is updated.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `custody-transfers`: the requirement "A request is recorded before it is sent and sent once" now also says that the HTTP client never resends a send by itself. It gains scenarios for a connection closed without an answer, and for the other BitGo calls working on the same client.

## Impact

- `custody-service/custody-service/build.gradle`: adds `io.github.openfeign:feign-java11`. Its version comes from the Spring Cloud BOM, as in venue-service.
- `BitGoFeignConfiguration`: gains a `feign.Client` bean, applied to the BitGo client only.
- `BitGoWalletAdapter`: only the comment on `isNotTaken` changes. Its classification is the same.
- Tests: a check that the BitGo client runs on the JDK client; a BitGo stub with WireMock's `EMPTY_RESPONSE` fault; integration tests for a single POST and for a refused connection; a business test for a transfer that stays in flight; JDK timeout rows in `BitGoSendNotTakenTest`.
- No API, contract, database or configuration-key change.
