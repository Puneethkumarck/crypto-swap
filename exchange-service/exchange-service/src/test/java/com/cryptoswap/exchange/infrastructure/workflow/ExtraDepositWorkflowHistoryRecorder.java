package com.cryptoswap.exchange.infrastructure.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.withSettings;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferOutcome;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

@EnabledIfSystemProperty(named = ExchangeWorkflowHistoryRecorder.RECORD, matches = "true")
class ExtraDepositWorkflowHistoryRecorder {

  private static final String TASK_QUEUE = "extra-deposit-workflow-history-recorder";
  private static final UUID EXCHANGE_ID = UUID.fromString("5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  private static final String TRANSFER_ID = "0b2e1c4d6f8a4e39b7d0c1e2f3a4b5c6";
  private static final String WORKFLOW_ID = ExtraDeposit.workflowIdOf(EXCHANGE_ID, TRANSFER_ID);
  private static final String PREFIX = EXCHANGE_ID + ":X" + ExtraDeposit.referenceHashOf(TRANSFER_ID);
  private static final Duration POSTING_TIMEOUT = Duration.ofMinutes(20);
  private static final Duration PATIENCE = Duration.ofSeconds(30);

  private TestWorkflowEnvironment environment;
  private WorkflowClient client;
  private ExtraDepositActivities activities;

  @BeforeEach
  void startEnvironment() {
    environment = TestWorkflowEnvironment.newInstance();
    activities = mock(ExtraDepositActivities.class, withSettings().withoutAnnotations());
    var worker = environment.newWorker(TASK_QUEUE);
    worker.registerWorkflowImplementationTypes(ExtraDepositWorkflowImpl.class);
    worker.registerActivitiesImplementations(activities);
    environment.start();
    client = environment.getWorkflowClient();
  }

  @AfterEach
  void stopEnvironment() {
    environment.close();
  }

  @Test
  void shouldRecordADepositReturnedAndPosted() throws IOException {
    // given
    var deposit = PREFIX + ":DEPOSIT:1";
    var returning = PREFIX + ":RETURN:1";
    var returned = PREFIX + ":RETURNED:1";
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(
      ExtraDepositStep.waitingFor(new ResultWait(deposit, POSTING_TIMEOUT)),
      ExtraDepositStep.WAITING_FOR_A_CHANGE,
      ExtraDepositStep.waitingFor(new ResultWait(returning, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(returned, POSTING_TIMEOUT)),
      ExtraDepositStep.SETTLED);
    start();
    workflow().postingResult(new PostingSignal(deposit, PostingOutcome.POSTED));
    awaitNext(2);
    workflow().changed();
    awaitNext(3);
    workflow().transferResult(new TransferSignal(returning, TransferOutcome.COMPLETED, "0xreturn", null, null));
    awaitNext(4);
    workflow().postingResult(new PostingSignal(returned, PostingOutcome.POSTED));
    awaitClosed();

    // when
    var history = write("returned-and-posted.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordACooldownDepositScreenedRefundedAndReleased() throws IOException {
    // given
    var deposit = PREFIX + ":DEPOSIT:1";
    var screening = PREFIX + ":SCREENING:1";
    var returning = PREFIX + ":RETURN:1";
    var returned = PREFIX + ":RETURNED:1";
    var releaseAt = Instant.ofEpochMilli(environment.currentTimeMillis()).plus(Duration.ofDays(7));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(
      ExtraDepositStep.waitingFor(new ResultWait(deposit, POSTING_TIMEOUT)),
      ExtraDepositStep.waitingFor(new ResultWait(screening, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(returning, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(returned, POSTING_TIMEOUT)),
      ExtraDepositStep.settledReleasingAt(releaseAt));
    start();
    workflow().postingResult(new PostingSignal(deposit, PostingOutcome.POSTED));
    awaitNext(2);
    workflow().screeningResult(new ScreeningSignal(screening, ScreeningDecision.PROCEED));
    awaitNext(3);
    workflow().transferResult(new TransferSignal(returning, TransferOutcome.COMPLETED, "0xrefund", null, null));
    awaitNext(4);
    workflow().postingResult(new PostingSignal(returned, PostingOutcome.POSTED));
    awaitNext(5);
    environment.sleep(Duration.ofDays(7).plusMinutes(1));
    awaitClosed();

    // when
    var history = write("cooldown-refunded-and-released.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAHeldCooldownDepositRefundedAfterReview() throws IOException {
    // given
    var deposit = PREFIX + ":DEPOSIT:1";
    var screening = PREFIX + ":SCREENING:1";
    var returning = PREFIX + ":RETURN:1";
    var returned = PREFIX + ":RETURNED:1";
    var releaseAt = Instant.ofEpochMilli(environment.currentTimeMillis()).plus(Duration.ofDays(7));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(
      ExtraDepositStep.waitingFor(new ResultWait(deposit, POSTING_TIMEOUT)),
      ExtraDepositStep.waitingFor(new ResultWait(screening, Duration.ofMinutes(30))),
      ExtraDepositStep.WAITING_FOR_A_CHANGE,
      ExtraDepositStep.waitingFor(new ResultWait(returning, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(returned, POSTING_TIMEOUT)),
      ExtraDepositStep.settledReleasingAt(releaseAt));
    start();
    workflow().postingResult(new PostingSignal(deposit, PostingOutcome.POSTED));
    awaitNext(2);
    workflow().screeningResult(new ScreeningSignal(screening, ScreeningDecision.HOLD));
    awaitNext(3);
    workflow().changed();
    awaitNext(4);
    workflow().transferResult(new TransferSignal(returning, TransferOutcome.COMPLETED, "0xrefund", null, null));
    awaitNext(5);
    workflow().postingResult(new PostingSignal(returned, PostingOutcome.POSTED));
    awaitNext(6);
    environment.sleep(Duration.ofDays(7).plusMinutes(1));
    awaitClosed();

    // when
    var history = write("cooldown-held-refunded-after-review.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordACooldownDepositMovedReleasedAndClaimed() throws IOException {
    // given
    var deposit = PREFIX + ":DEPOSIT:1";
    var screening = PREFIX + ":SCREENING:1";
    var hold = PREFIX + ":HOLD:1";
    var held = PREFIX + ":HELD:1";
    var claim = PREFIX + ":CLAIM:1";
    var claimed = PREFIX + ":CLAIMED:1";
    var now = Instant.ofEpochMilli(environment.currentTimeMillis());
    var wakeAt = now.plus(Duration.ofDays(7));
    var releaseAt = now.plus(Duration.ofDays(14));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(
      ExtraDepositStep.waitingFor(new ResultWait(deposit, POSTING_TIMEOUT)),
      ExtraDepositStep.waitingFor(new ResultWait(screening, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingUntil(wakeAt),
      ExtraDepositStep.waitingFor(new ResultWait(hold, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(held, POSTING_TIMEOUT)),
      ExtraDepositStep.waitingUntil(releaseAt),
      ExtraDepositStep.WAITING_FOR_A_CHANGE,
      ExtraDepositStep.waitingFor(new ResultWait(claim, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(claimed, POSTING_TIMEOUT)),
      ExtraDepositStep.SETTLED);
    start();
    workflow().postingResult(new PostingSignal(deposit, PostingOutcome.POSTED));
    awaitNext(2);
    workflow().screeningResult(new ScreeningSignal(screening, ScreeningDecision.PROCEED));
    awaitNext(3);
    environment.sleep(Duration.ofDays(7).plusMinutes(1));
    awaitNext(4);
    workflow().transferResult(new TransferSignal(hold, TransferOutcome.COMPLETED, "0xmove", null, null));
    awaitNext(5);
    workflow().postingResult(new PostingSignal(held, PostingOutcome.POSTED));
    awaitNext(6);
    environment.sleep(Duration.ofDays(7).plusMinutes(1));
    awaitNext(7);
    workflow().changed();
    awaitNext(8);
    workflow().transferResult(new TransferSignal(claim, TransferOutcome.COMPLETED, "0xclaim", null, null));
    awaitNext(9);
    workflow().postingResult(new PostingSignal(claimed, PostingOutcome.POSTED));
    awaitClosed();

    // when
    var history = write("cooldown-moved-released-and-claimed.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordACooldownRefundWhoseAddressIsScreenedThenSent() throws IOException {
    // given
    var deposit = PREFIX + ":DEPOSIT:1";
    var screening = PREFIX + ":SCREENING:1";
    var address = PREFIX + ":ADDRESS:1";
    var returning = PREFIX + ":RETURN:1";
    var returned = PREFIX + ":RETURNED:1";
    var releaseAt = Instant.ofEpochMilli(environment.currentTimeMillis()).plus(Duration.ofDays(7));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(
      ExtraDepositStep.waitingFor(new ResultWait(deposit, POSTING_TIMEOUT)),
      ExtraDepositStep.waitingFor(new ResultWait(screening, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(address, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(returning, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(returned, POSTING_TIMEOUT)),
      ExtraDepositStep.settledReleasingAt(releaseAt));
    start();
    workflow().postingResult(new PostingSignal(deposit, PostingOutcome.POSTED));
    awaitNext(2);
    workflow().screeningResult(new ScreeningSignal(screening, ScreeningDecision.PROCEED));
    awaitNext(3);
    workflow().screeningResult(new ScreeningSignal(address, ScreeningDecision.PROCEED));
    awaitNext(4);
    workflow().transferResult(new TransferSignal(returning, TransferOutcome.COMPLETED, "0xrefund", null, null));
    awaitNext(5);
    workflow().postingResult(new PostingSignal(returned, PostingOutcome.POSTED));
    awaitNext(6);
    environment.sleep(Duration.ofDays(7).plusMinutes(1));
    awaitClosed();

    // when
    var history = write("cooldown-refund-address-screened-then-sent.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordACooldownRefundWhoseAddressIsRefusedThenAnOperatorsAddressSent() throws IOException {
    // given
    var deposit = PREFIX + ":DEPOSIT:1";
    var screening = PREFIX + ":SCREENING:1";
    var refused = PREFIX + ":ADDRESS:1";
    var address = PREFIX + ":ADDRESS:2";
    var returning = PREFIX + ":RETURN:1";
    var returned = PREFIX + ":RETURNED:1";
    var releaseAt = Instant.ofEpochMilli(environment.currentTimeMillis()).plus(Duration.ofDays(7));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(
      ExtraDepositStep.waitingFor(new ResultWait(deposit, POSTING_TIMEOUT)),
      ExtraDepositStep.waitingFor(new ResultWait(screening, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(refused, Duration.ofMinutes(30))),
      ExtraDepositStep.WAITING_FOR_A_CHANGE,
      ExtraDepositStep.waitingFor(new ResultWait(address, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(returning, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(returned, POSTING_TIMEOUT)),
      ExtraDepositStep.settledReleasingAt(releaseAt));
    start();
    workflow().postingResult(new PostingSignal(deposit, PostingOutcome.POSTED));
    awaitNext(2);
    workflow().screeningResult(new ScreeningSignal(screening, ScreeningDecision.PROCEED));
    awaitNext(3);
    workflow().screeningResult(new ScreeningSignal(refused, ScreeningDecision.REFUSE));
    awaitNext(4);
    workflow().changed();
    awaitNext(5);
    workflow().screeningResult(new ScreeningSignal(address, ScreeningDecision.PROCEED));
    awaitNext(6);
    workflow().transferResult(new TransferSignal(returning, TransferOutcome.COMPLETED, "0xrefund", null, null));
    awaitNext(7);
    workflow().postingResult(new PostingSignal(returned, PostingOutcome.POSTED));
    awaitNext(8);
    environment.sleep(Duration.ofDays(7).plusMinutes(1));
    awaitClosed();

    // when
    var history = write("cooldown-refund-address-refused-then-operators-address-sent.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordACooldownRefundWhoseAddressIsRefusedThenRetried() throws IOException {
    // given
    var deposit = PREFIX + ":DEPOSIT:1";
    var screening = PREFIX + ":SCREENING:1";
    var refused = PREFIX + ":ADDRESS:1";
    var again = PREFIX + ":ADDRESS:2";
    var returning = PREFIX + ":RETURN:1";
    var returned = PREFIX + ":RETURNED:1";
    var releaseAt = Instant.ofEpochMilli(environment.currentTimeMillis()).plus(Duration.ofDays(7));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(
      ExtraDepositStep.waitingFor(new ResultWait(deposit, POSTING_TIMEOUT)),
      ExtraDepositStep.waitingFor(new ResultWait(screening, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(refused, Duration.ofMinutes(30))),
      ExtraDepositStep.WAITING_FOR_A_CHANGE,
      ExtraDepositStep.waitingFor(new ResultWait(again, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(returning, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(returned, POSTING_TIMEOUT)),
      ExtraDepositStep.settledReleasingAt(releaseAt));
    start();
    workflow().postingResult(new PostingSignal(deposit, PostingOutcome.POSTED));
    awaitNext(2);
    workflow().screeningResult(new ScreeningSignal(screening, ScreeningDecision.PROCEED));
    awaitNext(3);
    workflow().screeningResult(new ScreeningSignal(refused, ScreeningDecision.REFUSE));
    awaitNext(4);
    workflow().changed();
    awaitNext(5);
    workflow().screeningResult(new ScreeningSignal(again, ScreeningDecision.PROCEED));
    awaitNext(6);
    workflow().transferResult(new TransferSignal(returning, TransferOutcome.COMPLETED, "0xrefund", null, null));
    awaitNext(7);
    workflow().postingResult(new PostingSignal(returned, PostingOutcome.POSTED));
    awaitNext(8);
    environment.sleep(Duration.ofDays(7).plusMinutes(1));
    awaitClosed();

    // when
    var history = write("cooldown-refund-address-refused-then-retried.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordACooldownRefundWhoseAddressScreeningTimedOutThenRetried() throws IOException {
    // given
    var deposit = PREFIX + ":DEPOSIT:1";
    var screening = PREFIX + ":SCREENING:1";
    var delayed = PREFIX + ":ADDRESS:1";
    var again = PREFIX + ":ADDRESS:2";
    var returning = PREFIX + ":RETURN:1";
    var returned = PREFIX + ":RETURNED:1";
    var releaseAt = Instant.ofEpochMilli(environment.currentTimeMillis()).plus(Duration.ofDays(7));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(
      ExtraDepositStep.waitingFor(new ResultWait(deposit, POSTING_TIMEOUT)),
      ExtraDepositStep.waitingFor(new ResultWait(screening, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(delayed, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(again, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(returning, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(returned, POSTING_TIMEOUT)),
      ExtraDepositStep.settledReleasingAt(releaseAt.plus(Duration.ofHours(1))));
    start();
    workflow().postingResult(new PostingSignal(deposit, PostingOutcome.POSTED));
    awaitNext(2);
    workflow().screeningResult(new ScreeningSignal(screening, ScreeningDecision.PROCEED));
    awaitNext(3);
    environment.sleep(Duration.ofMinutes(31));
    then(activities).should(timeout(PATIENCE.toMillis())).timedOut(EXCHANGE_ID, TRANSFER_ID, delayed);
    workflow().changed();
    awaitNext(4);
    workflow().screeningResult(new ScreeningSignal(again, ScreeningDecision.PROCEED));
    awaitNext(5);
    workflow().transferResult(new TransferSignal(returning, TransferOutcome.COMPLETED, "0xrefund", null, null));
    awaitNext(6);
    workflow().postingResult(new PostingSignal(returned, PostingOutcome.POSTED));
    awaitNext(7);
    environment.sleep(Duration.ofDays(7).plusHours(2));
    awaitClosed();

    // when
    var history = write("cooldown-refund-address-screening-timed-out-then-retried.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordAClaimFromTheHoldingWalletWhoseAddressIsScreenedThenSent() throws IOException {
    // given
    var deposit = PREFIX + ":DEPOSIT:1";
    var screening = PREFIX + ":SCREENING:1";
    var hold = PREFIX + ":HOLD:1";
    var held = PREFIX + ":HELD:1";
    var address = PREFIX + ":ADDRESS:1";
    var claim = PREFIX + ":CLAIM:1";
    var claimed = PREFIX + ":CLAIMED:1";
    var now = Instant.ofEpochMilli(environment.currentTimeMillis());
    var wakeAt = now.plus(Duration.ofDays(7));
    var releaseAt = now.plus(Duration.ofDays(14));
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(
      ExtraDepositStep.waitingFor(new ResultWait(deposit, POSTING_TIMEOUT)),
      ExtraDepositStep.waitingFor(new ResultWait(screening, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingUntil(wakeAt),
      ExtraDepositStep.waitingFor(new ResultWait(hold, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(held, POSTING_TIMEOUT)),
      ExtraDepositStep.waitingUntil(releaseAt),
      ExtraDepositStep.WAITING_FOR_A_CHANGE,
      ExtraDepositStep.waitingFor(new ResultWait(address, Duration.ofMinutes(30))),
      ExtraDepositStep.waitingFor(new ResultWait(claim, Duration.ofHours(2))),
      ExtraDepositStep.waitingFor(new ResultWait(claimed, POSTING_TIMEOUT)),
      ExtraDepositStep.SETTLED);
    start();
    workflow().postingResult(new PostingSignal(deposit, PostingOutcome.POSTED));
    awaitNext(2);
    workflow().screeningResult(new ScreeningSignal(screening, ScreeningDecision.PROCEED));
    awaitNext(3);
    environment.sleep(Duration.ofDays(7).plusMinutes(1));
    awaitNext(4);
    workflow().transferResult(new TransferSignal(hold, TransferOutcome.COMPLETED, "0xmove", null, null));
    awaitNext(5);
    workflow().postingResult(new PostingSignal(held, PostingOutcome.POSTED));
    awaitNext(6);
    environment.sleep(Duration.ofDays(7).plusMinutes(1));
    awaitNext(7);
    workflow().changed();
    awaitNext(8);
    workflow().screeningResult(new ScreeningSignal(address, ScreeningDecision.PROCEED));
    awaitNext(9);
    workflow().transferResult(new TransferSignal(claim, TransferOutcome.COMPLETED, "0xclaim", null, null));
    awaitNext(10);
    workflow().postingResult(new PostingSignal(claimed, PostingOutcome.POSTED));
    awaitClosed();

    // when
    var history = write("cooldown-claim-address-screened-then-sent.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  @Test
  void shouldRecordADepositDroppedWhileConfirming() throws IOException {
    // given
    given(activities.next(EXCHANGE_ID, TRANSFER_ID)).willReturn(ExtraDepositStep.WAITING_FOR_A_CHANGE,
      ExtraDepositStep.SETTLED);
    start();
    workflow().changed();
    awaitClosed();

    // when
    var history = write("dropped-while-confirming.json");

    // then
    assertThat(history).isNotEmptyFile();
  }

  private void start() {
    var options = WorkflowOptions.newBuilder().setTaskQueue(TASK_QUEUE).setWorkflowId(WORKFLOW_ID).build();
    var workflow = client.newWorkflowStub(ExtraDepositWorkflow.class, options);
    var request = client.newSignalWithStartRequest();
    request.add(workflow::run, new ExtraDepositStart(EXCHANGE_ID, TRANSFER_ID));
    request.add(workflow::changed);
    client.signalWithStart(request);
  }

  private ExtraDepositWorkflow workflow() {
    return client.newWorkflowStub(ExtraDepositWorkflow.class, WORKFLOW_ID);
  }

  private void awaitNext(int times) {
    then(activities).should(timeout(PATIENCE.toMillis()).times(times)).next(EXCHANGE_ID, TRANSFER_ID);
  }

  private void awaitClosed() {
    await().atMost(PATIENCE).until(() -> environment.getWorkflowServiceStubs().blockingStub()
      .describeWorkflowExecution(DescribeWorkflowExecutionRequest.newBuilder()
        .setNamespace(environment.getNamespace())
        .setExecution(WorkflowExecution.newBuilder().setWorkflowId(WORKFLOW_ID))
        .build())
      .getWorkflowExecutionInfo().getStatus() == WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED);
  }

  private Path write(String name) throws IOException {
    var directory = Path.of(System.getProperty(ExchangeWorkflowHistoryRecorder.DIRECTORY))
      .resolveSibling(ExtraDepositWorkflowReplayTest.HISTORIES);
    Files.createDirectories(directory);
    return Files.writeString(directory.resolve(name), client.fetchHistory(WORKFLOW_ID).toJson(true),
      StandardOpenOption.CREATE_NEW);
  }
}
