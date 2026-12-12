package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.addressScreeningDecision;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;

import com.cryptoswap.compliance.api.model.AddressScreeningDecision;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.ExtraDepositResults;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

class AddressScreeningResultConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);

  @MockitoSpyBean
  private ExchangeWorkflowSignals signals;
  @MockitoSpyBean
  private ExtraDepositResults extraDeposits;

  private final String kafkaBrokers;
  private final String topic;
  private final MeterRegistry meterRegistry;

  private KafkaTestProducer producer;
  private KafkaTestTopic deadLetters;

  @Autowired
  AddressScreeningResultConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment,
    EventRouting routing, MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.topic = routing.inbound().get("address-screening-result");
    this.meterRegistry = meterRegistry;
  }

  @BeforeEach
  void openTopics() {
    producer = new KafkaTestProducer(kafkaBrokers);
    deadLetters = new KafkaTestTopic(kafkaBrokers, topic + EventRouting.DEAD_LETTER_SUFFIX);
  }

  @AfterEach
  void closeTopics() {
    deadLetters.close();
    producer.close();
  }

  @Test
  void shouldDeadLetterARecordThatIsNotJsonAtOnceAndCountIt() {
    // given
    var key = UUID.randomUUID().toString();
    var before = deadLettersCounted();

    // when
    producer.send(topic, key, "not json");

    // then
    assertThat(deadLetteredAndCounted(key, before)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterAResultWithNoDecisionWithoutSignalling() {
    // given
    var exchangeId = UUID.randomUUID();
    var before = deadLettersCounted();

    // when
    send(new AddressScreeningDecision(exchangeId, refundScreeningReference(exchangeId, 1), null));

    // then
    assertThat(deadLetteredAndCounted(exchangeId.toString(), before)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterAResultWhoseWorkflowNeverStartsOnceItsRetriesAreSpent() {
    // given
    var exchangeId = UUID.randomUUID();
    var before = deadLettersCounted();

    // when
    send(addressScreeningDecision(exchangeId, Decision.PROCEED));

    // then
    assertThat(deadLetteredAndCounted(exchangeId.toString(), before)).hasSize(1);
    then(signals).should(times(5)).addressScreened(exchangeId, refundScreeningReference(exchangeId, 1),
      ScreeningDecision.PROCEED);
  }

  @Test
  void shouldHandAnExtraDepositsDecisionToTheExtraDepositsAndNotTheExchangesWorkflow() {
    // given
    var exchangeId = UUID.randomUUID();
    var reference = exchangeId + ":X0123456789:ADDRESS:1";

    // when
    send(new AddressScreeningDecision(exchangeId, reference, Decision.REFUSE));

    // then
    then(extraDeposits).should(timeout(PATIENCE.toMillis())).screeningResult(exchangeId, reference,
      ScreeningDecision.REFUSE);
    then(signals).shouldHaveNoInteractions();
  }

  private void send(AddressScreeningDecision result) {
    producer.send(topic, Objects.requireNonNull(result.exchangeId()).toString(),
      objectMapper.writeValueAsString(result));
  }

  private List<ConsumerRecord<String, String>> deadLetteredAndCounted(String key, double before) {
    var records = deadLetters.await(record -> key.equals(record.key()), 1, PATIENCE);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted()).isEqualTo(before + 1));
    return records;
  }

  private double deadLettersCounted() {
    return meterRegistry.counter(DeadLetterConsumer.METRIC, "queue", topic + EventRouting.DEAD_LETTER_SUFFIX)
      .count();
  }
}
