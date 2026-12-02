# Design

## Context

See proposal.md for why. exchange-service has one `SecurityFilterChain` (`SecurityConfiguration`) that permits `/v1/guest/**` and `/internal/v1/**`, the actuator on the management port only, and denies everything else through `NotAdmittedEntryPoint` (401, `CSW-EXC-0002`). There is no authentication of any kind, no method security, and `UserDetails` holds only `SYSTEM_USER`. `ExchangeCreationService` binds the idempotency key, answers a replay, then estimates, validates addresses, screens and takes a Deposit Address. ADR-0025 fixes how operators are admitted; ADR-0020 says every aggregate but custody-service's pool slot follows the Architecture standard's aggregate shape.

## Goals / Non-Goals

**Goals:**
- A key filter that admits `/ops/v1/**` exactly as ADR-0025 says, with one 401 for every refusal.
- A pause that is a standard aggregate, and an audit trail later Ops Console issues (#36 on) reuse for Exchange actions.
- The pause check before any other service is asked.

**Non-Goals:**
- The website does not show a paused creation differently from any other failed creation; that is a website change of its own. The guest document and generated client do carry the new 409.
- `exchange-service-client` gets no ops methods and no exception type for the new code; a caller reads it from `ExchangeServiceException`'s `ApiError`.
- No ingress or deployment configuration (none is in the repository).
- Pausing Estimates: a paused pair still answers an Estimate. Only creation is refused.

## Decisions

### Admission: a filter inside the chain, not a bean
`OperatorKeyFilter` (`application.security`, `OncePerRequestFilter`) is built in `SecurityConfiguration` and added before `AuthorizationFilter`. It acts only when the request matches `/ops/v1/**` (`PathPatternRequestMatcher`). It reads `Authorization`, requires the exact prefix `Bearer ` and a non-empty rest, hashes the rest (UTF-8, SHA-256) and compares the 32 bytes with every configured hash by `MessageDigest.isEqual`, never stopping early. On a match it puts an `OperatorAuthentication` (principal `Operator(name)`, authority `ROLE_OPERATOR`) in a fresh `SecurityContext` for the request only (stateless, no session). On no match it does nothing, so the authorization rules decide.
- Rules: actuator on management port permitted; `PUBLIC_ROUTES` and `INTERNAL_ROUTES` permitted; `OPS_ROUTES` (`/ops/v1/**`) need `hasRole("OPERATOR")`; anything else denied. Anonymous refusal goes to the entry point, an authenticated refusal to the access-denied handler; both are `NotAdmittedEntryPoint`, so a missing key, an unknown key and a key on the wrong path answer the same bytes.
- Not a `@Component`: Spring Boot registers any `Filter` bean on every request of the servlet container, outside the chain.
- Method security: `@EnableMethodSecurity(securedEnabled = true)` and `@Secured(Roles.OPERATOR)` on every ops controller method, as the Coding standard asks for each endpoint. Guest controllers stay unannotated (ADR-0012). All operators share the one role (ADR-0025).
- Alternatives: a second `SecurityFilterChain` with `securityMatcher("/ops/v1/**")`: two chains to keep in step on headers, CSRF and the entry point; one chain keeps "deny by default" in one table. Spring Security's `BearerTokenAuthenticationFilter` is in the OAuth2 resource-server artifact, which ADR-0015 forbids.

### Operators in configuration
`OpsProperties` (`application.config`, `@ConfigurationProperties("application.ops")`) is `record OpsProperties(List<String> operators)`. `application.yml` sets `operators: ${OPS_OPERATORS:}`; Spring splits the comma-separated string into the list, and the record reads each `name:hash` into an `OperatorEntry` (`entries()`). The record's compact constructor parses every entry, so it checks every rule of the spec at start-up and names the entry's position, never its hash. `OperatorKeys` (`application.security`) holds the decoded hashes for the filter. The test profiles list one fixture operator (`OperatorFixtures` in `testFixtures` holds its key; the profile holds its hash), and `application-local.yml` lists one with its key in a comment for local development.

### `make operator-key`
`openssl rand 32 | base64 | tr '+/' '-_' | tr -d '=\n'`, then `printf %s "$key" | shasum -a 256`. Prints the key and the entry, and tells the operator to store the key and add the entry to `OPS_OPERATORS`. A missing `NAME` fails before anything is generated. No Gradle test runs `make`; the target is checked by hand (tasks.md 1.4), and `OperatorKeysTest` pins that the service hashes a key as the target does (SHA-256 over the base64url text, lower-case hex).

### The pause is a standard aggregate
`CreationPause` (`domain.creationpause.model.core`): `id` (time-ordered), `publicId` (time-ordered, internal to the Ops Console), `version`, `scope` (`CreationScope`), `statusHistory` (`List<StatusHistory>` with `status`, `changedAt`, `changedBy`, `reason`). `Status` is `PAUSED` or `RESUMED`; the table allows `PAUSED → RESUMED` and `RESUMED → PAUSED`, both `noAction()` (no event: nothing outside exchange-service listens). `createNew(scope, by, reason, clock)` starts in `PAUSED`; `pause(by, reason, clock)` and `resume(by, reason, clock)` return a `CreationPauseChangeResult`. An undeclared pair throws `CreationPauseStateMachineException`. No external status map: no API answers the status; the list answers only what is paused.
- `CreationScope`: `record CreationScope(@Nullable Pair pair)` with `ALL`, `of(Pair)`, `reference()` (`ALL` or `BTC-ETH`). The list's order (all first, then by reference) is the database's, not the scope's.
- "Already in that state" is decided in `CreationPauseCommandHandler` before calling the aggregate: no save, no action recorded (spec: nothing changed, nothing recorded). The aggregate still refuses a repeated transition, so no caller can write one by mistake.
- Alternatives: a plain row per paused scope, deleted on resume: simpler, but ADR-0020 allows that shape only for the pool slot, and it loses who paused before. A boolean flag in configuration: needs a redeploy, which defeats reacting to an outage.

### The operator action record
`OperatorAction` (`domain.operatoraction.model.core`): `id` and `publicId` (both time-ordered; the API answers the `publicId` as the entry's `id`, so the storage key never leaves the service), `operator` (`UserDetails`), `action` (`OperatorActionType`: `PAUSE_CREATION`, `RESUME_CREATION`), `subject` (`OperatorActionSubject(SubjectType type, String reference)`, `SubjectType` `CREATION` now, `EXCHANGE` for #36 on), `reason`, `actedAt` (`Instant`, micros). Created by `OperatorAction.record(...)`. It has no lifecycle, so no state machine; it is never updated.
- Written by `CreationPauseCommandHandler` in the same `@Transactional` method as the pause. ADR-0026 records this departure from "one transaction writes one aggregate": the record is append-only, takes no lock and cannot conflict, and writing it apart would allow a change with no record or a record with no change.
- Read by `OperatorActionQueryHandler.list(ListOperatorActionsQuery(subject, page, size))`, returning a domain `OperatorActionPage(items, page, size, total)`; the controller turns it into Spring Data's `PagedModel<OperatorActionResponse>`. Page bounds are `@Min`/`@Max` on the controller's `@RequestParam`s with `@Validated`, so a size over 100 is a 400 (Architecture standard) rather than Spring Data's silent clamp. `page` is bounded by `ListOperatorActionsQuery.MAX_PAGE` (`Integer.MAX_VALUE / 100`), so no page's first entry lies past the `int` offset Spring Data can address; above it is a 400, not Spring Data's 500.

### The list of what is paused reads a view, a page at a time
`GET /ops/v1/creation-pauses` follows the Architecture standard's list rules, like the operator actions: `CreationPauseQueryHandler.listPaused(ListCreationPausesQuery(page, size))` returns a domain `CreationPausePage` of `PausedCreation(scope, pausedBy, reason, pausedAt)`, and the controller answers `PagedModel<CreationPauseResponse>` with the same `@Min`/`@Max` bounds (`ListCreationPausesQuery.MAX_PAGE`). The rows come from the database view `exchange_creation_pause_view` (paused scopes joined with the history entry that paused them, and `scope_order` 0 for all pairs, 1 for a pair) through the read-only `CreationPauseViewEntity`, so the list never loads a pause's whole history. The view sorts by `scope_order` then `scope`, so the pairs follow by reference.
- At most 13 scopes exist (all pairs and the 12 ordered pairs), so paging never bites today; it is there because the standard makes it mandatory for every list route, and the first review round reported its absence.

### Creation check
`ExchangeCreationService.create` asks `CreationPauseQueryHandler.isPaused(pair)` right after the replay lookup and before the Estimate, and throws `CreationPausedException.forPair(pair)`. The query reads the `ALL` scope and the pair's scope in one repository call. The key binding row stays, as for any other refused creation, so a retry after the resume reuses the Exchange ID.
- A pause that lands while a creation is past the check does not stop that creation. Creation takes seconds at most; the pause is for incidents measured in minutes. Re-checking inside the creation transaction would leave a Deposit Address taken for nothing.

### Status codes
- `CSW-EXC-0021` `CREATION_PAUSED`, 409: the standard's error table puts "not eligible now" at 409. It is a client-visible refusal, logged at INFO.
- `CSW-EXC-0022` `CONCURRENT_CHANGE`, 409: an optimistic lock conflict (standard), or the unique key on the scope when two first pauses race (the adapter turns the `DataIntegrityViolationException` on `uq_exchange_creation_pause_scope` into the same domain exception, as `UniqueKeys` does for the Exchange).
- The new 409 is a new `@ResponseStatus` on `GlobalExceptionHandler`, so springdoc adds it to every guest route: `guest-api.json` is regenerated by `OpenApiDriftIntegrationTest` and the website client by `npm run generate:api` (through Gradle's Node).

### Persistence
`V3__35_creation_pause_and_operator_action.sql`: `exchange_creation_pause` (`id`, `public_id` unique, `scope` VARCHAR(16) unique, `status` copied from the last history entry, `version`), `exchange_creation_pause_history` (as `exchange_stage_history`, `changed_by` VARCHAR(64), `reason` VARCHAR(255)), and `exchange_operator_action` (`id`, `public_id` unique, `operator` VARCHAR(64), `action`, `subject_type`, `subject` VARCHAR(64), `reason` VARCHAR(255), `acted_at` TIMESTAMP(6), index on `(subject_type, subject, acted_at, id)`). Entities, JPA repositories, MapStruct mappers and adapters in `infrastructure.db.creationpause` and `infrastructure.db.operatoraction`.

### Contracts
In `exchange-service-api` `api.model`: `OpsRoutes` (path constants), `CreationPauseRequest(@Nullable Asset send, @Nullable Asset receive, String reason)` with the class-level `@OnePairOrAll` ("both or neither", a `ConstraintValidator` in `api.model.validator` that reports on the side left out, its message in `ErrorMessages`), `CreationPauseResponse(@Nullable Asset send, @Nullable Asset receive, String pausedBy, String reason, Instant pausedAt)`, `OperatorActionResponse(UUID id, String operator, OperatorActionType action, SubjectType subjectType, String subject, String reason, Instant actedAt)`, and the enums `OperatorActionType` and `SubjectType`. Reason: `@NotBlank`, `@Size(max = 255)`, `@Pattern("\\P{Cs}*")` (learnings, #37). Fixtures in `OpsFixtures`.

### Logging
Ops log lines carry the scope reference, the action and the outcome, never the operator's name (personal data, learnings #37) or the key. `NotAdmittedEntryPoint` already logs only code, method and path.

## Risks / Trade-offs

- [A key in a shell history or log of the deployment] → only the hash is configured; the make target prints the key once, and the service never logs the header.
- [Revoking a key needs a redeploy] → accepted by ADR-0025.
- [Two operators racing a first pause get a 409] → the operator sends it again; the spec says so.
- [The guest document grows a 409 on every route] → springdoc lists statuses per advice, not per route (learnings, #75); the website treats it as a failed creation until a website change shows it.
- [A creation in flight when the pause lands still completes] → documented above.

## Migration Plan

Flyway `V2` adds three tables; nothing existing changes. A deployment without `OPS_OPERATORS` starts with no operators, so the ops routes answer 401 until operators are configured. Rollback: the tables are unused by the previous version.
