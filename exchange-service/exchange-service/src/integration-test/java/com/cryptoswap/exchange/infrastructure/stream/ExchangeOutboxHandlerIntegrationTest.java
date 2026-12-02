package com.cryptoswap.exchange.infrastructure.stream;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestamps;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_SEND_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createExchangeBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.atLeast;

import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import com.cryptoswap.exchange.infrastructure.workflow.TemporalWorkflowStarter;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import io.grpc.StatusRuntimeException;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

// The relay on the Temporal dev server: an Exchange whose record committed gets its Workflow, under
// its Exchange ID, even when the first start fails (ADR-0024). Until the relay has run, Temporal
// knows no Workflow by that ID. The starter is spied on only to make a
// start fail once; everything else runs for real.
class ExchangeOutboxHandlerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration RELAYED_WITHIN = Duration.ofSeconds(20);

  private final ExchangeCommandHandler commandHandler;
  private final WorkflowClient workflowClient;

  @MockitoSpyBean
  private TemporalWorkflowStarter workflowStarter;

  @Autowired
  ExchangeOutboxHandlerIntegrationTest(ObjectMapper objectMapper, ExchangeCommandHandler commandHandler,
    WorkflowClient workflowClient) {
    super(objectMapper);
    this.commandHandler = commandHandler;
    this.workflowClient = workflowClient;
  }

  @Test
  void shouldStartTheWorkflowOfACreatedExchangeUnderItsExchangeId() {
    // given
    var created = newExchange();

    // when
    commandHandler.create(created);

    // then
    await().atMost(RELAYED_WITHIN).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .untilAsserted(() -> assertThat(status(created.exchangeId()))
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING));
  }

  @Test
  void shouldTryAFailedStartAgain() {
    // given
    var created = newExchange();
    // The deadline comes from the service's clock; the matcher ignores instants.
    var start = new ExchangeWorkflowStart(created.exchangeId(), Instant.EPOCH);
    willThrow(new IllegalStateException("Temporal unreachable")).willCallRealMethod().given(workflowStarter)
      .start(argThatIsEqualIgnoringTimestamps(start));

    // when
    commandHandler.create(created);

    // then
    await().atMost(RELAYED_WITHIN).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .untilAsserted(() -> assertThat(status(created.exchangeId()))
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING));
    then(workflowStarter).should(atLeast(2)).start(argThatIsEqualIgnoringTimestamps(start));
  }

  // A new Exchange under its own Exchange ID and key, so tests sharing the database do not meet.
  private static NewExchange newExchange() {
    var request = createExchangeBuilder().idempotencyKey(new IdempotencyKey(UUID.randomUUID())).build();
    return new NewExchange(Exchange.newExchangeId(), request, BTC_ETH_SEND_ESTIMATE, SOME_DEPOSIT_ADDRESS);
  }

  private WorkflowExecutionStatus status(UUID exchangeId) {
    var request = DescribeWorkflowExecutionRequest.newBuilder()
      .setNamespace(workflowClient.getOptions().getNamespace())
      .setExecution(WorkflowExecution.newBuilder().setWorkflowId(exchangeId.toString()))
      .build();
    return workflowClient.getWorkflowServiceStubs().blockingStub().describeWorkflowExecution(request)
      .getWorkflowExecutionInfo().getStatus();
  }
}
