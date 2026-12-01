package com.cryptoswap.venue.infrastructure.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.DepositCreditedEvent;
import com.cryptoswap.venue.application.config.EventRouting;
import com.cryptoswap.venue.application.config.EventRouting.Channel;
import com.cryptoswap.venue.application.config.EventRouting.Route;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;

@ExtendWith(MockitoExtension.class)
class VenueOutboxHandlerTest {

  private static final String DESTINATION = "test-venue-deposit-watch-status-notifications";
  private static final String KEY = "0b8d3f0e-6a3c-4c41-9d2f-7c1d2a5e9f10";
  private static final DepositCreditedEvent EVENT = new DepositCreditedEvent(
    UUID.fromString("7f6e2c1a-4b3d-4e5f-8a9b-0c1d2e3f4a5b"), UUID.fromString(KEY), "sweep-1",
    Asset.ETH, "0xabc", new CryptoAmountResponse("1.5", Asset.ETH), Instant.parse("2026-12-01T08:00:00Z"));
  private static final OutboxRecordMetadata METADATA = new OutboxRecordMetadata(KEY, "handler",
    Instant.parse("2026-12-01T08:00:00Z"), Map.of(), 0, "record-1", "default");

  @Mock
  private StreamBridge streamBridge;

  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
  private VenueOutboxHandler handler;

  @BeforeEach
  void setUp() {
    var routing = new EventRouting(Map.of("WatchDepositCommand", "commands"),
      Map.of("DepositCreditedEvent", new Route(Channel.KAFKA, DESTINATION)));
    handler = new VenueOutboxHandler(streamBridge, routing, meterRegistry);
  }

  @Test
  void shouldSendTheEventKeyedByTheRecordKey() {
    // given
    given(streamBridge.send(eq(DESTINATION), argThat(VenueOutboxHandlerTest::isTheEventKeyedByTheExchangeId)))
      .willReturn(true);

    // when
    handler.handle(EVENT, METADATA);

    // then
    then(streamBridge).should().send(eq(DESTINATION), argThat(VenueOutboxHandlerTest::isTheEventKeyedByTheExchangeId));
  }

  @Test
  void shouldThrowWhenTheSendFailsSoTheRecordIsTriedAgain() {
    // given
    given(streamBridge.send(eq(DESTINATION), argThat(VenueOutboxHandlerTest::isTheEventKeyedByTheExchangeId)))
      .willReturn(false);

    // when / then
    assertThatThrownBy(() -> handler.handle(EVENT, METADATA))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Send failed for destination " + DESTINATION);
  }

  @Test
  void shouldCountARecordWhoseRetriesAreSpent() {
    // given
    var context = new OutboxFailureContext("record-1", KEY, Instant.parse("2026-12-01T08:00:00Z"), 6,
      new IllegalStateException("broker gone"), "handler", true, false, Map.of(), "default");

    // when
    handler.onRetriesExhausted(EVENT, context);

    // then
    assertThat(meterRegistry.counter(VenueOutboxHandler.FAILED_RECORDS).count()).isEqualTo(1.0);
  }

  private static boolean isTheEventKeyedByTheExchangeId(Object data) {
    return data instanceof Message<?> message && EVENT.equals(message.getPayload())
      && Arrays.equals((byte[]) message.getHeaders().get(KafkaHeaders.KEY), KEY.getBytes(StandardCharsets.UTF_8));
  }
}
