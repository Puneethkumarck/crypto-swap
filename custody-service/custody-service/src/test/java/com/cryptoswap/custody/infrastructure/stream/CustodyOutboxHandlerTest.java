package com.cryptoswap.custody.infrastructure.stream;

import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.application.config.EventRouting;
import com.cryptoswap.custody.application.config.EventRouting.Channel;
import com.cryptoswap.custody.application.config.EventRouting.Route;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.namastack.outbox.handler.OutboxFailureContext;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;

@ExtendWith(MockitoExtension.class)
class CustodyOutboxHandlerTest {

  private static final String TOPIC = "test-cswap-custody.deposit-notifications.v1";
  private static final DepositNotification NOTIFICATION = new DepositNotification(SOME_EXCHANGE_ID, "0xabc",
    "59cd72485007a239fb00282ed480da1f", "0xhash", 2, AssetCode.ETH, new BigDecimal("0.5"),
    Instant.parse("2026-12-01T09:00:00Z"));
  private static final OutboxRecordMetadata METADATA = new OutboxRecordMetadata(SOME_EXCHANGE_ID.toString(),
    "handler", Instant.parse("2026-12-01T09:00:00Z"), Map.of(), 0, "record-1", "default");

  @Mock
  private StreamBridge streamBridge;

  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
  private CustodyOutboxHandler handler;

  @BeforeEach
  void setUp() {
    var routing = new EventRouting(Map.of(), Map.of("DepositNotification", new Route(Channel.KAFKA, TOPIC)));
    handler = new CustodyOutboxHandler(streamBridge, routing, meterRegistry);
  }

  @Test
  void shouldSendTheRecordToItsTopicKeyedAsTheOutboxKeyedIt() {
    // given
    given(streamBridge.send(toTopic(), keyedNotification())).willReturn(true);

    // when
    handler.handle(NOTIFICATION, METADATA);

    // then
    then(streamBridge).should().send(toTopic(), keyedNotification());
  }

  @Test
  void shouldThrowWhenTheSendFailsSoTheOutboxRetries() {
    // given
    given(streamBridge.send(toTopic(), keyedNotification())).willReturn(false);

    // when / then
    assertThatThrownBy(() -> handler.handle(NOTIFICATION, METADATA))
      .isInstanceOf(IllegalStateException.class)
      .hasMessage("Send failed for binding " + TOPIC);
  }

  @Test
  void shouldRefuseAPayloadWithoutARoute() {
    // when / then
    assertThatThrownBy(() -> handler.handle("not a contract", METADATA))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No outbound route for String");
  }

  @Test
  void shouldCountARecordWhoseRetriesAreSpent() {
    // given
    var context = new OutboxFailureContext("record-1", SOME_EXCHANGE_ID.toString(),
      Instant.parse("2026-12-01T09:00:00Z"), 6, new IllegalStateException("down"), "handler", true, false, Map.of(),
      "default");

    // when
    handler.onRetriesExhausted(NOTIFICATION, context);

    // then
    assertThat(meterRegistry.counter(CustodyOutboxHandler.FAILED_RECORDS).count()).isEqualTo(1.0);
  }

  private static String toTopic() {
    return argThat(TOPIC::equals);
  }

  // Matches the message the handler builds: the contract as payload and the outbox key, as UTF-8
  // bytes, as Kafka key.
  private static Object keyedNotification() {
    return argThat((Object sent) -> sent instanceof Message<?> message
      && NOTIFICATION.equals(message.getPayload())
      && message.getHeaders().get(KafkaHeaders.KEY) instanceof byte[] key
      && SOME_EXCHANGE_ID.toString().equals(new String(key, StandardCharsets.UTF_8)));
  }
}
