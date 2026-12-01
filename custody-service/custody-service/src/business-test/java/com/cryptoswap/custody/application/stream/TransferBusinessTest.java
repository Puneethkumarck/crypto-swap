package com.cryptoswap.custody.application.stream;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SEND_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_VENDOR_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_PASSPHRASE;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_HOLDING;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_PASSPHRASE;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.USDT_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.sent;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.sentTransfer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.BusinessTest;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.custody.domain.deposit.DepositRepository;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoFeeEstimateResponse;
import com.cryptoswap.custody.test.KafkaTopicReader;
import com.cryptoswap.custody.test.KafkaTopicWriter;
import com.cryptoswap.custody.test.stubs.bitgo.SendCoinsCall;
import com.cryptoswap.custody.test.stubs.bitgo.SequenceIdCall;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

// Transfer requests published to Kafka as exchange-service would, with BitGo Express as a WireMock
// stub: the sends BitGo is asked for and the results published (ADR-0004, ADR-0014).
class TransferBusinessTest extends BusinessTest {

  private static final Duration WAIT = Duration.ofSeconds(30);
  // Long enough for the outbox to have sent anything a test must show was not sent.
  private static final Duration QUIET = Duration.ofSeconds(4);
  private static final String VENUE_AMOUNT_WEI = "500000000000000000";

  private final JdbcTemplate jdbcTemplate;
  private final DepositRepository deposits;
  private final MeterRegistry meterRegistry;
  private final KafkaTopicWriter requests;
  private final String bootstrapServers;
  private KafkaTopicReader results;
  private KafkaTopicReader deadLetterRecords;

  @Autowired
  TransferBusinessTest(@LocalServerPort int port, ApplicationContext context, ObjectMapper objectMapper,
    JdbcTemplate jdbcTemplate, KafkaConnectionDetails kafka, DepositRepository deposits,
    MeterRegistry meterRegistry) {
    super(port, context, objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.deposits = deposits;
    this.meterRegistry = meterRegistry;
    this.bootstrapServers = String.join(",", kafka.getBootstrapServers());
    this.requests = new KafkaTopicWriter(bootstrapServers, objectMapper);
  }

  @BeforeEach
  void startEmpty() {
    jdbcTemplate.update("DELETE FROM transfer");
    jdbcTemplate.update("DELETE FROM deposit");
    results = new KafkaTopicReader(bootstrapServers, CustodyTopics.TRANSFER_RESULTS);
    deadLetterRecords = new KafkaTopicReader(bootstrapServers,
      CustodyTopics.TRANSFER_REQUESTS + CustodyTopics.DEAD_LETTER_SUFFIX);
    bitGo.stubVerifyAddress(ETH_COIN, VENUE_ADDRESS, true);
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_BECH32_ADDRESS, true);
  }

  @AfterEach
  void closeReaders() {
    results.close();
    deadLetterRecords.close();
  }

  @Test
  void shouldSweepToTheVenueOnceAndPublishTheCompletedResult() {
    // given
    var command = sweep(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      "420000000000000"));

    // when
    publish(command);

