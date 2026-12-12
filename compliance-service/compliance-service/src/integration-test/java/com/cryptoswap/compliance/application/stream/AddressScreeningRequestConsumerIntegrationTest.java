package com.cryptoswap.compliance.application.stream;

import static com.cryptoswap.compliance.api.model.AddressScreeningFixtures.addressScreeningRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import com.cryptoswap.compliance.api.model.AddressScreeningDecision;
import com.cryptoswap.compliance.api.model.AddressScreeningRequest;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.application.config.EventRouting;
import com.cryptoswap.compliance.domain.common.model.Asset;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.domain.screening.ScreeningProvider;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import com.cryptoswap.compliance.test.KafkaTestProducer;
import com.cryptoswap.compliance.test.KafkaTestTopic;
import com.cryptoswap.compliance.test.TestcontainersConfiguration;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

class AddressScreeningRequestConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);
  private static final Duration QUIET = Duration.ofSeconds(4);
  private static final String OTHER_ADDRESS = "0x52908400098527886E0F7030069857D2E4169EE7";

  @MockitoBean
  private ScreeningProvider screeningProvider;

  private final String kafkaBrokers;
  private final EventRouting routing;
  private final ComplianceRecordRepository complianceRecordRepository;
  private final MeterRegistry meterRegistry;

  private KafkaTestProducer producer;
  private KafkaTestTopic results;
  private KafkaTestTopic deadLetters;

  @Autowired
  AddressScreeningRequestConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment,
    EventRouting routing, ComplianceRecordRepository complianceRecordRepository, MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.routing = routing;
    this.complianceRecordRepository = complianceRecordRepository;
    this.meterRegistry = meterRegistry;
  }

  @BeforeEach
  void openTopics() {
    producer = new KafkaTestProducer(kafkaBrokers);
    results = new KafkaTestTopic(kafkaBrokers, routing.outputFor(AddressScreeningDecision.class).destination());
    deadLetters = new KafkaTestTopic(kafkaBrokers, deadLetterTopic());
  }

  @AfterEach
  void closeTopics() {
    results.close();
    deadLetters.close();
    producer.close();
  }

  @Test
  void shouldRecordTheScreeningAndPublishTheDecisionKeyedByTheExchangeId() {
    // given
    var request = newRequest();
    given(screeningProvider.screenAddress(Asset.USDT, request.address())).willReturn(ScreeningResult.FLAGGED);

    // when
    send(request);

    // then
    var published = results.await(keyOf(request), 1, PATIENCE);
    assertThat(published).singleElement().satisfies(record -> {
      assertThat(record.key()).isEqualTo(request.exchangeId().toString());
      assertThat(decisionOf(record))
        .isEqualTo(new AddressScreeningDecision(request.exchangeId(), request.reference(), Decision.REFUSE));
    });
    assertThat(complianceRecordRepository.findFirstByReference(request.reference())).isPresent();
  }

  @Test
  void shouldScreenARedeliveredRequestOnceAndPublishOnce() {
    // given
    var request = newRequest();
    var later = request.toBuilder().reference(request.reference() + ":later").build();
    given(screeningProvider.screenAddress(Asset.USDT, request.address())).willReturn(ScreeningResult.CLEAR);

    // when
    send(request);
    send(request);
    send(later);

    // then
    results.await(referenceOf(later), 1, PATIENCE);
    assertThat(results.readFor(referenceOf(request), Duration.ofSeconds(1))).hasSize(1);
    then(screeningProvider).should(times(2)).screenAddress(Asset.USDT, request.address());
  }

  @Test
  void shouldNotScreenAgainARequestAnsweredWhileTheVendorWasUnavailable() {
    // given
    var request = newRequest();
    given(screeningProvider.screenAddress(Asset.USDT, request.address())).willReturn(ScreeningResult.UNAVAILABLE);
    send(request);
    results.await(referenceOf(request), 1, PATIENCE);
    var later = request.toBuilder().reference(request.reference() + ":later").build();

    // when
    send(request);
    send(later);

    // then
    results.await(referenceOf(later), 1, PATIENCE);
    assertThat(results.readFor(referenceOf(request), Duration.ofSeconds(1)))
      .extracting(record -> decisionOf(record).decision())
      .containsExactly(Decision.REFUSE);
    then(screeningProvider).should(times(2)).screenAddress(Asset.USDT, request.address());
  }

  @Test
  void shouldDeadLetterAReferenceReusedForAnotherAddress() {
    // given
    var request = newRequest();
    var reused = request.toBuilder().address(OTHER_ADDRESS).build();
    given(screeningProvider.screenAddress(Asset.USDT, request.address())).willReturn(ScreeningResult.CLEAR);
    send(request);
    results.await(keyOf(request), 1, PATIENCE);

    // when
    send(reused);

    // then
    assertThat(deadLetters.await(keyOf(request), 1, PATIENCE)).hasSize(1);
    then(screeningProvider).should(times(0)).screenAddress(Asset.USDT, OTHER_ADDRESS);
    assertThat(results.readFor(keyOf(request), Duration.ofSeconds(1))).hasSize(1);
  }

  @Test
  void shouldDeadLetterAnInvalidRequestWithoutCallingTheVendorAndCountIt() {
    // given
    var request = newRequest().toBuilder().address(" ").build();
    var before = deadLetteredSoFar();

    // when
    send(request);

    // then
    assertThat(deadLetters.await(keyOf(request), 1, PATIENCE)).hasSize(1);
    assertThat(deadLetters.readFor(keyOf(request), QUIET)).hasSize(1);
    then(screeningProvider).shouldHaveNoInteractions();
    await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> assertThat(deadLettered()).isEqualTo(before + 1));
  }

  private AddressScreeningRequest newRequest() {
    var exchangeId = UUID.randomUUID();
    return addressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":REFUND_SCREENING_TRIGGERED:1").build();
  }

  private void send(AddressScreeningRequest request) {
    producer.send(requestTopic(), request.exchangeId().toString(), objectMapper.writeValueAsString(request));
  }

  private String requestTopic() {
    return routing.inputFor("address-screening-request");
  }

  private String deadLetterTopic() {
    return requestTopic() + EventRouting.DEAD_LETTER_SUFFIX;
  }

  private double deadLettered() {
    var counter = meterRegistry.find(DeadLetterConsumer.METRIC).tag("queue", deadLetterTopic()).counter();
    return counter == null ? 0 : counter.count();
  }

  private double deadLetteredSoFar() {
    var onTopic = deadLetters.readFor(record -> true, Duration.ofSeconds(1)).size();
    await().atMost(5, TimeUnit.SECONDS).until(() -> deadLettered() >= onTopic);
    return deadLettered();
  }

  private AddressScreeningDecision decisionOf(ConsumerRecord<String, String> record) {
    return objectMapper.readValue(record.value(), AddressScreeningDecision.class);
  }

  private static Predicate<ConsumerRecord<String, String>> keyOf(AddressScreeningRequest request) {
    return record -> request.exchangeId().toString().equals(record.key());
  }

  private Predicate<ConsumerRecord<String, String>> referenceOf(AddressScreeningRequest request) {
    return record -> decisionOf(record).reference().equals(request.reference());
  }
}
