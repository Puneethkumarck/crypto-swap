# Tasks

## 1. ADR and configuration

- [x] 1.1 Write `docs/adr/0028-email-notices-go-through-postmarks-http-api.md` (vendor, failure classes, unknown-outcome duplicates accepted, tracking off) and point ADR-0008's email line to it; verify the file lists Context, Decision and Consequences as the other ADRs do
- [x] 1.2 Add `NotifierProperties` (`application.notifier.website-url`, `from`) and `PostmarkProperties` (`application.clients.postmark.url`, `server-token`, `message-stream`) with validation, the base `application.yml` entries and the test-profile values; verify with `NotifierPropertiesIntegrationTest` (missing token, sender or website URL fails start-up naming the property; a website URL with a path or not http(s) is refused; defaults for URL and stream)

## 2. Action tokens

- [x] 2.1 Add `ActionToken` (a value whose `toString` hides it), the `ActionTokenGenerator` port and `SecureRandomActionTokenGenerator` (32 bytes, unpadded base64url); verify with `SecureRandomActionTokenGeneratorTest` (43 characters of the base64url alphabet, two calls differ) and `ActionTokenTest`
- [x] 2.2 Add the Flyway migration `V13__41_notice_and_action_token.sql` (`exchange_action_token`, `exchange_notice`), the `ActionTokenRepository` port (`save`, `hashesFor`) and its JPA adapter; verify with `ActionTokenRepositoryAdapterIntegrationTest` (saved hashes read back for their Exchange only; no column holds the token)
- [x] 2.3 Add `ActionCredentials.admits(Exchange, presented)` (secret or any token hash, constant time, no early exit); verify with `ActionCredentialsTest` (secret, a token, another Exchange's token, wrong value, no tokens)
- [x] 2.4 Make `ApprovalService` and `RefundAddressService` check through `ActionCredentials`; verify with the existing `ApprovalServiceTest` and `RefundAddressServiceTest` plus a token case in each, and a controller integration test that approves and gives a Refund Address with a stored token (200) and one of another Exchange (403 `CSW-EXC-0030`)

## 3. Notices

- [x] 3.1 Add `NoticeKind`, `NoticeOutcome`, `Notice`, the `NoticeRepository` port (`find(exchangeId, kind)`, `save`) and its JPA adapter; verify with `NoticeRepositoryAdapterIntegrationTest` (round trip with microsecond time, a second notice of one kind refused by the key)
- [x] 3.2 Add `Email`, `NoticeLinks` and `NoticeComposer` (subjects, text of the three notices, links with and without `#secret=`, no configured figure); verify with `NoticeComposerTest` comparing each whole `Email`
- [x] 3.3 Add the `EmailSender` port with its results (`Sent(messageId)`, `Undeliverable`) and `EmailUnavailableException` (retryable), `EmailRefusedException`; add `ExchangeStatusChangedHandler` (`EventHandler<ExchangeStatusChanged>`: decide from the record, look up, token then send then record); verify with `ExchangeStatusChangedHandlerTest` covering each Status of the decision table, no email, Exchange not found, a notice already recorded (nothing sent, no token), Refund Pending with an address on file, approval past its deadline, undeliverable recorded, unavailable and refused propagate with the token saved and no notice recorded

## 4. Postmark adapter

- [x] 4.1 Add `spring-cloud-starter-openfeign` and `feign-java11` to exchange-service's build if not already direct, `PostmarkClient`, `PostmarkFeignConfiguration` (token interceptor, `Http2Client` on HTTP/1.1) and `PostmarkEmailAdapter` with the decision 5 classification; add `SendEmailStubDefinition` and `PostmarkStubs` in testFixtures; verify with `PostmarkEmailAdapterIntegrationTest` (request body and headers matched whole, tracking off; 200; 422/406 undeliverable; 401 and 422/300 refused; 500, 429, unreadable 200, a fault and a 200 with non-zero `ErrorCode`; an `EMPTY_RESPONSE` fault sends one POST)

## 5. Consumer

- [x] 5.1 Add the `exchangeStatusNotice` binding (group `-notifier`, retries, DLT), `status-notification` inbound routing, the DLT in the dead-letter binding's destinations, `ExchangeStatusNoticeConsumer` and its mapper; verify with `ExchangeStatusNoticeConsumerIntegrationTest` (a Finished event sends one email; the same event twice sends one; an unreadable record and an unknown Exchange are dead-lettered and counted; Postmark 503 every time is tried the bounded number of times then dead-lettered; Postmark 401 dead-lettered at once)

## 6. Business tests and docs

- [x] 6.1 Stub Postmark to accept any email in `BusinessTest.resetStubs` and point its URL at WireMock; add a business test beside each flow it extends, reusing that class's set-up: approval email then approve with its token, sweep requested (`ExchangeApprovalBusinessTest`); Refund Pending email then Refund Address with its token, refund requested, and no email for an Exchange created without one (`ExchangeRefundBusinessTest`); Finished email after the payout (`ExchangePayoutBusinessTest`). Verify with `make check-changed`
- [x] 6.2 Update the exchange-service row of `docs/agents/harness.md`'s Layout table (Notifier, topic, group, Postmark, action tokens, variables) and `CONTEXT.md` if a term changes; verify by `grep -n "Notifier\|POSTMARK" docs/agents/harness.md`

## Workflow follow-up

- Review round, learnings, archive, pull request and merge per `/issue-to-pr`.
