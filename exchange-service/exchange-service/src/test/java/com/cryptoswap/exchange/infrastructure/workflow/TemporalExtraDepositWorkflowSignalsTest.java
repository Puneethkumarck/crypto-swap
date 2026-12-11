package com.cryptoswap.exchange.infrastructure.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.withSettings;

import com.cryptoswap.exchange.application.config.TemporalProperties;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import com.cryptoswap.exchange.infrastructure.workflow.mapper.TransferSignalMapper;
import io.temporal.testing.TestWorkflowEnvironment;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class TemporalExtraDepositWorkflowSignalsTest {

  private static final String TASK_QUEUE = "extra-deposit-signals-test";
  private static final UUID EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  private static final String TRANSFER_ID = "c3d4e5f6a7b8490a8b1c2d3e4f5a6b7c";
  private static final String PREFIX = EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(TRANSFER_ID);
  private static final Duration PATIENCE = Duration.ofSeconds(10);

  private TestWorkflowEnvironment environment;
  private ExtraDepositActivities activities;
  private TemporalExtraDepositWorkflowSignals signals;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
    activities = mock(ExtraDepositActivities.class, withSettings().withoutAnnotations());
    var worker = environment.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ExtraDepositWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities);
    environment.start();
    signals = new TemporalExtraDepositWorkflowSignals(environment.getWorkflowClient(),
      Mappers.getMapper(TransferSignalMapper.class), new TemporalProperties("localhost:7233", "default", TASK_QUEUE));
  }

  @AfterEach
  void stopEnvironment() {
    environment.close();
  }

  @Test
  void shouldStartTheWorkflowOnTheFirstChangeAndSignalItOnTheNext() {
    // given
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.WAITING_FOR_A_CHANGE);
    signals.changed(EXCHANGE_ID, TRANSFER_ID);
    then(activities).should(timeout(PATIENCE.toMillis())).next(EXCHANGE_ID, TRANSFER_ID);

    // when
    signals.changed(EXCHANGE_ID, TRANSFER_ID);

    // then
    then(activities).should(timeout(PATIENCE.toMillis()).times(2)).next(EXCHANGE_ID, TRANSFER_ID);
  }

  @Test
  void shouldTreatAChangeToAClosedWorkflowAsDone(CapturedOutput output) {
    // given
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.SETTLED);
    signals.changed(EXCHANGE_ID, TRANSFER_ID);
    then(activities).should(timeout(PATIENCE.toMillis())).next(EXCHANGE_ID, TRANSFER_ID);
    await().atMost(PATIENCE).until(() -> !environment.getWorkflowClient()
      .newUntypedWorkflowStub(ExtraDeposit.workflowIdOf(EXCHANGE_ID, TRANSFER_ID)).describe().getStatus()
      .name().endsWith("RUNNING"));

    // when
    signals.changed(EXCHANGE_ID, TRANSFER_ID);

    // then
    then(activities).should(times(1)).next(EXCHANGE_ID, TRANSFER_ID);
    assertThat(output).contains("Extra deposit Workflow has closed, nothing to change");
  }

  @Test
  void shouldRouteAPostingResultToTheDepositsWorkflow() {
    // given
    var awaited = ExtraDepositStep.waitingFor(new ResultWait(PREFIX + ":DEPOSIT:1", Duration.ofMinutes(20)));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(awaited, ExtraDepositStep.SETTLED);
    signals.changed(EXCHANGE_ID, TRANSFER_ID);

    // when
    signals.postingResult(EXCHANGE_ID, TRANSFER_ID, PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED);

    // then
    then(activities).should(timeout(PATIENCE.toMillis())).applyPosting(EXCHANGE_ID, TRANSFER_ID,
      new PostingSignal(PREFIX + ":DEPOSIT:1", PostingOutcome.POSTED));
  }

  @Test
  void shouldLogAndDropAResultForAWorkflowNotRunning(CapturedOutput output) {
    // when
    signals.transferResult(EXCHANGE_ID, TRANSFER_ID, PREFIX + ":RETURN:1",
      new TransferResult(TransferOutcome.COMPLETED, "0xreturn", null));

    // then
    assertThat(output).contains("ERROR").contains("Result dropped: the extra deposit Workflow is not running");
  }
}
