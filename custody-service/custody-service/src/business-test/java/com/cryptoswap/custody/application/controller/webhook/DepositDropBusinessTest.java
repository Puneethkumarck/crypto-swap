package com.cryptoswap.custody.application.controller.webhook;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.CONFIRMED;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_ADDRESS_CALL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.UNCONFIRMED;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ethDeposit;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.sign;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.transferNotification;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.BusinessTest;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.test.KafkaTopicReader;
import com.cryptoswap.custody.test.stubs.bitgo.GetTransferCall;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

// BitGo's signed webhooks, over real HTTP, for a deposit BitGo later reports removed, failed or
// replaced, to the deposit-dropped notifications on Kafka (#76), with BitGo as a WireMock stub.
class DepositDropBusinessTest extends BusinessTest {

  private static final Duration WAIT = Duration.ofSeconds(20);
  // Long enough for the outbox to have sent anything a test must show was not sent.
  private static final Duration QUIET = Duration.ofSeconds(5);
  private static final GetTransferCall ETH_CALL = new GetTransferCall(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID);
  private static final String WEBHOOK = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_TRANSFER_ID,
    SOME_TX_HASH, CONFIRMED);
  private static final String REMOVED = "removed";

  private final JdbcTemplate jdbcTemplate;
  private final KafkaConnectionDetails kafka;
  private final String depositTopic;
  private final String droppedTopic;
  private KafkaTopicReader deposits;
  private KafkaTopicReader drops;

  @Autowired
  DepositDropBusinessTest(@LocalServerPort int port, ApplicationContext context, ObjectMapper objectMapper,
    JdbcTemplate jdbcTemplate, KafkaConnectionDetails kafka,
    @Value("${application.event-routing.outbound.DepositNotification.destination}") String depositTopic,
    @Value("${application.event-routing.outbound.DepositDroppedNotification.destination}") String droppedTopic) {
    super(port, context, objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.kafka = kafka;
    this.depositTopic = depositTopic;
    this.droppedTopic = droppedTopic;
  }

  @BeforeEach
  void startEmpty() {
    jdbcTemplate.update("DELETE FROM deposit");
    jdbcTemplate.update("DELETE FROM deposit_address");
    var servers = String.join(",", kafka.getBootstrapServers());
    deposits = new KafkaTopicReader(servers, depositTopic);
    drops = new KafkaTopicReader(servers, droppedTopic);
  }

  @AfterEach
  void closeReaders() {
    deposits.close();
    drops.close();
  }

  @Test
  void shouldPublishTheDropOfANotifiedDepositOnceWhenItsWebhookIsReplayed() throws Exception {
    // given
    var exchangeId = exchangeHolding();
    bitGo.stubGetTransferReports(ETH_CALL, List.of(ethDeposit(SOME_ETH_ADDRESS, 0, UNCONFIRMED),
      ethDeposit(SOME_ETH_ADDRESS, 0, REMOVED)));

    // when
    var answers = List.of(deliver(), deliver(), deliver());

    // then
    assertThat(answers).containsExactly(200, 200, 200);
    assertThat(deposits.read(1, WAIT)).singleElement().extracting(ConsumerRecord::key)
      .isEqualTo(exchangeId.toString());
    var records = drops.read(1, WAIT);
    assertThat(records).singleElement().extracting(ConsumerRecord::key).isEqualTo(exchangeId.toString());
    assertThat(droppedIn(records)).usingRecursiveFieldByFieldElementComparatorIgnoringFields("droppedAt")
      .containsExactly(new DepositDroppedNotification(exchangeId, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH,
        AssetCode.ETH, new BigDecimal("0.5"), null));
    assertThat(drops.readFor(QUIET)).isEmpty();
  }

  @Test
  void shouldPublishTheDropOnceWhenItsWebhookIsDeliveredTwiceAtOnce() throws Exception {
    // given
    exchangeHolding();
    bitGo.stubGetTransfer(ETH_CALL, ethDeposit(SOME_ETH_ADDRESS, 1, UNCONFIRMED));
    deliver();
    bitGo.stubGetTransferAfter(ETH_CALL, ethDeposit(SOME_ETH_ADDRESS, 1, REMOVED), Duration.ofMillis(300));
    var start = new CountDownLatch(1);

    // when
    List<Integer> answers;
    try (var executor = Executors.newFixedThreadPool(2)) {
      var first = CompletableFuture.supplyAsync(() -> deliverWhen(start), executor);
      var second = CompletableFuture.supplyAsync(() -> deliverWhen(start), executor);
      start.countDown();
      answers = List.of(first.join(), second.join());
    }

    // then
    assertThat(answers).containsExactly(200, 200);
    assertThat(drops.readFor(QUIET)).hasSize(1);
  }

  @Test
  void shouldPublishNothingForATransferDroppedBeforeItWasEverNotified() throws Exception {
    // given
    exchangeHolding();
    bitGo.stubGetTransfer(ETH_CALL, ethDeposit(SOME_ETH_ADDRESS, 0, "failed"));

    // when
    var answer = deliver();

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(drops.readFor(QUIET)).isEmpty();
  }

  @Test
  void shouldPublishNoDepositWhenADroppedTransferIsReportedLiveAgain() throws Exception {
    // given
    exchangeHolding();
    bitGo.stubGetTransferReports(ETH_CALL, List.of(ethDeposit(SOME_ETH_ADDRESS, 0, UNCONFIRMED),
      ethDeposit(SOME_ETH_ADDRESS, 0, "replaced"), ethDeposit(SOME_ETH_ADDRESS, 12, CONFIRMED)));
    deliver();
    deliver();
    deposits.read(1, WAIT);

    // when
    var answer = deliver();

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(deposits.readFor(QUIET)).isEmpty();
    assertThat(jdbcTemplate.queryForObject("SELECT status FROM deposit", String.class)).isEqualTo("DROPPED");
  }

  private UUID exchangeHolding() {
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS);
    var exchangeId = UUID.randomUUID();
    custodyService.assignDepositAddress(exchangeId, new AssignDepositAddressRequest(AssetCode.ETH));
    return exchangeId;
  }

  private List<DepositDroppedNotification> droppedIn(List<ConsumerRecord<String, String>> records) {
    return records.stream()
      .map(record -> objectMapper.readValue(record.value(), DepositDroppedNotification.class))
      .toList();
  }

  private int deliverWhen(CountDownLatch start) {
    try {
      start.await();
      return deliver();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private int deliver() throws Exception {
    return deliverWebhook(WEBHOOK, sign(WEBHOOK));
  }
}
