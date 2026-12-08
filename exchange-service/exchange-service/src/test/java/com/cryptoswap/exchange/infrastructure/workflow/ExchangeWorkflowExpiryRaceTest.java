package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_ADDRESS_COOLDOWN;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.SOME_POSTING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.NEW_EXCHANGE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_LATE_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_DELAY;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.SOME_SCREENING_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_VENUE_CREDIT_TIMEOUT;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_VENUE_ORDER_CAP;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.SOME_VENUE_ORDER_TIMEOUT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeStateUpdater;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummaryPage;
import com.cryptoswap.exchange.domain.exchange.model.core.DepositProgress;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.StageHistory;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueCreditTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderTimeout;
import com.cryptoswap.exchange.domain.exchange.model.events.ExchangeStatusChanged;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.DepositSignalMapper;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

// A deposit that races the expiry timer, on Temporal's time-skipping test environment with the real Activities,
// command handler and Exchange aggregate over an in-memory record (ADR-0024). The deposit already has the 2
// confirmations a BTC deposit needs, and ledger-service's and compliance-service's results are signalled with it, so
// the Workflow completes once it is applied, and the record shows the one Stage the Exchange ended in. A deposit
// signalled exactly as the timer fires cannot be placed on this environment, so the closest race is played instead:
// the timer has fired and the expiry is running when the deposit arrives.
class ExchangeWorkflowExpiryRaceTest {

  private static final String TASK_QUEUE = "exchange-workflow-race-test";
  private static final DepositSignalMapper MAPPER = Mappers.getMapper(DepositSignalMapper.class);
  // What follows a confirmed deposit once ledger-service records it and screening holds it, which ends the Workflow
  // with no further request.
  private static final List<Exchange.Stage> RECORDED_AND_SCREENED = List.of(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED,
    Exchange.Stage.DEPOSIT_POSTING_COMPLETED, Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED,
    Exchange.Stage.DEPOSIT_SCREENING_COMPLETED, Exchange.Stage.DEPOSIT_HELD);
  private static final List<Exchange.Stage> ON_TIME = Stream.concat(Stream.of(Exchange.Stage.AWAITING_DEPOSIT,
    Exchange.Stage.DEPOSIT_CONFIRMING, Exchange.Stage.DEPOSIT_CONFIRMED), RECORDED_AND_SCREENED.stream()).toList();
  private static final List<Exchange.Stage> LATE = Stream.concat(Stream.of(Exchange.Stage.AWAITING_DEPOSIT,
    Exchange.Stage.EXPIRED, Exchange.Stage.DEPOSIT_CONFIRMING, Exchange.Stage.DEPOSIT_CONFIRMED),
    RECORDED_AND_SCREENED.stream()).toList();

  private final InMemoryExchanges exchanges = new InMemoryExchanges();
  private final List<StateChangedEvent> published = new CopyOnWriteArrayList<>();

