package com.cryptoswap.compliance.application.stream;

import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.compliance.api.model.DepositScreeningFixtures.depositScreeningRequestBuilder;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.recipientAddressScreeningRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.cryptoswap.compliance.BusinessTest;
import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningResult;
import com.cryptoswap.compliance.application.config.EventRouting;
import com.cryptoswap.compliance.test.KafkaTestProducer;
import com.cryptoswap.compliance.test.KafkaTestTopic;
import com.cryptoswap.compliance.test.TestcontainersConfiguration;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.ProviderResult;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.TransactionScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.TransactionScreeningRequest;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;

// exchange-service's side of a deposit screening: it publishes a request, reads the decision from the result topic,
// and the Ops Console reads the compliance record through compliance-service-client. Didit is a WireMock stub.
class DepositScreeningBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final String kafkaBrokers;
  private final EventRouting routing;

  private KafkaTestTopic results;
  private KafkaTestProducer producer;

  @Autowired
  DepositScreeningBusinessTest(@LocalServerPort int port, Environment environment, EventRouting routing) {
    super(port);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.routing = routing;
  }

  @BeforeEach
  void openTopics() {
    producer = new KafkaTestProducer(kafkaBrokers);
    results = new KafkaTestTopic(kafkaBrokers,
      routing.outputFor(DepositScreeningDecision.class).destination());
  }

  @AfterEach
  void closeTopics() {
    results.close();
    producer.close();
  }

  @ParameterizedTest
  @CsvSource({
    "APPROVED, LOW, PROCEED, CLEAR",
    "APPROVED, HIGH, HOLD, FLAGGED",
    "DECLINED, MEDIUM, HOLD, FLAGGED"})
  void shouldDecideOnAScreenedDeposit(String status, String severity, Decision decision, ScreeningResult result) {
    // given
    var request = newRequest();
    diditStubs.stubTransactionScreening(diditRequestOf(request), TransactionScreeningAnswer.screened(status,
      severity));

    // when
    send(request);

    // then
    assertThat(decisionsFor(request, 1)).containsExactly(
      new DepositScreeningDecision(request.exchangeId(), request.reference(), decision));
    assertThat(client.getComplianceRecord(request.exchangeId()).depositScreenings())
      .extracting(ComplianceRecordResponse.DepositScreening::result).containsExactly(result);
  }

  // Didit has not finished screening the transaction: the deposit is held, never let through.
  @Test
  void shouldHoldADepositWhoseScreeningDiditHasNotFinished() {
    // given
    var request = newRequest();
    diditStubs.stubTransactionScreening(diditRequestOf(request), TransactionScreeningAnswer.answer("IN_REVIEW",
      List.of(ProviderResult.transactionScreening("PENDING", null))));

    // when
    send(request);

    // then
    assertThat(decisionsFor(request, 1)).extracting(DepositScreeningDecision::decision).containsExactly(Decision.HOLD);
  }

  @Test
  void shouldScreenARedeliveredRequestOnce() {
    // given
    var request = newRequest();
    var later = request.toBuilder().reference(request.reference() + ":later").build();
    diditStubs.stubTransactionScreening(diditRequestOf(request), TransactionScreeningAnswer.screened("APPROVED",
      "LOW"));

    // when
    send(request);
    send(request);
    send(later);

    // then
    results.await(record -> decisionOf(record).reference().equals(later.reference()), 1, PATIENCE);
    assertThat(results.readFor(record -> decisionOf(record).reference().equals(request.reference()),
      Duration.ofSeconds(1))).hasSize(1);
    diditStubs.verifyTransactionScreeningCalls(2, diditRequestOf(request));
  }

  // ADR-0019: Didit refusing our API key is no screening result; the request is dead-lettered, which alerts.
  @Test
  void shouldDeadLetterARequestDiditRefusesAndRecordNothing() {
    // given
    var request = newRequest();
    diditStubs.stubTransactionScreening(diditRequestOf(request), HttpStatus.UNAUTHORIZED);

    try (var deadLetters = new KafkaTestTopic(kafkaBrokers,
      routing.inputFor("deposit-screening-request") + EventRouting.DEAD_LETTER_SUFFIX)) {

      // when
      send(request);

      // then
      assertThat(deadLetters.await(record -> request.exchangeId().toString().equals(record.key()), 1, PATIENCE))
        .hasSize(1);
      diditStubs.verifyTransactionScreeningCalls(1, diditRequestOf(request));
      assertThat(client.getComplianceRecord(request.exchangeId()).depositScreenings()).isEmpty();
      assertThat(results.readFor(record -> request.exchangeId().toString().equals(record.key()),
        Duration.ofSeconds(1))).isEmpty();
    }
  }

  @Test
  void shouldReturnTheWholeComplianceRecordOfAnExchange() {
    // given
    var request = newRequest();
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH"),
      WalletScreeningAnswer.screened(false, "LOW"));
    diditStubs.stubTransactionScreening(diditRequestOf(request), TransactionScreeningAnswer.screened("APPROVED",
      "HIGH"));
    client.screenRecipientAddress(recipientAddressScreeningRequestBuilder().exchangeId(request.exchangeId()).build());
    send(request);
    decisionsFor(request, 1);

    // when
    var actual = client.getComplianceRecord(request.exchangeId());

    // then
    assertThat(actual.recipientAddressScreenings())
      .extracting(ComplianceRecordResponse.RecipientAddressScreening::asset,
        ComplianceRecordResponse.RecipientAddressScreening::result,
        ComplianceRecordResponse.RecipientAddressScreening::decision)
      .containsExactly(tuple(Asset.USDT, ScreeningResult.CLEAR, Decision.PROCEED));
    assertThat(actual.depositScreenings())
      .extracting(ComplianceRecordResponse.DepositScreening::reference,
        ComplianceRecordResponse.DepositScreening::transactionHash,
        ComplianceRecordResponse.DepositScreening::result,
        ComplianceRecordResponse.DepositScreening::decision)
      .containsExactly(tuple(request.reference(), SOME_TRANSACTION_HASH,
        ScreeningResult.FLAGGED, Decision.HOLD));
  }

  private static DepositScreeningRequest newRequest() {
    var exchangeId = UUID.randomUUID();
    return depositScreeningRequestBuilder().exchangeId(exchangeId).reference(exchangeId + ":DEPOSIT_SCREENING")
      .build();
  }

  private static TransactionScreeningRequest diditRequestOf(DepositScreeningRequest request) {
    return new TransactionScreeningRequest(request.exchangeId().toString(), SOME_DEPOSIT_ADDRESS,
      request.transactionHash(), request.amount().toPlainString(), request.asset().name(), "ETH");
  }

  private void send(DepositScreeningRequest request) {
    producer.send(routing.inputFor("deposit-screening-request"), request.exchangeId().toString(),
      JSON.writeValueAsString(request));
  }

  private List<DepositScreeningDecision> decisionsFor(DepositScreeningRequest request, int count) {
    return results.await(record -> request.exchangeId().toString().equals(record.key()), count, PATIENCE).stream()
      .map(DepositScreeningBusinessTest::decisionOf)
      .toList();
  }

  private static DepositScreeningDecision decisionOf(ConsumerRecord<String, String> record) {
    return JSON.readValue(record.value(), DepositScreeningDecision.class);
  }
}
