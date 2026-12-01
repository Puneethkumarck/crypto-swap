package com.cryptoswap.compliance.application.stream;

import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.depositScreeningRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.compliance.application.config.EventRouting;
import com.cryptoswap.compliance.domain.common.model.CryptoAmount;
import com.cryptoswap.compliance.domain.exceptions.RetryableException;
import com.cryptoswap.compliance.domain.exceptions.ScreeningProviderClientException;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.domain.screening.ScreeningProvider;
import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import com.cryptoswap.compliance.test.KafkaTestTopic;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// Drives the listener, the outbox and the dead-letter topic through a real broker, with the vendor replaced by a
// mock so that each failure can be chosen. Each test uses an Exchange and reference of its own.
class DepositScreeningRequestListenerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);
  // Longer than three attempts a second apart, so a request still being retried is not taken for one left alone.
  private static final Duration QUIET = Duration.ofSeconds(4);

  private static final class TransientVendorFailure extends RuntimeException implements RetryableException {

    private static final long serialVersionUID = 1L;
  }

  @MockitoBean
  private ScreeningProvider screeningProvider;

  private final KafkaTemplate<String, String> kafkaTemplate;
  private final KafkaAdmin kafkaAdmin;
  private final EventRouting routing;
  private final ComplianceRecordRepository complianceRecordRepository;
  private final MeterRegistry meterRegistry;

  private KafkaTestTopic results;
  private KafkaTestTopic deadLetters;

  @Autowired
  DepositScreeningRequestListenerIntegrationTest(ObjectMapper objectMapper, KafkaTemplate<String, String> kafkaTemplate,
    KafkaAdmin kafkaAdmin, EventRouting routing, ComplianceRecordRepository complianceRecordRepository,
    MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaTemplate = kafkaTemplate;
    this.kafkaAdmin = kafkaAdmin;
    this.routing = routing;
    this.complianceRecordRepository = complianceRecordRepository;
    this.meterRegistry = meterRegistry;
  }

  @BeforeEach
  void openTopics() {
    results = new KafkaTestTopic(kafkaAdmin.getConfigurationProperties(),
      routing.outputFor(DepositScreeningDecision.class).destination());
    deadLetters = new KafkaTestTopic(kafkaAdmin.getConfigurationProperties(), deadLetterTopic());
  }

  @AfterEach
  void closeTopics() {
    results.close();
    deadLetters.close();
  }

  @Test
  void shouldPublishTheDecisionKeyedByTheExchangeId() {
    // given
    var request = newRequest();
    given(screeningProvider.screenDeposit(request.exchangeId(), transactionOf(request)))
      .willReturn(ScreeningResult.FLAGGED);

    // when
    send(request);

    // then
    var published = results.await(keyOf(request), 1, PATIENCE);
    assertThat(published).singleElement().satisfies(record -> {
      assertThat(record.key()).isEqualTo(request.exchangeId().toString());
      assertThat(decisionOf(record))
        .isEqualTo(new DepositScreeningDecision(request.exchangeId(), request.reference(), Decision.HOLD));
    });
  }

  @Test
  void shouldScreenARedeliveredRequestOnceAndPublishOnce() {
    // given
    var request = newRequest();
    var later = request.toBuilder().reference(request.reference() + ":later").build();
    given(screeningProvider.screenDeposit(request.exchangeId(), transactionOf(request)))
      .willReturn(ScreeningResult.CLEAR);

    // when
    send(request);
    send(request);
    // Same key, same partition: once the later request's result is out, both deliveries above were processed.
    send(later);

    // then
    results.await(record -> decisionOf(record).reference().equals(later.reference()), 1, PATIENCE);
    assertThat(results.readFor(referenceOf(request), Duration.ofSeconds(1))).hasSize(1);
    then(screeningProvider).should(times(2)).screenDeposit(request.exchangeId(), transactionOf(request));
    assertThat(complianceRecordRepository.findDepositsByExchangeId(request.exchangeId())).hasSize(2);
  }

  @Test
  void shouldNotScreenAgainARequestAnsweredWhileTheVendorWasUnavailable() {
    // given
    var request = newRequest();
    given(screeningProvider.screenDeposit(request.exchangeId(), transactionOf(request)))
      .willReturn(ScreeningResult.UNAVAILABLE);
    send(request);
    results.await(referenceOf(request), 1, PATIENCE);
    given(screeningProvider.screenDeposit(request.exchangeId(), transactionOf(request)))
      .willReturn(ScreeningResult.CLEAR);
    var later = request.toBuilder().reference(request.reference() + ":later").build();

    // when
    send(request);
    send(later);

    // then
    results.await(referenceOf(later), 1, PATIENCE);
    assertThat(results.readFor(referenceOf(request), Duration.ofSeconds(1)))
      .extracting(record -> decisionOf(record).decision())
      .containsExactly(Decision.HOLD);
  }

  @Test
  void shouldRetryARetryableFailureAndPublishOnceItClears() {
    // given
    var request = newRequest();
    given(screeningProvider.screenDeposit(request.exchangeId(), transactionOf(request)))
      .willThrow(new TransientVendorFailure())
      .willReturn(ScreeningResult.CLEAR);

    // when
    send(request);

    // then
    var published = results.await(keyOf(request), 1, PATIENCE);
    assertThat(published).extracting(record -> decisionOf(record).decision()).containsExactly(Decision.PROCEED);
    assertThat(deadLetters.readFor(keyOf(request), Duration.ofSeconds(1))).isEmpty();
    then(screeningProvider).should(times(2)).screenDeposit(request.exchangeId(), transactionOf(request));
  }

  @Test
  void shouldDeadLetterARetryableFailureAfterThreeAttempts() {
    // given
    var request = newRequest();
    given(screeningProvider.screenDeposit(request.exchangeId(), transactionOf(request)))
      .willThrow(new TransientVendorFailure());
    var before = deadLettered();

    // when
    send(request);

    // then
    assertThat(deadLetters.await(keyOf(request), 1, PATIENCE)).hasSize(1);
    then(screeningProvider).should(times(3)).screenDeposit(request.exchangeId(), transactionOf(request));
    assertThat(results.readFor(keyOf(request), Duration.ofSeconds(1))).isEmpty();
    await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> assertThat(deadLettered()).isEqualTo(before + 1));
  }

  @Test
  void shouldDeadLetterAVendorRefusalAtOnceAndRecordNothing() {
    // given
    var request = newRequest();
    given(screeningProvider.screenDeposit(request.exchangeId(), transactionOf(request)))
      .willThrow(ScreeningProviderClientException.refused(401, new IllegalStateException("401 Unauthorized")));

    // when
    send(request);

    // then
    assertThat(deadLetters.await(keyOf(request), 1, PATIENCE)).hasSize(1);
    assertThat(deadLetters.readFor(keyOf(request), QUIET)).hasSize(1);
    then(screeningProvider).should(times(1)).screenDeposit(request.exchangeId(), transactionOf(request));
    assertThat(complianceRecordRepository.findDepositsByExchangeId(request.exchangeId())).isEmpty();
    assertThat(results.readFor(keyOf(request), Duration.ofSeconds(1))).isEmpty();
  }

  @Test
  void shouldDeadLetterAReferenceReusedForAnotherDeposit() {
    // given
    var request = newRequest();
    var reused = request.toBuilder().transactionHash("0x" + "b".repeat(64)).build();
    given(screeningProvider.screenDeposit(request.exchangeId(), transactionOf(request)))
      .willReturn(ScreeningResult.CLEAR);
    send(request);
    results.await(keyOf(request), 1, PATIENCE);

    // when
    send(reused);

    // then
    assertThat(deadLetters.await(keyOf(request), 1, PATIENCE)).hasSize(1);
    then(screeningProvider).should(times(0)).screenDeposit(reused.exchangeId(), transactionOf(reused));
    assertThat(results.readFor(keyOf(request), Duration.ofSeconds(1))).hasSize(1);
  }

  @Test
  void shouldDeadLetterAnInvalidRequestWithoutCallingTheVendor() {
    // given
    var request = newRequest().toBuilder().transactionHash(" ").build();

    // when
    send(request);

    // then
    assertThat(deadLetters.await(keyOf(request), 1, PATIENCE)).hasSize(1);
    assertThat(deadLetters.readFor(keyOf(request), QUIET)).hasSize(1);
    then(screeningProvider).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterAnAmountWithMoreDecimalsThanItsAsset() {
    // given
    var request = newRequest().toBuilder().amount(new BigDecimal("1.0000001")).build();

    // when
    send(request);

    // then
    assertThat(deadLetters.await(keyOf(request), 1, PATIENCE)).hasSize(1);
    then(screeningProvider).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterAnUnreadableRecordUnchangedAndCountIt() {
    // given
    var key = UUID.randomUUID().toString();
    var before = deadLettered();

    // when
    kafkaTemplate.send(requestTopic(), key, "not json").join();

    // then
    var deadLettered = deadLetters.await(record -> key.equals(record.key()), 1, PATIENCE);
    assertThat(deadLettered).singleElement().extracting(ConsumerRecord::value).isEqualTo("not json");
    assertThat(deadLetters.readFor(record -> key.equals(record.key()), QUIET)).hasSize(1);
    await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> assertThat(deadLettered()).isEqualTo(before + 1));
    then(screeningProvider).shouldHaveNoInteractions();
  }

  private DepositScreeningRequest newRequest() {
    var exchangeId = UUID.randomUUID();
    return depositScreeningRequestBuilder().exchangeId(exchangeId).reference(exchangeId + ":DEPOSIT_SCREENING")
      .build();
  }

  // The deposit the vendor is asked to screen for a request: the contract's Asset is the domain's of the same name.
  private static DepositTransaction transactionOf(DepositScreeningRequest request) {
    return new DepositTransaction(request.depositAddress(), request.transactionHash(),
      new CryptoAmount(request.amount(),
        com.cryptoswap.compliance.domain.common.model.Asset.valueOf(request.asset().name())));
  }

  private void send(DepositScreeningRequest request) {
    kafkaTemplate.send(requestTopic(), request.exchangeId().toString(), objectMapper.writeValueAsString(request))
      .join();
  }

  private String requestTopic() {
    return routing.inputFor("deposit-screening-request");
  }

  private String deadLetterTopic() {
    return requestTopic() + EventRouting.DEAD_LETTER_SUFFIX;
  }

  private double deadLettered() {
    var counter = meterRegistry.find(DeadLetterAlertingRecoverer.METRIC).tag("queue", deadLetterTopic()).counter();
    return counter == null ? 0 : counter.count();
  }

  private DepositScreeningDecision decisionOf(ConsumerRecord<String, String> record) {
    return objectMapper.readValue(record.value(), DepositScreeningDecision.class);
  }

  private static Predicate<ConsumerRecord<String, String>> keyOf(DepositScreeningRequest request) {
    return record -> request.exchangeId().toString().equals(record.key());
  }

  private Predicate<ConsumerRecord<String, String>> referenceOf(DepositScreeningRequest request) {
    return record -> decisionOf(record).reference().equals(request.reference());
  }
}
