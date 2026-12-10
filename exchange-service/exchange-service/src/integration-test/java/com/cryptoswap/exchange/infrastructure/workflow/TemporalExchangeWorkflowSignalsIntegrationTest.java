package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.exchange.domain.exceptions.ExchangeWorkflowNotStartedException;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import io.grpc.StatusRuntimeException;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class TemporalExchangeWorkflowSignalsIntegrationTest extends FullContextIntegrationTest {

  private static final Duration WITHIN = Duration.ofSeconds(20);

  private final ExchangeWorkflowSignals signals;
  private final ExchangeCommandHandler commandHandler;
  private final ExchangeQueryHandler queryHandler;
  private final WorkflowClient workflowClient;

  @Autowired
  TemporalExchangeWorkflowSignalsIntegrationTest(ObjectMapper objectMapper, ExchangeWorkflowSignals signals,
    ExchangeCommandHandler commandHandler, ExchangeQueryHandler queryHandler, WorkflowClient workflowClient) {
    super(objectMapper);
    this.signals = signals;
    this.commandHandler = commandHandler;
    this.queryHandler = queryHandler;
    this.workflowClient = workflowClient;
  }

  @Test
  void shouldHaveARunningWorkflowRecordTheDeposit() {
    // given
    var exchangeId = createdWithRunningWorkflow();

    // when
    signals.depositSeen(exchangeId, seenDeposit(0));

    // then
    await().atMost(WITHIN).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_CONFIRMING));
  }

  @Test
  void shouldDropTheSignalOfAClosedWorkflowWithoutFailing() {
    // given
    var exchangeId = createdWithRunningWorkflow();
    workflowClient.newUntypedWorkflowStub(exchangeId.toString()).terminate("closed for the test");

    // when
    signals.depositSeen(exchangeId, seenDeposit(0));

    // then
    assertThat(queryHandler.get(exchangeId).getCurrentState()).isEqualTo(Exchange.Stage.AWAITING_DEPOSIT);
  }

  @Test
  void shouldSayAWorkflowHasNotStartedSoTheCallerTriesAgain() {
    // given
    var exchangeId = UUID.randomUUID();

    // when / then
    assertThatThrownBy(() -> signals.depositSeen(exchangeId, seenDeposit(0)))
      .isInstanceOf(ExchangeWorkflowNotStartedException.class)
      .hasMessage("The Workflow of Exchange %s has not started".formatted(exchangeId))
      .hasCauseInstanceOf(WorkflowNotFoundException.class);
  }

  @Test
  void shouldDropTheScreeningDecisionOfAClosedWorkflowWithoutFailing() {
    // given
    var exchangeId = createdWithRunningWorkflow();
    workflowClient.newUntypedWorkflowStub(exchangeId.toString()).terminate("closed for the test");

    // when
    signals.depositScreened(exchangeId, screeningReference(exchangeId), ScreeningDecision.HOLD);

    // then
    assertThat(queryHandler.get(exchangeId).getCurrentState()).isEqualTo(Exchange.Stage.AWAITING_DEPOSIT);
  }

  @Test
  void shouldSayAWorkflowHasNotStartedSoTheScreeningDecisionIsTriedAgain() {
    // given
    var exchangeId = UUID.randomUUID();

    // when / then
    assertThatThrownBy(
      () -> signals.depositScreened(exchangeId, screeningReference(exchangeId), ScreeningDecision.HOLD))
      .isInstanceOf(ExchangeWorkflowNotStartedException.class)
      .hasMessage("The Workflow of Exchange %s has not started".formatted(exchangeId))
      .hasCauseInstanceOf(WorkflowNotFoundException.class);
  }

  @Test
  void shouldHaveARunningWorkflowApplyThePostingResultItWaitsForAndRequestScreening() {
    // given
    var exchangeId = postingWithRunningWorkflow();

    // when
    signals.depositPosted(exchangeId, postingReference(exchangeId), PostingOutcome.POSTED);

    // then
    await().atMost(WITHIN).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED));
  }

  @Test
  void shouldHaveARunningWorkflowFailThePostingLedgerServiceRefused() {
    // given
    var exchangeId = postingWithRunningWorkflow();

    // when
    signals.depositPosted(exchangeId, postingReference(exchangeId), PostingOutcome.REFUSED);

    // then
    await().atMost(WITHIN).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_POSTING_FAILED));
  }

  @Test
  void shouldDropThePostingResultOfAClosedWorkflowWithoutFailing() {
    // given
    var exchangeId = createdWithRunningWorkflow();
    workflowClient.newUntypedWorkflowStub(exchangeId.toString()).terminate("closed for the test");

    // when
    signals.depositPosted(exchangeId, postingReference(exchangeId), PostingOutcome.POSTED);

    // then
    assertThat(queryHandler.get(exchangeId).getCurrentState()).isEqualTo(Exchange.Stage.AWAITING_DEPOSIT);
  }

  @Test
  void shouldHaveARunningWorkflowApplyTheScreeningDecisionItWaitsFor() {
    // given
    var exchangeId = postingWithRunningWorkflow();
    signals.depositPosted(exchangeId, postingReference(exchangeId), PostingOutcome.POSTED);
    await().atMost(WITHIN).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED));

    // when
    signals.depositScreened(exchangeId, screeningReference(exchangeId), ScreeningDecision.HOLD);

    // then
    await().atMost(WITHIN).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_HELD));
  }

  @Test
  void shouldKeepTheWorkflowOfAHeldExchangeRunningForTheReview() {
    // given
    var exchangeId = postingWithRunningWorkflow();
    signals.depositPosted(exchangeId, postingReference(exchangeId), PostingOutcome.POSTED);
    await().atMost(WITHIN).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED));

    // when
    signals.depositScreened(exchangeId, screeningReference(exchangeId), ScreeningDecision.HOLD);

    // then
    await().atMost(WITHIN).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_HELD));
    assertThat(workflowClient.newUntypedWorkflowStub(exchangeId.toString()).describe().getStatus())
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
  }

  @Test
  void shouldDropTheReviewDecisionOfAClosedWorkflowWithoutFailing() {
    // given
    var exchangeId = createdWithRunningWorkflow();
    workflowClient.newUntypedWorkflowStub(exchangeId.toString()).terminate("closed for the test");

    // when
    signals.reviewDecided(exchangeId);

    // then
    assertThat(queryHandler.get(exchangeId).getCurrentState()).isEqualTo(Exchange.Stage.AWAITING_DEPOSIT);
  }

  @Test
  void shouldSayAWorkflowHasNotStartedSoTheReviewDecisionIsTriedAgain() {
    // given
    var exchangeId = UUID.randomUUID();

    // when / then
    assertThatThrownBy(() -> signals.reviewDecided(exchangeId))
      .isInstanceOf(ExchangeWorkflowNotStartedException.class)
      .hasMessage("The Workflow of Exchange %s has not started".formatted(exchangeId))
      .hasCauseInstanceOf(WorkflowNotFoundException.class);
  }

  @Test
  void shouldDropTheRecoveryOrderOfAClosedWorkflowWithoutFailing() {
    // given
    var exchangeId = createdWithRunningWorkflow();
    workflowClient.newUntypedWorkflowStub(exchangeId.toString()).terminate("closed for the test");

    // when
    signals.recoveryOrdered(exchangeId);

    // then
    assertThat(queryHandler.get(exchangeId).getCurrentState()).isEqualTo(Exchange.Stage.AWAITING_DEPOSIT);
  }

  @Test
  void shouldSayAWorkflowHasNotStartedSoTheRecoveryOrderIsTriedAgain() {
    // given
    var exchangeId = UUID.randomUUID();

    // when / then
    assertThatThrownBy(() -> signals.recoveryOrdered(exchangeId))
      .isInstanceOf(ExchangeWorkflowNotStartedException.class)
      .hasMessage("The Workflow of Exchange %s has not started".formatted(exchangeId))
      .hasCauseInstanceOf(WorkflowNotFoundException.class);
  }

  private UUID postingWithRunningWorkflow() {
    var exchangeId = createdWithRunningWorkflow();
    signals.depositSeen(exchangeId, seenDeposit(2));
    await().atMost(WITHIN).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED));
    return exchangeId;
  }

  private UUID createdWithRunningWorkflow() {
    var created = uniqueNewExchange();
    commandHandler.create(created);
    await().atMost(WITHIN).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .ignoreExceptionsInstanceOf(WorkflowNotFoundException.class)
      .until(() -> workflowClient.newUntypedWorkflowStub(created.exchangeId().toString()).describe()
        .getStatus() == WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    return created.exchangeId();
  }
}
