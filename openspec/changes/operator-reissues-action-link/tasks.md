## 1. Domain

- [ ] 1.1 `ActionLinkReissue` record (ordered, `settle` once), `ActionTokenPurpose.OPERATOR_REISSUE`, `OperatorActionType.REISSUE_ACTION_LINK` (domain and api), `ActionLinkNotWantedException`, `IdempotencyException.actionLinkKeyReused`; unit tests
- [ ] 1.2 `NoticeComposer.composeReissue` for an open approval and for a Refund Address wanted; unit tests of both texts
- [ ] 1.3 `ActionLinkReissueRepository` port; `ExchangeOperatorCommandHandler.orderActionLink` and `settleActionLink`; `ActionLinkReissueService` (read, replay, 422, 409, order, token, send, settle; 503 leaves it unsettled); unit tests

## 2. Persistence

- [ ] 2.1 `V15__43_create_exchange_action_link_reissue.sql`, entity, mapper and adapter (duplicate key → `ConcurrentChangeException`); adapter integration test

## 3. Route

- [ ] 3.1 `OpsRoutes.EXCHANGE_ACTION_LINK`, `ReissueActionLinkRequest` and `ActionLinkReissueResponse`, controller method, error codes 34 and 35 with their handlers, request validation unit test, route-pinning test
- [ ] 3.2 Controller integration tests: sent for a Refund Address and for an approval (Postmark stub gets one email whose token's hash is on file with purpose `OPERATOR_REISSUE`), Exchange with an email unchanged, each refused state, unknown Exchange, invalid requests (provider), no operator key, replay after sent, retry after 503, key reused, undeliverable, refusal 500, action write fails (rollback), audit trail read back, answer and logs carry no token or address

## 4. Business test and docs

- [ ] 4.1 Business test: Exchange with no email in Refund Pending, operator reissues the link, the token from the stub's email gives a Refund Address, refund requested
- [ ] 4.2 `harness.md` exchange-service row; ADR-0009's last paragraph (a reissue adds a token, revokes none) and ADR-0028 (a second send path; the operator's address and consent)
