package com.cryptoswap.compliance.application.stream;

import static com.cryptoswap.compliance.api.model.AddressScreeningFixtures.addressScreeningRequestBuilder;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.cryptoswap.compliance.BusinessTest;
import com.cryptoswap.compliance.api.model.AddressScreeningDecision;
import com.cryptoswap.compliance.api.model.AddressScreeningRequest;
import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.ScreeningResult;
import com.cryptoswap.compliance.application.config.EventRouting;
import com.cryptoswap.compliance.test.KafkaTestProducer;
import com.cryptoswap.compliance.test.KafkaTestTopic;
import com.cryptoswap.compliance.test.TestcontainersConfiguration;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;

class AddressScreeningBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final String kafkaBrokers;
  private final EventRouting routing;

  private KafkaTestTopic results;
  private KafkaTestProducer producer;

  @Autowired
  AddressScreeningBusinessTest(@LocalServerPort int port, Environment environment, EventRouting routing) {
    super(port);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.routing = routing;
  }

  @BeforeEach
  void openTopics() {
    producer = new KafkaTestProducer(kafkaBrokers);
    results = new KafkaTestTopic(kafkaBrokers, routing.outputFor(AddressScreeningDecision.class).destination());
  }

  @AfterEach
  void closeTopics() {
    results.close();
    producer.close();
  }

  @ParameterizedTest
  @CsvSource({"false, LOW, PROCEED, CLEAR", "true, LOW, REFUSE, FLAGGED", "false, HIGH, REFUSE, FLAGGED"})
  void shouldPublishTheDecisionOnAScreenedAddressAndKeepIt(boolean sanctioned, String severity, Decision decision,
    ScreeningResult result) {
    // given
    var request = newRequest();
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH"),
      WalletScreeningAnswer.screened(sanctioned, severity));

    // when
    send(request);

    // then
    assertThat(decisionsFor(request)).containsExactly(
      new AddressScreeningDecision(request.exchangeId(), request.reference(), decision));
    assertThat(client.getComplianceRecord(request.exchangeId()).recipientAddressScreenings())
      .extracting(ComplianceRecordResponse.RecipientAddressScreening::asset,
        ComplianceRecordResponse.RecipientAddressScreening::result,
        ComplianceRecordResponse.RecipientAddressScreening::decision)
      .containsExactly(tuple(Asset.USDT, result, decision));
  }

  private static AddressScreeningRequest newRequest() {
    var exchangeId = UUID.randomUUID();
    return addressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":REFUND_SCREENING_TRIGGERED:1").build();
  }

  private void send(AddressScreeningRequest request) {
    producer.send(routing.inputFor("address-screening-request"), request.exchangeId().toString(),
      JSON.writeValueAsString(request));
  }

  private List<AddressScreeningDecision> decisionsFor(AddressScreeningRequest request) {
    return results.await(record -> request.exchangeId().toString().equals(record.key()), 1, PATIENCE).stream()
      .map(AddressScreeningBusinessTest::decisionOf)
      .toList();
  }

  private static AddressScreeningDecision decisionOf(ConsumerRecord<String, String> record) {
    return JSON.readValue(record.value(), AddressScreeningDecision.class);
  }
}
