# Design

## Context

`BitGoFeignClient` is a Spring Cloud OpenFeign client configured by `BitGoFeignConfiguration`. That configuration is not a `@Configuration`, so it applies to this client only. It declares no `feign.Client`, so Feign uses its default `HttpURLConnection` client. `BitGoWalletAdapter.isNotTaken` decides whether a failed send means BitGo never read it: a 429 or 418, or no status with a `ConnectException`, `UnknownHostException` or `NoRouteToHostException` cause. `TransferService` forgets the attempt only in those cases. Every other failure keeps the attempt, so the next delivery looks the send up by `sequenceId` (ADR-0022). venue-service solved the same problem for Binance in `BinanceFeignConfiguration` (#25).

On the default client, a BitGo POST with a body already goes out once. Feign's `DefaultClient` puts the connection in streaming mode for a body, and `HttpURLConnection` does not retry a streamed request. So the single-POST and refused-connection tests pass on either client. Only a test of the wiring (the `Client` the `bitgo` Feign context holds) fails without the change.

## Goals / Non-Goals

**Goals:**
- `sendcoins` reaches BitGo at most once per attempt, whatever the transport does.
- The adapter's split between "not taken" and "unknown" stays right on the new client's exceptions.

**Non-Goals:**
- No change to how the adapter classifies statuses or answers, and no change to `TransferService`.
- Connect timeouts stay "unknown", as now. Widening `isNotTaken` is a behaviour decision this issue does not make.

## Decisions

- **A `Client` bean in `BitGoFeignConfiguration`**: `new Http2Client(HttpClient.newBuilder().version(HTTP_1_1).build())`, the same as `BinanceFeignConfiguration`. It is pinned to HTTP/1.1 because the JDK client's cleartext HTTP/2 upgrade is reset by some servers. Feign passes the configured connect and read timeouts with each request, so `spring.cloud.openfeign.client.config.bitgo.*` still applies. The alternative was to switch off `sun.net.http.retryPost`, but that is a JVM-wide system property and so is easy to lose. It would also leave a client that venue-service no longer uses.
- **A deadline on the whole call, body included**: the JDK client's request timeout (Feign's read timeout) ends when the answer's headers arrive, and on Java 25 nothing times the body Feign then reads, where `HttpURLConnection` timed every read. ADR-0022's claim must outlast every call one delivery makes, each bounded by the connect and read timeouts. So the bean wraps the `Http2Client` in a `DeadlineClient`. It runs the call on the caller's thread, so a refused connection still surfaces as a `ConnectException` cause. It then reads the body on a virtual thread and waits for it until the connect plus the read timeout, counted from the start of the call, have passed. A body read in time is handed to Feign whole; otherwise the read is cancelled, the body closed and an `HttpTimeoutException` thrown, which stays "unknown". The 2 s and 5 s figures behind the claim and `TransferRetryBudgetTest` hold again. The alternative was another HTTP client with a per-read timeout (OkHttp, Apache HttpClient 5), each a new dependency with its own retry rules to switch off.
- **The JDK client's own retries**: it retries a connection it could not make (`ConnectException`, which sends nothing). Unless `jdk.httpclient.enableAllMethodRetry` is set, it retries only idempotent requests on an expired pooled connection. So a POST is never written twice.
- **Exceptions on the new client**: a refused connection still surfaces as a `ConnectException` cause, so `isNotTaken` is unchanged. Timeouts become `HttpTimeoutException` or `HttpConnectTimeoutException` (not `SocketTimeoutException`), and both stay "unknown". A connection closed without an answer is a plain `IOException`, which stays "unknown" and is reported as `WalletServerException`. `BitGoSendNotTakenTest` gains the JDK timeout rows.
- **Proving a refused connection with the real client**: WireMock cannot refuse a connection. The integration test builds a second BitGo client with Spring Cloud OpenFeign's `FeignClientBuilder` under the same client name. That gives it the same child context, `Client` bean, decoders and timeouts. It points the client at a port taken from a `ServerSocket(0)` that the test has closed (`"http://localhost:" + port`, which `verifyNoFixedTestPorts` allows). The adapter is then built around that client. No second Spring Boot context or container is started.
- **Proving the wiring**: an integration test asks Spring Cloud OpenFeign's `FeignClientFactory` for the `bitgo` context's `feign.Client` and asserts that it is an `Http2Client`. It is the one test that fails when the bean is removed. The behaviour tests below pin the guarantees whichever client is wired.
- **Proving the deadline**: WireMock cannot stall a body after its headers, so a `StalledBodyServer` test fixture answers with headers and one byte of a promised body and then holds the connection. `DeadlineClientTest` ends such a call within short timeouts, and `BitGoSendIntegrationTest` asserts that a send answered so reaches the server once and is reported as `WalletServerException`, never as not taken.
- **Proving "stays in flight"**: a business test answers the first send with `EMPTY_RESPONSE` and the look-up with the transfer. It asserts one completed result, exactly one `sendcoins` POST and one look-up. This mirrors `shouldCompleteFromTheVendorsRecordWhenTheFirstSendWasNotConfirmed`.

## Risks / Trade-offs

- [A body read that ignores the interrupt keeps its virtual thread until the connection drops.] → The caller is released at the deadline either way, and the response is closed. venue-service's `BinanceFeignConfiguration` has the same unbounded body on `main`; it is outside this issue.
- [Another process takes the closed port between the test closing it and the client connecting.] → The window is a few milliseconds on a random ephemeral port. The test would then fail, never pass falsely.
- [The JDK client drops restricted headers (`Content-Length`, `Host`, `Connection`).] → It sets them itself. The existing integration tests of every BitGo call cover the request shapes, including a `DELETE` with a body.

## Migration Plan

Deploy as usual. Rollback is reverting the bean and the dependency, which restores the default client.
