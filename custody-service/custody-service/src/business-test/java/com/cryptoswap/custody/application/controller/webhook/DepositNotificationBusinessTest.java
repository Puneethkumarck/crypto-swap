package com.cryptoswap.custody.application.controller.webhook;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.OTHER_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.CONFIRMED;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_ADDRESS_CALL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_HOLDING;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.RECEIVE;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.UNCONFIRMED;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.USDC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.entry;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ethDeposit;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.transfer;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.sign;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.transferNotification;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.BusinessTest;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.test.KafkaTopicReader;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import com.cryptoswap.custody.test.stubs.bitgo.GetTransferCall;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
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
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

// The custody vendor's signed webhook, over real HTTP, to the deposit notifications on Kafka,
// with BitGo as a WireMock stub (ADR-0012, ADR-0014).
class DepositNotificationBusinessTest extends BusinessTest {

  private static final Duration WAIT = Duration.ofSeconds(20);
  // Long enough for the outbox to have sent anything a test must show was not sent.
  private static final Duration QUIET = Duration.ofSeconds(3);
  private static final GetTransferCall ETH_CALL = new GetTransferCall(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID);
  private static final String WEBHOOK = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_TRANSFER_ID,
    SOME_TX_HASH, CONFIRMED);

  private final JdbcTemplate jdbcTemplate;
  private final KafkaConnectionDetails kafka;
  private final String topic;
  private KafkaTopicReader topicReader;

  @Autowired
  DepositNotificationBusinessTest(@LocalServerPort int port, ApplicationContext context, ObjectMapper objectMapper,
    JdbcTemplate jdbcTemplate, KafkaConnectionDetails kafka,
    @Value("${application.event-routing.outbound.DepositNotification.destination}") String topic) {
    super(port, context, objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.kafka = kafka;
    this.topic = topic;
  }

  @BeforeEach
  void startEmpty() {
    jdbcTemplate.update("DELETE FROM deposit");
    jdbcTemplate.update("DELETE FROM deposit_address");
    topicReader = new KafkaTopicReader(String.join(",", kafka.getBootstrapServers()), topic);
  }

  @AfterEach
  void closeReader() {
    topicReader.close();
  }

  @Test
  void shouldPublishADepositWhenFirstSeenAndAgainAsItGainsConfirmations() throws Exception {
    // given
    var exchangeId = exchangeHolding(SOME_ETH_ADDRESS, AssetCode.ETH);
    // BitGo reports the address in lower case; the pool spells it as it was issued.
    var reported = SOME_ETH_ADDRESS.toLowerCase(Locale.ROOT);
    bitGo.stubGetTransferReports(ETH_CALL, List.of(ethDeposit(reported, 0, UNCONFIRMED),
      ethDeposit(reported, 3, CONFIRMED)));

    // when
    var answers = List.of(deliver(WEBHOOK, sign(WEBHOOK)), deliver(WEBHOOK, sign(WEBHOOK)));

    // then
    assertThat(answers).containsExactly(200, 200);
    var records = topicReader.read(2, WAIT);
    assertThat(records).extracting(ConsumerRecord::key).containsExactly(exchangeId.toString(),
      exchangeId.toString());
    var firstSeenAt = notificationsIn(records).getFirst().firstSeenAt();
    assertThat(notificationsIn(records)).containsExactly(
      new DepositNotification(exchangeId, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 0, AssetCode.ETH,
        new BigDecimal("0.5"), firstSeenAt),
      new DepositNotification(exchangeId, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 3, AssetCode.ETH,
        new BigDecimal("0.5"), firstSeenAt));
  }

  @Test
  void shouldPublishNothingNewForAReplayedWebhook() throws Exception {
    // given
    var exchangeId = exchangeHolding(SOME_ETH_ADDRESS, AssetCode.ETH);
    bitGo.stubGetTransfer(ETH_CALL, ethDeposit(SOME_ETH_ADDRESS, 2, CONFIRMED));
    var signature = sign(WEBHOOK);

    // when
    var answers = List.of(deliver(WEBHOOK, signature), deliver(WEBHOOK, signature), deliver(WEBHOOK, signature));

    // then
    assertThat(answers).containsExactly(200, 200, 200);
    var records = topicReader.readFor(QUIET.plusSeconds(2));
    assertThat(records).singleElement().extracting(ConsumerRecord::key).isEqualTo(exchangeId.toString());
  }

  @Test
  void shouldPublishOnceForTheSameWebhookDeliveredTwiceAtOnce() throws Exception {
    // given
    exchangeHolding(SOME_ETH_ADDRESS, AssetCode.ETH);
    bitGo.stubGetTransferAfter(ETH_CALL, ethDeposit(SOME_ETH_ADDRESS, 1, CONFIRMED), Duration.ofMillis(300));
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
    assertThat(topicReader.readFor(QUIET.plusSeconds(2))).hasSize(1);
  }

  // A move to the holding wallet fires a receive on the holding wallet: it is never a deposit.
  @Test
  void shouldPublishNothingForCoinsReceivedIntoAHoldingWallet() throws Exception {
    // given
    exchangeHolding(SOME_ETH_ADDRESS, AssetCode.ETH);
    var webhook = transferNotification(ETH_HOLDING.walletId(), ETH_COIN, SOME_TRANSFER_ID, SOME_TX_HASH, CONFIRMED);
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_HOLDING.walletId(), SOME_TRANSFER_ID),
      transfer(ETH_COIN, ETH_HOLDING.walletId(), SOME_TRANSFER_ID, SOME_TX_HASH, 3, CONFIRMED, RECEIVE,
        List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "-500000000000000000"),
          entry(ETH_HOLDING.address(), ETH_HOLDING.walletId(), "500000000000000000"))));

    // when
    var answer = deliver(webhook, sign(webhook));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(bitGo.getTransferRequests()).isEqualTo(1);
    assertThat(topicReader.readFor(QUIET)).isEmpty();
    assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM deposit", Integer.class)).isZero();
  }

  @Test
  void shouldRefuseABadSignatureWithoutCallingTheVendorOrPublishing() throws Exception {
    // given
    exchangeHolding(SOME_ETH_ADDRESS, AssetCode.ETH);
    bitGo.stubGetTransfer(ETH_CALL, ethDeposit(SOME_ETH_ADDRESS, 6, CONFIRMED));

    // when
    var forged = deliver(WEBHOOK, sign(WEBHOOK, "a-forger's-secret"));
    var unsigned = deliver(WEBHOOK, null);

    // then
    assertThat(List.of(forged, unsigned)).containsExactly(401, 401);
    assertThat(bitGo.getTransferRequests()).isZero();
    assertThat(topicReader.readFor(QUIET)).isEmpty();
  }

  @Test
  void shouldPublishWhatTheVendorReportsNotWhatTheWebhookSays() throws Exception {
    // given
    var exchangeId = exchangeHolding(SOME_ETH_ADDRESS, AssetCode.ETH);
    var claim = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_TRANSFER_ID, OTHER_TX_HASH, CONFIRMED);
    bitGo.stubGetTransfer(ETH_CALL, transfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 0,
      UNCONFIRMED, RECEIVE, List.of(entry(BitGoStubs.SENDER, null, "-20000000000000000"),
        entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "20000000000000000"))));

    // when
    var answer = deliver(claim, sign(claim));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(notificationsIn(topicReader.read(1, WAIT)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("firstSeenAt")
      .containsExactly(new DepositNotification(exchangeId, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 0,
        AssetCode.ETH, new BigDecimal("0.02"), null));
  }

  @Test
  void shouldPublishADepositToAnAddressNoExchangeHoldsKeyedByTheAddress() throws Exception {
    // given
    bitGo.stubGetTransfer(ETH_CALL, ethDeposit(OTHER_ETH_ADDRESS, 1, CONFIRMED));

    // when
    var answer = deliver(WEBHOOK, sign(WEBHOOK));

    // then
    assertThat(answer).isEqualTo(200);
    var records = topicReader.read(1, WAIT);
    assertThat(records).singleElement().extracting(ConsumerRecord::key).isEqualTo(OTHER_ETH_ADDRESS);
    assertThat(notificationsIn(records))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("firstSeenAt")
      .containsExactly(new DepositNotification(null, OTHER_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 1,
        AssetCode.ETH, new BigDecimal("0.5"), null));
  }

  @Test
  void shouldPublishTheAssetThatArrivedEvenWhenTheExchangeExpectsAnother() throws Exception {
    // given
    var exchangeId = exchangeHolding(SOME_ETH_ADDRESS, AssetCode.USDT_ERC20);
    var webhook = transferNotification(ETH_WALLET_ID, USDC_COIN, SOME_TRANSFER_ID, SOME_TX_HASH, CONFIRMED);
    bitGo.stubGetTransfer(new GetTransferCall(USDC_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID),
      transfer(USDC_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 1, CONFIRMED, RECEIVE,
        List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "99500000"))));

    // when
    var answer = deliver(webhook, sign(webhook));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(notificationsIn(topicReader.read(1, WAIT)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("firstSeenAt")
      .containsExactly(new DepositNotification(exchangeId, SOME_ETH_ADDRESS, SOME_TRANSFER_ID, SOME_TX_HASH, 1,
        AssetCode.USDC_ERC20, new BigDecimal("99.5"), null));
  }

  @Test
  void shouldAnswerUnavailableAndPublishOnceTheVendorIsBack() throws Exception {
    // given
    var exchangeId = exchangeHolding(SOME_ETH_ADDRESS, AssetCode.ETH);
    bitGo.stubGetTransfer(ETH_CALL, HttpStatus.SERVICE_UNAVAILABLE);

    // when
    var whileDown = deliver(WEBHOOK, sign(WEBHOOK));
    var nothingYet = topicReader.readFor(QUIET);
    bitGo.stubGetTransfer(ETH_CALL, ethDeposit(SOME_ETH_ADDRESS, 1, CONFIRMED));
    var redelivered = deliver(WEBHOOK, sign(WEBHOOK));

    // then
    assertThat(List.of(whileDown, redelivered)).containsExactly(503, 200);
    assertThat(nothingYet).isEmpty();
    assertThat(topicReader.read(1, WAIT)).singleElement().extracting(ConsumerRecord::key)
      .isEqualTo(exchangeId.toString());
  }

  // ADR-0019: a transfer read BitGo answered with a body that cannot be read is unavailable, so BitGo delivers the
  // webhook again, and the redelivery publishes the deposit once.
  @Test
  void shouldAnswerUnavailableForAnUnreadableTransferAndPublishOnceOnRedelivery() throws Exception {
    // given
    var exchangeId = exchangeHolding(SOME_ETH_ADDRESS, AssetCode.ETH);
    bitGo.stubGetTransferAnswering(ETH_CALL, HttpStatus.OK, "not json");
    var whileBroken = deliver(WEBHOOK, sign(WEBHOOK));
    var nothingYet = topicReader.readFor(QUIET);
    bitGo.stubGetTransfer(ETH_CALL, ethDeposit(SOME_ETH_ADDRESS, 1, CONFIRMED));

    // when
    var redelivered = deliver(WEBHOOK, sign(WEBHOOK));

    // then
    assertThat(List.of(whileBroken, redelivered)).containsExactly(503, 200);
    assertThat(nothingYet).isEmpty();
    assertThat(topicReader.read(1, WAIT)).singleElement().extracting(ConsumerRecord::key)
      .isEqualTo(exchangeId.toString());
    assertThat(topicReader.readFor(QUIET)).isEmpty();
  }

  private UUID exchangeHolding(String address, AssetCode asset) {
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, address);
    var exchangeId = UUID.randomUUID();
    custodyService.assignDepositAddress(exchangeId, new AssignDepositAddressRequest(asset));
    return exchangeId;
  }

  private List<DepositNotification> notificationsIn(List<ConsumerRecord<String, String>> records) {
    return records.stream()
      .map(record -> objectMapper.readValue(record.value(), DepositNotification.class))
      .toList();
  }

  private int deliverWhen(CountDownLatch start) {
    try {
      start.await();
      return deliver(WEBHOOK, sign(WEBHOOK));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private int deliver(String body, String signature) throws Exception {
    return deliverWebhook(body, signature);
  }
}
