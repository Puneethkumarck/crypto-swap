package com.cryptoswap.exchange.infrastructure.stream;

import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.SOME_STATUS_CHANGE_TIME;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.WRITE_OFF_AMOUNT;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.extraDepositDropLoss;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.ExtraDepositWorkflowSignals;
import com.cryptoswap.exchange.domain.writeoff.WriteOffCommandHandler;
import com.cryptoswap.exchange.infrastructure.workflow.ApprovalSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import com.cryptoswap.exchange.infrastructure.workflow.ExtraDepositSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.RecoverySignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.RefundAddressSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ReviewSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.ShortfallSignalEntry;
import com.cryptoswap.exchange.infrastructure.workflow.TemporalWorkflowStarter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.MessageHeaders;

@ExtendWith(MockitoExtension.class)
class ExchangeOutboxHandlerTest {

  private static final String TOPIC = "status";
  private static final ExchangeWorkflowStart START = new ExchangeWorkflowStart(SOME_EXCHANGE_ID,
    SOME_DEPOSIT_DEADLINE);
  private static final ExchangeStatusChangedEvent STATUS_CHANGED = confirmingStatusChanged(SOME_EXCHANGE_ID,
    SOME_STATUS_CHANGE_TIME);
  private static final String STATUS_CHANGED_JSON = """
    {"exchangeId":"%s","status":"CONFIRMING","changedAt":"2026-12-02T11:15:30.123456Z"}"""
    .formatted(SOME_EXCHANGE_ID);
  private static final OutboxRecordMetadata METADATA = new OutboxRecordMetadata(SOME_EXCHANGE_ID.toString(),
    "handler", Instant.parse("2026-12-02T10:15:30Z"), Map.of(), 0, "record-1", "default");

  @Mock
  private TemporalWorkflowStarter workflowStarter;
  @Mock
  private ExchangeWorkflowSignals workflowSignals;
  @Mock
  private ExtraDepositWorkflowSignals extraDepositSignals;
  @Mock
  private WriteOffCommandHandler writeOffs;
  @Mock
  private StreamBridge streamBridge;

  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
  private ExchangeOutboxHandler handler;

  private record Sent(String json, String key, Object contentType) {

    static Sent of(Message<?> message) {
      return new Sent(new String((byte[]) message.getPayload(), StandardCharsets.UTF_8),
        new String((byte[]) message.getHeaders().get(KafkaHeaders.KEY), StandardCharsets.UTF_8),
        message.getHeaders().get(MessageHeaders.CONTENT_TYPE));
    }
  }

  @BeforeEach
  void setUp() {
    var routing = new EventRouting(Map.of(), Map.of(ExchangeStatusChangedEvent.class.getSimpleName(),
      new EventRouting.Route(EventRouting.Channel.KAFKA, TOPIC)));
    handler = new ExchangeOutboxHandler(workflowStarter, workflowSignals, extraDepositSignals, writeOffs,
      streamBridge,
      routing,
      JsonMapper.builder().build(), meterRegistry);
  }

  @Test
  void shouldStartTheExchangeWorkflow() {
    // when
    handler.handle(START, METADATA);

    // then
    then(workflowStarter).should().start(START);
    then(streamBridge).shouldHaveNoInteractions();
  }

  @Test
  void shouldThrowWhenTheStartFailsSoTheEntryIsTriedAgain() {
    // given
    var failure = new IllegalStateException("Temporal unreachable");
    willThrow(failure).given(workflowStarter).start(START);

    // when / then
    assertThatThrownBy(() -> handler.handle(START, METADATA))
      .isSameAs(failure);
  }

  @Test
  void shouldSignalTheWorkflowThatTheGuestAnswered() {
    // when
    handler.handle(new ApprovalSignalEntry(SOME_EXCHANGE_ID), METADATA);

    // then
    then(workflowSignals).should().approvalAnswered(SOME_EXCHANGE_ID);
    then(streamBridge).shouldHaveNoInteractions();
  }

  @Test
  void shouldSignalTheWorkflowThatTheReviewIsDecided() {
    // when
    handler.handle(new ReviewSignalEntry(SOME_EXCHANGE_ID), METADATA);

    // then
    then(workflowSignals).should().reviewDecided(SOME_EXCHANGE_ID);
    then(streamBridge).shouldHaveNoInteractions();
  }

  @Test
  void shouldSignalTheExtraDepositsWorkflowThatItChanged() {
    // when
    handler.handle(new ExtraDepositSignalEntry(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID), METADATA);

    // then
    then(extraDepositSignals).should().changed(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);
    then(workflowSignals).shouldHaveNoInteractions();
    then(streamBridge).shouldHaveNoInteractions();
  }

