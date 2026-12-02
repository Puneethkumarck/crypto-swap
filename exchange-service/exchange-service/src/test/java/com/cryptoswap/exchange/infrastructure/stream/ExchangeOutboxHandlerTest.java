package com.cryptoswap.exchange.infrastructure.stream;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import com.cryptoswap.exchange.infrastructure.workflow.TemporalWorkflowStarter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeOutboxHandlerTest {

  private static final ExchangeWorkflowStart START = new ExchangeWorkflowStart(SOME_EXCHANGE_ID,
    SOME_DEPOSIT_DEADLINE);
  private static final OutboxRecordMetadata METADATA = new OutboxRecordMetadata(SOME_EXCHANGE_ID.toString(),
    "handler", Instant.parse("2026-12-02T10:15:30Z"), Map.of(), 0, "record-1", "default");

  @Mock
  private TemporalWorkflowStarter workflowStarter;

  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
  private ExchangeOutboxHandler handler;

  @BeforeEach
  void setUp() {
    handler = new ExchangeOutboxHandler(workflowStarter, meterRegistry);
  }

  @Test
  void shouldStartTheExchangeWorkflow() {
    // when
    handler.handle(START, METADATA);

    // then
    then(workflowStarter).should().start(START);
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
  void shouldRefuseAnEntryItCannotRelay() {
    // when / then
    assertThatThrownBy(() -> handler.handle("unknown", METADATA))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No relay for String");
    then(workflowStarter).shouldHaveNoInteractions();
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
}
