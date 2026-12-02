# Tasks

## 1. Operator access

- [x] 1.1 `OpsProperties` (a `List<String>` of `name:hash` entries, read into `OperatorEntry`s) and its start-up checks; `application.ops.operators: ${OPS_OPERATORS:}` in `application.yml`, a fixture operator in both test profiles and `application-local.yml`; verify with `OpsPropertiesTest` (valid list, empty list, every invalid entry, error names the position and not the hash)
- [x] 1.2 `OperatorKeys` and `OperatorKeyFilter` (constant-time match over every entry, `Bearer ` prefix only, `/ops/v1/**` only), `Operator` principal and `OperatorAuthentication`, `Roles.OPERATOR`; verify with `OperatorKeysTest` and `OperatorKeyFilterTest`
- [x] 1.3 Wire the filter and `OPS_ROUTES` into `SecurityConfiguration` with method security; extend `RouteAdmissionIntegrationTest` (admitted lists pinned, missing, unknown and malformed keys get 401, valid key on paths outside every list gets 401, any `Authorization` on a guest route is served, unmapped ops path is 404 with a key and 401 without); `OperatorFixtures` in `testFixtures`
- [x] 1.4 `make operator-key NAME=<name>`; verify by running it, checking the printed entry's hash with `shasum`, and that it fails without `NAME`

## 2. Operator action record

- [x] 2.1 `OperatorAction`, `OperatorActionType`, `OperatorActionSubject`, `SubjectType`, `OperatorActionPage`, `ListOperatorActionsQuery`, port `OperatorActionRepository`; verify with `OperatorActionTest` (time to micros, required fields)
- [x] 2.2 Migration `V3__35_creation_pause_and_operator_action.sql` (all three tables), `OperatorActionEntity`, JPA repository, mapper and `OperatorActionRepositoryAdapter`; verify with `OperatorActionRepositoryAdapterIntegrationTest` (save, newest first per subject, paging, other subjects left out) and `OperatorActionEntityMapperTest`
- [x] 2.3 `OperatorActionQueryHandler`; verify with `OperatorActionQueryHandlerTest`

## 3. Creation pause

- [x] 3.1 `CreationScope`, `StatusHistory` for the pause, `CreationPause` aggregate with its state machine, `CreationPauseChangeResult`, `CreationPauseStateMachineException`, `ConcurrentChangeException`; verify with `CreationScopeTest`, `CreationPauseTest` (create, pause, resume, refused repeats, exactly the listed transitions)
- [x] 3.2 `CreationPauseEntity` with its history, JPA repository, mapper and `CreationPauseRepositoryAdapter` (find by scope, find the scopes of a pair, list paused, unique-key race to `ConcurrentChangeException`); verify with `CreationPauseRepositoryAdapterIntegrationTest` and `CreationPauseEntityMapperTest`
- [x] 3.3 `CreationPauseCommandHandler` (pause and resume, no-op when already in that state, operator action in the same transaction) and `CreationPauseQueryHandler` (`isPaused(pair)`, `listPaused()`); verify with `CreationPauseCommandHandlerTest` and `CreationPauseQueryHandlerTest`

## 4. Ops Console API

- [x] 4.1 `OpsRoutes`, `CreationPauseRequest`, `CreationPauseResponse`, `OperatorActionResponse`, `OperatorActionType`, `SubjectType` in `exchange-service-api` with `OpsFixtures`; `@OnePairOrAll` with its `ConstraintValidator` and `ErrorMessages` in `api.model.validator`; verify with `CreationPauseRequestTest` (both or neither side, reported on the side left out; reason rules) and `make fast` (japicmp additions only under `make check`)
- [x] 4.2 `CreationPauseController` (list, pause, resume) and `OperatorActionController` (read with paging and validation), their mappers, `@Secured(Roles.OPERATOR)`, the operator from the principal; `CONCURRENT_CHANGE` handling; verify with `CreationPauseControllerIntegrationTest` and `OperatorActionControllerIntegrationTest` (every spec scenario of `creation-pause` and `operator-audit-trail` at the route, 401 without a key), `CreationPauseFailureIntegrationTest` (a record the database refuses keeps no pause; no mock), the page bound (`page` above 21474836 is 400) and the mappers' unit tests

## 5. Creation refused while paused

- [x] 5.1 `CreationPausedException` and the pause check in `ExchangeCreationService` after the replay lookup; `CREATION_PAUSED` (`CSW-EXC-0021`, 409) in `ErrorCodes` and `GlobalExceptionHandler`; verify with `ExchangeCreationServiceTest` (refused before estimate, replay still answered) and `GuestExchangeControllerIntegrationTest` (409 with the message, no stub called)
- [x] 5.2 Regenerate `exchange-service/openapi/guest-api.json` from `OpenApiDriftIntegrationTest` and the website client with `npm run generate:api` through the pinned Node; verify the drift test and `generated-client-drift.test.ts` pass and the document has no `/ops/` path
- [x] 5.3 `CreationPauseBusinessTest`: pause a pair over HTTP with the fixture key, creation through `exchange-service-client` refused with `CSW-EXC-0021`, another pair created, an Exchange created before the pause still read and replayed, resume, creation succeeds, operator actions read back; verify it passes under `make check`

## 6. Review round fixes

- [x] 6.1 Page the list of what is paused through a view: `ListCreationPausesQuery`, `CreationPausePage`, `PausedCreation`, `exchange_creation_pause_view` with `CreationPauseViewEntity`, the controller's page bounds; verify with `ListCreationPausesQueryTest`, `CreationPauseQueryHandlerTest`, `CreationPauseRepositoryAdapterIntegrationTest` (only what is paused, with the entry that paused it; order; one page) and `CreationPauseControllerIntegrationTest` (empty page, one page, out of bounds is 400)

## 7. Documentation and gate

- [x] 7.1 Update `docs/agents/harness.md` (exchange-service row, Public routes check), the `UserDetails` comment, and the security comments in `SecurityConfiguration`; verify by reading them against ADR-0025
- [x] 7.2 Run `make check` and verify it exits 0 (coverage, PIT on the new domain code, japicmp, OpenAPI drift)