    // then
    var result = theOneResultFor(command);
    assertThat(result).usingRecursiveComparison().ignoringFields("transferId", "settledAt").isEqualTo(
      completed(command, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.00042")));
    assertThat(bitGo.sendCoinsBodies(ETH_COIN, ETH_WALLET_ID)).hasSize(1);
  }

  @Test
  void shouldRefundBitcoinToTheGuest() {
    // given
    var command = requestTransferCommandBuilder().idempotencyReference("refund-" + UUID.randomUUID())
      .purpose(TransferPurpose.REFUND).exchangeId(UUID.randomUUID()).asset(AssetCode.BTC)
      .amount(new BigDecimal("0.01")).destinationAddress(SOME_BTC_BECH32_ADDRESS).build();
    bitGo.stubSendCoins(new SendCoinsCall(BTC_COIN, BTC_WALLET_ID, SOME_BTC_BECH32_ADDRESS, "1000000",
      BTC_PASSPHRASE, null), sent(BTC_COIN, BTC_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "5000"));

    // when
    publish(command);

    // then
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(completed(command, AssetCode.BTC, SOME_BTC_BECH32_ADDRESS, new BigDecimal("0.00005")));
  }

  @Test
  void shouldMoveTokensToTheHoldingWalletAndRefundThemOutOfIt() {
    // given
    var exchangeId = UUID.randomUUID();
    var move = requestTransferCommandBuilder().idempotencyReference("hold-" + exchangeId)
      .purpose(TransferPurpose.MOVE_TO_HOLDING).exchangeId(exchangeId).asset(AssetCode.USDT_ERC20)
      .amount(new BigDecimal("100")).destinationAddress(null).build();
    var refund = requestTransferCommandBuilder().idempotencyReference("unhold-" + exchangeId)
      .purpose(TransferPurpose.REFUND_FROM_HOLDING).exchangeId(exchangeId).asset(AssetCode.USDT_ERC20)
      .amount(new BigDecimal("99")).destinationAddress(VENUE_ADDRESS).build();
    bitGo.stubSendCoins(new SendCoinsCall(USDT_COIN, ETH_WALLET_ID, ETH_HOLDING.address(), "100000000",
      ETH_PASSPHRASE, null), sent(USDT_COIN, ETH_WALLET_ID, "move-transfer", SOME_SEND_HASH, "1500000000000000"));
    bitGo.stubSendCoins(new SendCoinsCall(USDT_COIN, ETH_HOLDING.walletId(), VENUE_ADDRESS, "99000000",
      ETH_HOLDING.walletPassphrase(), null),
      sent(USDT_COIN, ETH_HOLDING.walletId(), "refund-transfer",
        SOME_SEND_HASH, "1500000000000000"));

    // when
    publish(move);
    publish(refund);

    // then
    var records = results.read(2, WAIT);
    assertThat(records).extracting(ConsumerRecord::key).containsExactly(exchangeId.toString(),
      exchangeId.toString());
    assertThat(resultsIn(records)).usingRecursiveFieldByFieldElementComparatorIgnoringFields("transferId",
      "settledAt").containsExactly(
        withVendorTransfer(completed(move, AssetCode.ETH, null, new BigDecimal("0.0015")), "move-transfer"),
        withVendorTransfer(completed(refund, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.0015")),
          "refund-transfer"));
  }

  @Test
  void shouldReturnADepositNoExchangeHeldKeyedByItsDepositAddress() {
    // given
    deposits.save(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 3));
    var command = requestTransferCommandBuilder().idempotencyReference("return-" + UUID.randomUUID())
      .purpose(TransferPurpose.RETURN_DEPOSIT).exchangeId(null).amount(new BigDecimal("0.4"))
      .destinationAddress(VENUE_ADDRESS).depositTransferId(SOME_TRANSFER_ID).depositAddress(SOME_ETH_ADDRESS)
      .build();
    bitGo.stubSendCoins(new SendCoinsCall(ETH_COIN, ETH_WALLET_ID, VENUE_ADDRESS, "400000000000000000",
      ETH_PASSPHRASE, null), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "1"));

    // when
    requests.send(CustodyTopics.TRANSFER_REQUESTS, SOME_ETH_ADDRESS, command);

    // then
    var records = results.read(1, WAIT);
    assertThat(records).extracting(ConsumerRecord::key).containsExactly(SOME_ETH_ADDRESS);
    assertThat(resultsIn(records).getFirst()).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(completed(command, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.000000000000000001")));
  }

  @Test
  void shouldNotReturnADepositTwiceUnderTwoReferences() {
    // given
    deposits.save(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 3));
    var first = requestTransferCommandBuilder().idempotencyReference("return-" + UUID.randomUUID())
      .purpose(TransferPurpose.RETURN_DEPOSIT).exchangeId(null).amount(new BigDecimal("0.4"))
      .destinationAddress(VENUE_ADDRESS).depositTransferId(SOME_TRANSFER_ID).depositAddress(SOME_ETH_ADDRESS)
      .build();
    var second = requestTransferCommandBuilder().idempotencyReference("return-" + UUID.randomUUID())
      .purpose(TransferPurpose.RETURN_DEPOSIT).exchangeId(null).amount(new BigDecimal("0.4"))
      .destinationAddress(VENUE_ADDRESS).depositTransferId(SOME_TRANSFER_ID).depositAddress(SOME_ETH_ADDRESS)
      .build();
    bitGo.stubSendCoins(new SendCoinsCall(ETH_COIN, ETH_WALLET_ID, VENUE_ADDRESS, "400000000000000000",
      ETH_PASSPHRASE, null), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "1"));

    // when
    requests.send(CustodyTopics.TRANSFER_REQUESTS, SOME_ETH_ADDRESS, first);
    requests.send(CustodyTopics.TRANSFER_REQUESTS, SOME_ETH_ADDRESS, second);

    // then
    var outcomes = resultsIn(results.read(2, WAIT)).stream().map(TransferSettledEvent::outcome).toList();
    assertThat(outcomes).containsExactly(TransferOutcome.COMPLETED, TransferOutcome.FAILED);
    assertThat(bitGo.sendCoinsRequests()).isEqualTo(1);
  }