  @Test
  void shouldThrowWhenTheExtraDepositSignalFailsSoTheEntryIsTriedAgain() {
    // given
    var failure = new IllegalStateException("Temporal unreachable");
    willThrow(failure).given(extraDepositSignals).changed(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // when / then
    assertThatThrownBy(() -> handler.handle(new ExtraDepositSignalEntry(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID),
      METADATA)).isSameAs(failure);
  }

  @Test
  void shouldRecordTheWriteOffADueEntryCarries() {
    // given
    var loss = extraDepositDropLoss(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, WRITE_OFF_AMOUNT);

    // when
    handler.handle(WriteOffDueEntry.of(loss), METADATA);

    // then
    then(writeOffs).should().record(loss);
    then(streamBridge).shouldHaveNoInteractions();
  }

  @Test
  void shouldSignalTheWorkflowThatARecoveryIsOrdered() {
    // when
    handler.handle(new RecoverySignalEntry(SOME_EXCHANGE_ID), METADATA);

    // then
    then(workflowSignals).should().recoveryOrdered(SOME_EXCHANGE_ID);
    then(streamBridge).shouldHaveNoInteractions();
  }

  @Test
  void shouldSignalTheWorkflowThatItsShortfallIsSettled() {
    // when
    handler.handle(new ShortfallSignalEntry(SOME_EXCHANGE_ID, "shortfall-origin", true), METADATA);

    // then
    then(workflowSignals).should().shortfallSettled(SOME_EXCHANGE_ID, "shortfall-origin", true);
    then(streamBridge).shouldHaveNoInteractions();
  }

  @Test
  void shouldThrowWhenTheAnswerSignalFailsSoTheEntryIsTriedAgain() {
    // given
    var failure = new IllegalStateException("Temporal unreachable");
    willThrow(failure).given(workflowSignals).approvalAnswered(SOME_EXCHANGE_ID);

    // when / then
    assertThatThrownBy(() -> handler.handle(new ApprovalSignalEntry(SOME_EXCHANGE_ID), METADATA))
      .isSameAs(failure);
  }

  @Test
  void shouldSignalTheWorkflowThatTheRefundAddressWasGiven() {
    // when
    handler.handle(new RefundAddressSignalEntry(SOME_EXCHANGE_ID), METADATA);

    // then
    then(workflowSignals).should().refundAddressGiven(SOME_EXCHANGE_ID);
    then(streamBridge).shouldHaveNoInteractions();
  }

  @Test
  void shouldThrowWhenTheSignalFailsSoTheEntryIsTriedAgain() {
    // given
    var failure = new IllegalStateException("Temporal unreachable");
    willThrow(failure).given(workflowSignals).refundAddressGiven(SOME_EXCHANGE_ID);

    // when / then
    assertThatThrownBy(() -> handler.handle(new RefundAddressSignalEntry(SOME_EXCHANGE_ID), METADATA))
      .isSameAs(failure);
  }

  @Test
  void shouldSendAStatusChangeAsJsonUnderTheExchangeId() {
    // given
    var sent = ArgumentCaptor.<Message<?>>captor();
    given(streamBridge.send(toTopic(), sent.capture())).willReturn(true);

    // when
    handler.handle(STATUS_CHANGED, METADATA);

    // then
    assertThat(Sent.of(sent.getValue()))
      .isEqualTo(new Sent(STATUS_CHANGED_JSON, SOME_EXCHANGE_ID.toString(), "application/json"));
  }

  @Test
  void shouldThrowWhenTheSendFailsSoTheOutboxRetries() {
    // given
    given(streamBridge.send(toTopic(), theStatusChange())).willThrow(new MessageDeliveryException("no broker"));

    // when
    var thrown = catchThrowable(() -> handler.handle(STATUS_CHANGED, METADATA));

    // then
    assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("Send failed to " + TOPIC)
      .hasCauseInstanceOf(MessageDeliveryException.class);
  }

  @Test
  void shouldThrowWhenTheBinderRefusesTheSendSoTheOutboxRetries() {
    // given
    given(streamBridge.send(toTopic(), theStatusChange())).willReturn(false);

    // when
    var thrown = catchThrowable(() -> handler.handle(STATUS_CHANGED, METADATA));

    // then
    assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage("Send failed to " + TOPIC);
  }

  @Test
  void shouldRefuseAnEntryWithNoRoute() {
    // when / then
    assertThatThrownBy(() -> handler.handle("unknown", METADATA))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No outbound route for java.lang.String");
    then(workflowStarter).shouldHaveNoInteractions();
    then(streamBridge).shouldHaveNoInteractions();
  }

  @Test
  void shouldCountAnEntryWhoseRetriesAreSpent() {
    // given
    var context = new OutboxFailureContext("record-1", SOME_EXCHANGE_ID.toString(),
      Instant.parse("2026-12-02T10:15:30Z"), 10080, new IllegalStateException("Temporal unreachable"), "handler",
      true, false, Map.of(), "default");

    // when
    handler.onRetriesExhausted(START, context);

    // then
    assertThat(meterRegistry.counter(ExchangeOutboxHandler.FAILED_RECORDS).count()).isEqualTo(1.0);
  }

  private static String toTopic() {
    return argThat(TOPIC::equals);
  }

  private static Object theStatusChange() {
    var expected = new Sent(STATUS_CHANGED_JSON, SOME_EXCHANGE_ID.toString(), "application/json");
    return argThat((Object sent) -> sent instanceof Message<?> message && expected.equals(Sent.of(message)));
  }
}
