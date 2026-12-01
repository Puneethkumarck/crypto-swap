package com.cryptoswap.custody.application.stream;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_ADDRESS_CALL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.BusinessTest;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.test.KafkaTopicReader;
import com.cryptoswap.custody.test.KafkaTopicWriter;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

// Release requests published to Kafka as exchange-service would; the pool is read through the
// client. A release publishes nothing.
class DepositAddressReleaseBusinessTest extends BusinessTest {

  private static final Duration WAIT = Duration.ofSeconds(30);
  private static final Duration QUIET = Duration.ofSeconds(4);
  private static final AssignDepositAddressRequest ETH = new AssignDepositAddressRequest(AssetCode.ETH);

  private final JdbcTemplate jdbcTemplate;
  private final MeterRegistry meterRegistry;
  private final KafkaTopicWriter requests;
  private final String bootstrapServers;
  private KafkaTopicReader deadLetters;

  @Autowired
  DepositAddressReleaseBusinessTest(@LocalServerPort int port, ApplicationContext context, ObjectMapper objectMapper,
    JdbcTemplate jdbcTemplate, KafkaConnectionDetails kafka, MeterRegistry meterRegistry) {
    super(port, context, objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.meterRegistry = meterRegistry;
    this.bootstrapServers = String.join(",", kafka.getBootstrapServers());
    this.requests = new KafkaTopicWriter(bootstrapServers, objectMapper);
  }

  @BeforeEach
  void emptyThePools() {
    jdbcTemplate.update("DELETE FROM deposit_address");
    deadLetters = new KafkaTopicReader(bootstrapServers,
      CustodyTopics.DEPOSIT_ADDRESS_RELEASES + CustodyTopics.DEAD_LETTER_SUFFIX);
  }

  @AfterEach
  void closeReader() {
    deadLetters.close();
  }

  @Test
  void shouldReturnAReleasedAddressToThePool() {
    // given
    bitGo.stubCreateAddresses(ETH_ADDRESS_CALL, List.of(SOME_ETH_ADDRESS, OTHER_ETH_ADDRESS));
    var first = UUID.randomUUID();
    custodyService.assignDepositAddress(first, ETH);

    // when
    release(first);

    // then
    awaitPool(new DepositAddressPoolResponse(AssetCode.ETH, 3, 3));
  }

  @Test
  void shouldAssignAReleasedAddressToTheNextExchangeWithoutAskingTheVendor() {
    // given
    bitGo.stubCreateAddresses(ETH_ADDRESS_CALL, List.of(SOME_ETH_ADDRESS, OTHER_ETH_ADDRESS));
    var first = UUID.randomUUID();
    custodyService.assignDepositAddress(first, ETH);
    release(first);
    awaitPool(new DepositAddressPoolResponse(AssetCode.ETH, 3, 3));
    var next = UUID.randomUUID();

    // when
    var assigned = custodyService.assignDepositAddress(next, ETH);

    // then
    assertThat(assigned).isEqualTo(new DepositAddressResponse(next, AssetCode.ETH, SOME_ETH_ADDRESS));
    assertThat(bitGo.createAddressRequests(ETH_ADDRESS_CALL)).isEqualTo(1);
  }

  @Test
  void shouldChangeNothingWhenTheSameReleaseIsDeliveredTwice() {
    // given
    bitGo.stubCreateAddresses(ETH_ADDRESS_CALL, List.of(SOME_ETH_ADDRESS, OTHER_ETH_ADDRESS));
    var first = UUID.randomUUID();
    custodyService.assignDepositAddress(first, ETH);
    release(first);
    awaitPool(new DepositAddressPoolResponse(AssetCode.ETH, 3, 3));

    // when
    release(first);

    // then
    awaitPoolStays(new DepositAddressPoolResponse(AssetCode.ETH, 3, 3));
    assertThat(deadLetters.readFor(QUIET)).isEmpty();
  }

  @Test
  void shouldChangeNothingWhenAReleaseIsRedeliveredAfterTheAddressWasAssignedAgain() {
    // given
    bitGo.stubCreateAddresses(ETH_ADDRESS_CALL, List.of(SOME_ETH_ADDRESS, OTHER_ETH_ADDRESS));
    var first = UUID.randomUUID();
    custodyService.assignDepositAddress(first, ETH);
    release(first);
    awaitPool(new DepositAddressPoolResponse(AssetCode.ETH, 3, 3));
    var next = UUID.randomUUID();
    custodyService.assignDepositAddress(next, ETH);

    // when
    release(first);

    // then
    awaitPoolStays(new DepositAddressPoolResponse(AssetCode.ETH, 3, 2));
    assertThat(jdbcTemplate.queryForObject("SELECT exchange_id FROM deposit_address WHERE address = ?",
      String.class, SOME_ETH_ADDRESS)).isEqualTo(next.toString());
    assertThat(deadLetters.readFor(QUIET)).isEmpty();
  }

  @Test
  void shouldDeadLetterAReleaseWithoutAnExchange() {
    // given
    var key = UUID.randomUUID().toString();

    // when
    requests.sendRaw(CustodyTopics.DEPOSIT_ADDRESS_RELEASES, key, "{}");

    // then
    assertThat(deadLetters.read(1, WAIT)).anyMatch(record -> key.equals(record.key()));
    await().atMost(WAIT).untilAsserted(() -> assertThat(meterRegistry.find(DeadLetterConsumer.METRIC)
      .tag("queue", CustodyTopics.DEPOSIT_ADDRESS_RELEASES).counter()).isNotNull()
      .extracting(Counter::count).isEqualTo(1.0));
  }

  private void release(UUID exchangeId) {
    requests.send(CustodyTopics.DEPOSIT_ADDRESS_RELEASES, exchangeId.toString(),
      new ReleaseDepositAddressCommand(exchangeId));
  }

  // The pool as expected for as long as a redelivered release takes to be processed.
  private void awaitPoolStays(DepositAddressPoolResponse expected) {
    await().during(QUIET).atMost(WAIT).untilAsserted(() -> assertThat(custodyService.depositAddressPool(
      AssetCode.ETH)).isEqualTo(expected));
  }

  private void awaitPool(DepositAddressPoolResponse expected) {
    await().atMost(WAIT).untilAsserted(() -> assertThat(custodyService.depositAddressPool(AssetCode.ETH))
      .isEqualTo(expected));
  }
}
