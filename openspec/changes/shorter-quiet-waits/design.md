# Design

## Context

See proposal.md for why. Today a test calls `topic.readFor(matching, QUIET)`. `KafkaTestTopic` polls its own consumer for 5 s and then filters what it has seen. A record reaches one of exchange-service's topics along one chain, and each link hands over before it lets go:

- An inbound record is consumed. Its handler signals the Workflow before the offset is committed (`*Consumer` to `*Handler` to `ExchangeWorkflowSignals`).
- A Workflow task runs. Temporal schedules its Activities and timers in the same step that completes the task.
- An Activity writes an outbox row in its transaction before it completes.
- The relay (`ExchangeOutboxHandler`, every 200 ms in the test profile) sends the record to Kafka, or starts or signals the Workflow, before the row is `COMPLETED`. A row whose retries run out is `FAILED` (`OutboxFallbackDisposition.FAIL`), which is final.
- A guest or ops route writes its outbox rows in the request's transaction.

The test profile sets `deposit-address-cooldown: PT3S`, and the Workflow's timed `Workflow.await`s are timers. So a Workflow can sit idle and still publish 3 s later. Today's 5 s covers that.

## Goals / Non-Goals

**Goals:**
- Prove the same silence the 5 s window proved: every record that would have been published within 5 s of the end state.
- Fail loudly when the Exchange never settles.

**Non-Goals:**
- Records published more than 5 s later by a timer. The 5 s window never covered them either.
- Business tests outside exchange-service, and the context sharing of #144 (closed).

## Decisions

**1. A settled check over the chain, not a shorter fixed wait.** A new `SettledExchange` in `src/business-test/.../common/`. Each test class owns one beside its topics, as `settledExchange.await(created, PATIENCE)`, and closes its Kafka `Admin` after each test. It takes a snapshot of four things:
- **Consumer lag.** Kafka `AdminClient`: for each partition assigned to the groups `exchange-service` and `exchange-service-notifier`, the committed offset against the end offset. A partition that holds records but has no commit counts as lag. A group with no partition assigned (before its first assignment, or during a rebalance) is not idle, since its lag cannot be read.
- **The Workflow.** `describeWorkflowExecution` on the `WorkflowClient`'s service stubs gives the status, the pending Activity count, whether a Workflow task is pending, and the history length. The open timers come from the history: each `TIMER_STARTED` with no `TIMER_FIRED` or `TIMER_CANCELED` for its timer ID, due at its event time plus `startToFireTimeout`.
- **The outbox.** The count of `exchange_outbox_record` rows whose status is neither `COMPLETED` nor `FAILED`.
- **The topics.** The summed end offsets of every topic in the context's broker.

The Exchange is idle when there is no lag, the Workflow is closed or has no pending task, no pending Activity and no open timer due within 5 s, and no outbox row is still to relay. It is settled when two snapshots in a row, taken at least one relay interval (200 ms) apart, are idle and equal. Equal means the same history length, the same outbox count and the same end offsets, so nothing moved between them. That closes the gap where work moves from the outbox to the Workflow after the Workflow was read.

*Alternatives:*
- A shorter fixed period. It fails silently under load (#146).
- A marker record. The service produces most records from Activities, which a test record cannot order against.
- Reading only the Workflow. It misses records waiting in the outbox and inbound records not yet consumed.

**2. Read to the end offset.** `KafkaTestTopic.readToEnd(matching)` takes the topic's end offsets and polls until the consumer's position reaches them on every partition. Once the Exchange has settled, nothing more is coming, and the read returns as soon as it has caught up.

**3. Context-wide lag and outbox, Exchange-scoped Workflow.** `record_key` is not the Exchange ID for every record type (a Posting reference, for example). So the outbox and lag checks cover the whole context. An earlier test's Exchange whose 3 s cooldown fires can delay settling, but it cannot make a test pass wrongly. A pass that cannot read the state (a Kafka Admin or Temporal error) is not idle and is tried again. The check waits at most `PATIENCE` (30 s). On timeout it fails the test and names the condition that still held (lag per group, Workflow state, outbox count). It never falls through to the read.

**4. One settle for several topics.** A test that asserts on several topics settles once and then reads each to its end.

**5. Postmark.** `shouldEmailNoOneAboutAnExchangeCreatedWithoutAnEmail` settles, which includes the notifier group's lag (its handler calls Postmark before committing), and then asserts once that no email was sent.

**6. Proving it with late violations.** Each is a temporary, uncommitted change to `src/main`, run on the changed classes only (`--tests`). Each is reverted before the next commit.
- **Activity:** an Activity that publishes an extra status change or transfer request after `Thread.sleep(2500)`.
- **Timer:** a `Workflow.sleep(3s)` before an extra outbox write.
- **Redelivery:** the redelivered-result path writes its Posting request twice.
- **Slow relay:** the relay sleeps 2.5 s before it sends.

Every changed test must fail under the violation that reaches its topic. The pull request lists violation to tests.

## Risks / Trade-offs

- **A consumer group whose assignment has no commit on a partition that holds records** (for example the dead-letter binding) would never settle. → Count only the groups and topics named in decision 1. When a group turns out never to commit, exclude it by name with the reason, and prove that its records cannot reach a topic a test reads.
- **The 5 s timer horizon is a judgement carried over from `QUIET`.** → It is the same coverage as before, stated as a named constant in `SettledExchange`.
- **Reading Temporal history on every pass costs gRPC calls.** → The history is small (one Exchange), and the passes are 200 ms apart.
- **Business tests reading service internals.** → This follows `CreationPauseBusinessTest` (`JdbcTemplate`) and the helper's existing `WorkflowClient`. The flow is still driven through the `-client` and Kafka.