  @Test
  void shouldFailAReturnOfADepositItHasNotRecordedWithoutSending() {
    // given
    var command = requestTransferCommandBuilder().idempotencyReference("return-" + UUID.randomUUID())
      .purpose(TransferPurpose.RETURN_DEPOSIT).exchangeId(null).amount(new BigDecimal("0.4"))
      .destinationAddress(VENUE_ADDRESS).depositTransferId(SOME_TRANSFER_ID).depositAddress(SOME_ETH_ADDRESS)
      .build();

    // when
    requests.send(CustodyTopics.TRANSFER_REQUESTS, SOME_ETH_ADDRESS, command);

    // then
    var result = resultsIn(results.read(1, WAIT)).getFirst();
    assertThat(result).usingRecursiveComparison().ignoringFields("transferId", "settledAt").isEqualTo(
      failed(command, "No deposit %s to %s is recorded".formatted(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)));
    assertThat(bitGo.sendCoinsRequests()).isZero();
  }

  @Test
  void shouldSendARedeliveredRequestOnceAndPublishOneResult() {
    // given
    var command = sweep(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      "420000000000000"));
    publish(command);
    theOneResultFor(command);

    // when
    publish(command);

    // then
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(bitGo.sendCoinsBodies(ETH_COIN, ETH_WALLET_ID)).hasSize(1);
  }

  @Test
  void shouldCompleteFromTheVendorsRecordWhenTheFirstSendWasNotConfirmed() {
    // given
    var command = sweep(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, null), sentTransfer(ETH_COIN,
      ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "signed", "420000000000000"));

    // when
    publish(command);

    // then
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(completed(command, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.00042")));
    assertThat(bitGo.sendCoinsBodies(ETH_COIN, ETH_WALLET_ID)).hasSize(1);
    assertThat(bitGo.transferBySequenceIdRequests()).isEqualTo(1);
  }

  @Test
  void shouldPublishAFailedResultWhenTheVendorRefusesTheSend() {
    // given
    var command = sweep(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), HttpStatus.BAD_REQUEST);

    // when
    publish(command);

    // then
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(failed(command, "The custody vendor refused the send with status 400"));
    assertThat(bitGo.sendCoinsBodies(ETH_COIN, ETH_WALLET_ID)).hasSize(1);
  }

  @Test
  void shouldTryARequestTheBoundedNumberOfTimesThenDeadLetterIt() {
    // given
    var command = sweep(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, null), HttpStatus.NOT_FOUND);
    var before = deadLetters();

    // when
    publish(command);

    // then
    assertThat(deadLetterArrives(command.exchangeId())).isTrue();
    assertThat(bitGo.sendCoinsBodies(ETH_COIN, ETH_WALLET_ID)).hasSize(3);
    assertThat(results.readFor(QUIET)).isEmpty();
    await().atMost(WAIT).untilAsserted(() -> assertThat(deadLetters() - before).isEqualTo(1.0));
  }

  @Test
  void shouldDeadLetterARecordThatIsNotJsonWithoutTryingAgain() {
    // given
    var key = UUID.randomUUID();
    var before = deadLetters();

    // when
    requests.sendRaw(CustodyTopics.TRANSFER_REQUESTS, key.toString(), "not json");

    // then
    assertThat(deadLetterArrives(key)).isTrue();
    await().atMost(WAIT).untilAsserted(() -> assertThat(deadLetters() - before).isEqualTo(1.0));
    assertThat(bitGo.sendCoinsRequests()).isZero();
  }

  @Test
  void shouldDeadLetterARequestThatDoesNotFitItsPurpose() {
    // given
    var exchangeId = UUID.randomUUID();
    var command = requestTransferCommandBuilder().idempotencyReference("hold-" + exchangeId)
      .purpose(TransferPurpose.MOVE_TO_HOLDING).exchangeId(exchangeId).build();
    var before = deadLetters();

    // when
    publish(command);

    // then
    assertThat(deadLetterArrives(exchangeId)).isTrue();
    await().atMost(WAIT).untilAsserted(() -> assertThat(deadLetters() - before).isEqualTo(1.0));
    assertThat(bitGo.sendCoinsRequests()).isZero();
  }

  @Test
  void shouldEstimateTheNetworkFeeOfATransferThroughTheClient() {
    // given
    bitGo.stubFeeEstimate(ETH_COIN, new BitGoFeeEstimateResponse(null, new BigInteger("420000000000000"),
      BigInteger.valueOf(21_000)));

    // when
    var estimate = custodyService.estimateNetworkFee(AssetCode.USDT_ERC20);

    // then
    assertThat(estimate).isEqualTo(new NetworkFeeResponse(AssetCode.USDT_ERC20, AssetCode.ETH,
      new BigDecimal("0.003")));
  }

  private static RequestTransferCommand sweep(UUID exchangeId) {
    return requestTransferCommandBuilder().idempotencyReference("sweep-" + exchangeId).exchangeId(exchangeId)
      .destinationAddress(VENUE_ADDRESS).build();
  }

  private static SendCoinsCall ethSweepCall() {
    return new SendCoinsCall(ETH_COIN, ETH_WALLET_ID, VENUE_ADDRESS, VENUE_AMOUNT_WEI, ETH_PASSPHRASE, null);
  }

  private void publish(RequestTransferCommand command) {
    requests.send(CustodyTopics.TRANSFER_REQUESTS, String.valueOf(command.exchangeId()), command);
  }

  private TransferSettledEvent theOneResultFor(RequestTransferCommand command) {
    var records = results.read(1, WAIT);
    assertThat(records).extracting(ConsumerRecord::key).containsExactly(String.valueOf(command.exchangeId()));
    return resultsIn(records).getFirst();
  }

  private List<TransferSettledEvent> resultsIn(List<ConsumerRecord<String, String>> records) {
    return records.stream().map(record -> objectMapper.readValue(record.value(), TransferSettledEvent.class))
      .toList();
  }

  private boolean deadLetterArrives(UUID key) {
    return deadLetterRecords.read(1, WAIT).stream().anyMatch(record -> key.toString().equals(record.key()));
  }

  private double deadLetters() {
    var counter = meterRegistry.find(DeadLetterConsumer.METRIC)
      .tag("queue", CustodyTopics.TRANSFER_REQUESTS).counter();
    return counter == null ? 0 : counter.count();
  }

  private static TransferSettledEvent completed(RequestTransferCommand command, AssetCode feeAsset,
    String destination, BigDecimal fee) {
    return new TransferSettledEvent(UUID.randomUUID(), command.idempotencyReference(), command.purpose(),
      command.exchangeId(), command.asset(), command.amount(), destination, command.depositTransferId(),
      command.depositAddress(), TransferOutcome.COMPLETED, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, fee, feeAsset,
      null, Instant.EPOCH);
  }

  private static TransferSettledEvent withVendorTransfer(TransferSettledEvent event, String vendorTransferId) {
    return new TransferSettledEvent(event.transferId(), event.idempotencyReference(), event.purpose(),
      event.exchangeId(), event.asset(), event.amount(), event.destinationAddress(), event.depositTransferId(),
      event.depositAddress(), event.outcome(), vendorTransferId, event.transactionHash(), event.networkFee(),
      event.networkFeeAsset(), event.failureReason(), event.settledAt());
  }

  private static TransferSettledEvent failed(RequestTransferCommand command, String reason) {
    return new TransferSettledEvent(UUID.randomUUID(), command.idempotencyReference(), command.purpose(),
      command.exchangeId(), command.asset(), command.amount(), command.destinationAddress(),
      command.depositTransferId(), command.depositAddress(), TransferOutcome.FAILED, null, null, null, null, reason,
      Instant.EPOCH);
  }
}
