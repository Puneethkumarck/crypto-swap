package com.cryptoswap.exchange.infrastructure.workflow;

import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.uniquePostedExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withConfirmingExtraDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.ExtraDepositWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class TemporalExtraDepositWorkflowSignalsIntegrationTest extends FullContextIntegrationTest {

  private static final Duration WITHIN = Duration.ofSeconds(20);

  private final ExtraDepositWorkflowSignals signals;
  private final ExchangeCommandHandler commandHandler;
  private final ExchangeRepository exchanges;
  private final WorkflowClient workflowClient;

  @Autowired
  TemporalExtraDepositWorkflowSignalsIntegrationTest(ObjectMapper objectMapper, ExtraDepositWorkflowSignals signals,
    ExchangeCommandHandler commandHandler, ExchangeRepository exchanges, WorkflowClient workflowClient) {
    super(objectMapper);
    this.signals = signals;
    this.commandHandler = commandHandler;
    this.exchanges = exchanges;
    this.workflowClient = workflowClient;
  }

  @Test
  void shouldStartTheRecordsWorkflowOnItsFirstChange() {
    // given
    var exchangeId = exchanges.save(withConfirmingExtraDeposit(uniquePostedExchange())).publicId();

    // when
    signals.changed(exchangeId, EXTRA_TRANSFER_ID);

    // then
    await().atMost(WITHIN).untilAsserted(() -> assertThat(statusOf(exchangeId))
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING));
  }

  @Test
  void shouldCompleteTheWorkflowOfARecordDroppedWhileConfirming() {
    // given
    var exchangeId = exchanges.save(withConfirmingExtraDeposit(uniquePostedExchange())).publicId();
    signals.changed(exchangeId, EXTRA_TRANSFER_ID);

    // when
    commandHandler.dropExtraDeposit(exchangeId, EXTRA_TRANSFER_ID);

    // then
    await().atMost(WITHIN).untilAsserted(() -> assertThat(statusOf(exchangeId))
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));
  }

  @Test
  void shouldTakeAChangeToAClosedWorkflowAsDone() {
    // given
    var exchangeId = exchanges.save(withConfirmingExtraDeposit(uniquePostedExchange())).publicId();
    commandHandler.dropExtraDeposit(exchangeId, EXTRA_TRANSFER_ID);
    await().atMost(WITHIN).ignoreExceptionsInstanceOf(WorkflowNotFoundException.class)
      .untilAsserted(() -> assertThat(statusOf(exchangeId))
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED));

    // when
    signals.changed(exchangeId, EXTRA_TRANSFER_ID);

    // then
    assertThat(statusOf(exchangeId)).isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED);
  }

  private WorkflowExecutionStatus statusOf(UUID exchangeId) {
    return workflowClient.newUntypedWorkflowStub(ExtraDeposit.workflowIdOf(exchangeId, EXTRA_TRANSFER_ID)).describe()
      .getStatus();
  }
}