  private TestWorkflowEnvironment environment;
  private WorkflowClient client;
  private RacingActivities activities;
  private Instant deadline;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
    var handler = new ExchangeCommandHandler(exchanges, published::add, SOME_DEPOSIT_WINDOW, SOME_LATE_DEPOSIT_WINDOW,
      REQUIRED_CONFIRMATIONS, new PostingTimeout(SOME_POSTING_TIMEOUT), new ScreeningTimeout(SOME_SCREENING_TIMEOUT),
      new SweepTimeout(SOME_SWEEP_TIMEOUT),
      new VenueCreditTimeout(SOME_VENUE_CREDIT_TIMEOUT), new VenueOrderTimeout(SOME_VENUE_ORDER_TIMEOUT),
      SOME_VENUE_ORDER_CAP, new PayoutTimeout(SOME_PAYOUT_TIMEOUT), new RefundTimeout(SOME_REFUND_TIMEOUT),
      SOME_APPROVAL_TIMEOUT, SOME_ADDRESS_COOLDOWN, SOME_HOLDING_MOVE_DELAY, SOME_MARGIN,
      new ExchangeStateUpdater(),
      new EnvironmentClock(environment));
    var worker = environment.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ExchangeWorkflowImpl.class);
    activities = new RacingActivities(new DepositActivitiesImpl(handler, MAPPER));
    worker.registerActivitiesImplementations(activities, new PostingActivitiesImpl(handler),
      new ScreeningActivitiesImpl(handler));
    environment.start();
    client = environment.getWorkflowClient();
    deadline = handler.create(NEW_EXCHANGE).depositDeadline();
    var workflow = client.newWorkflowStub(ExchangeWorkflow.class,
      WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).setWorkflowId(SOME_EXCHANGE_ID.toString()).build());
    WorkflowClient.start(workflow::run, new ExchangeWorkflowStart(SOME_EXCHANGE_ID, deadline));
  }

  @AfterEach
  void stopEnvironment() {
    environment.close();
  }

  @Test
  void shouldNeverExpireAnExchangeWhoseDepositCameASecondBeforeTheDeadline() {
    // given
    sleepUntil(deadline.minusSeconds(1));

    // when
    var actual = outcomeOfADeposit();

    // then
    assertThat(actual)
      .isEqualTo(new Outcome(ON_TIME, List.of(Exchange.Status.CONFIRMING, Exchange.Status.VERIFYING), 1));
  }

  @Test
  void shouldApplyADepositThatArrivesWhileTheExchangeExpiresAfterTheExpiry() {
    // given
    activities.signalBeforeExpiring(() -> signal(seenDeposit(2)));
    sleepUntil(deadline.plusSeconds(1));

    // when
    var actual = outcomeOnceCompleted();

    // then
    assertThat(actual).isEqualTo(new Outcome(LATE, List.of(Exchange.Status.EXPIRED, Exchange.Status.CONFIRMING,
      Exchange.Status.VERIFYING), 1));
  }

  @Test
  void shouldReturnAnExchangeWhoseDepositCameASecondAfterTheDeadlineToConfirming() {
    // given
    sleepUntil(deadline.plusSeconds(1));

    // when
    var actual = outcomeOfADeposit();

    // then
    assertThat(actual).isEqualTo(new Outcome(LATE, List.of(Exchange.Status.EXPIRED, Exchange.Status.CONFIRMING,
      Exchange.Status.VERIFYING), 1));
  }

  // Signals the deposit, then reads the outcome once the Workflow has completed.
  private Outcome outcomeOfADeposit() {
    signal(seenDeposit(2));
    return outcomeOnceCompleted();
  }

  // Plays ledger-service recording the deposit and compliance-service holding it, moves Workflow time on a
  // minute and waits for the Workflow to complete, then reads what the record and the outbox hold. It does not wait
  // on the Workflow's result, which would let time skip ahead of the Activities.
  private Outcome outcomeOnceCompleted() {
    var workflow = client.newWorkflowStub(ExchangeWorkflow.class, SOME_EXCHANGE_ID.toString());
    workflow.depositPosted(new PostingSignal(postingReference(SOME_EXCHANGE_ID), PostingOutcome.POSTED));
    workflow.depositScreened(new ScreeningSignal(screeningReference(SOME_EXCHANGE_ID), ScreeningDecision.HOLD));
    environment.sleep(Duration.ofMinutes(1));
    await().atMost(Duration.ofSeconds(30)).until(() -> client.newUntypedWorkflowStub(SOME_EXCHANGE_ID.toString())
      .describe().getStatus() == WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED);
    var exchange = exchanges.findByPublicId(SOME_EXCHANGE_ID).orElseThrow();
    var statuses = published.stream()
      .filter(ExchangeStatusChanged.class::isInstance)
      .map(event -> ((ExchangeStatusChanged) event).status())
      .toList();
    var depositsRecorded = exchange.deposit() == null ? 0 : 1;
    return new Outcome(exchange.stageHistory().stream().map(StageHistory::stage).toList(), statuses,
      depositsRecorded);
  }

  private void signal(SeenDeposit deposit) {
    client.newWorkflowStub(ExchangeWorkflow.class, SOME_EXCHANGE_ID.toString()).depositSeen(MAPPER.toSignal(deposit));
  }

  private void sleepUntil(Instant at) {
    environment.sleep(Duration.between(Instant.ofEpochMilli(environment.currentTimeMillis()), at));
  }

  private record Outcome(List<Exchange.Stage> stages, List<Exchange.Status> statusesPublished,
    int depositsRecorded) {
  }

  // The service's Activities, which can signal the Workflow while the expiry runs, after the timer has fired and
  // before the Exchange is expired.
  private static final class RacingActivities implements DepositActivities {

    private final DepositActivities activities;
    private volatile Runnable beforeExpiring = () -> {
    };

    private RacingActivities(DepositActivities activities) {
      this.activities = activities;
    }

    private void signalBeforeExpiring(Runnable signal) {
      beforeExpiring = signal;
    }

    @Override
    public DepositProgress recordDeposit(UUID exchangeId, DepositSignal deposit) {
      return activities.recordDeposit(exchangeId, deposit);
    }

    @Override
    public DepositProgress dropDeposit(UUID exchangeId, String transferId) {
      return activities.dropDeposit(exchangeId, transferId);
    }

    @Override
    public Instant expire(UUID exchangeId) {
      beforeExpiring.run();
      return activities.expire(exchangeId);
    }
  }

  // The record, kept in memory as the repository keeps it in MySQL, by Exchange ID.
  private static final class InMemoryExchanges implements ExchangeRepository {

    private final Map<UUID, Exchange> byPublicId = new ConcurrentHashMap<>();

    @Override
    public Optional<Exchange> findByPublicId(UUID publicId) {
      return Optional.ofNullable(byPublicId.get(publicId));
    }

    @Override
    public boolean existsByPublicId(UUID publicId) {
      return byPublicId.containsKey(publicId);
    }

    // Only creation counts Exchanges by IP key.
    @Override
    public long countByCreationIpKey(IpKey ipKey) {
      throw new UnsupportedOperationException("The Workflow never counts Exchanges by IP key");
    }

    // The Workflow never searches.
    @Override
    public ExchangeSummaryPage search(ListExchangesQuery query, @Nullable Set<Exchange.Stage> stages) {
      throw new UnsupportedOperationException("The Workflow never searches Exchanges");
    }

    @Override
    public Exchange save(Exchange exchange) {
      byPublicId.put(exchange.publicId(), exchange);
      return exchange;
    }
  }

  // The domain's injected clock reads the test environment's time, which the Workflow's timers run on.
  private static final class EnvironmentClock extends Clock {

    private final TestWorkflowEnvironment environment;

    private EnvironmentClock(TestWorkflowEnvironment environment) {
      this.environment = environment;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return Instant.ofEpochMilli(environment.currentTimeMillis());
    }
  }
}
