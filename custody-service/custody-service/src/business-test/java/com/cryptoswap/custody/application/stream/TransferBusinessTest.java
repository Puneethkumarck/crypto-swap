package com.cryptoswap.custody.application.stream;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.SWEEP_AMOUNT_WEI;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.completedEvent;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.ethSweepCall;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.failedEvent;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.sweepCommand;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.withTransferId;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.withVendorTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SEND_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_VENDOR_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_PASSPHRASE;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.CONFIRMED;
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
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.custody.application.stream.mapper.TransferCommandMapper;
import com.cryptoswap.custody.domain.deposit.DepositRepository;
import com.cryptoswap.custody.domain.exceptions.TransferRaceException;
import com.cryptoswap.custody.domain.transfer.TransferRepository;
import com.cryptoswap.custody.domain.transfer.model.core.Transfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferClaim;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoFeeEstimateResponse;
import com.cryptoswap.custody.test.KafkaTopicReader;
import com.cryptoswap.custody.test.KafkaTopicWriter;
import com.cryptoswap.custody.test.stubs.bitgo.SendCoinsCall;
import com.cryptoswap.custody.test.stubs.bitgo.SequenceIdCall;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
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
// stub: the sends BitGo is asked for and the results published (ADR-0004, ADR-0014). A send BitGo
// accepts publishes no result until BitGo's signed webhook reports it confirmed on chain (#85).
class TransferBusinessTest extends BusinessTest {

  private static final Duration WAIT = Duration.ofSeconds(30);
  // Long enough for the outbox to have sent anything a test must show was not sent.
  private static final Duration QUIET = Duration.ofSeconds(4);
  private static final String MOVE_TRANSFER_ID = "1a2b3c4d5e6f708192a3b4c5d6e7f801";
  private static final String REFUND_TRANSFER_ID = "2b3c4d5e6f708192a3b4c5d6e7f80112";
  private static final String MOVE_HASH = "0x1111111111111111111111111111111111111111111111111111111111111111";
  private static final String REFUND_HASH = "0x2222222222222222222222222222222222222222222222222222222222222222";

  private final JdbcTemplate jdbcTemplate;
  private final DepositRepository deposits;
  private final MeterRegistry meterRegistry;
  private final TransferRepository transfers;
  private final TransferCommandMapper mapper;
  private final TransferClaim claim;
  private final Clock clock;
  private final ApplicationContext context;
  private final KafkaTopicWriter requests;
  private final String bootstrapServers;
  private KafkaTopicReader results;
  private KafkaTopicReader deadLetterRecords;

  @Autowired
  TransferBusinessTest(@LocalServerPort int port, ApplicationContext context, ObjectMapper objectMapper,
    JdbcTemplate jdbcTemplate, KafkaConnectionDetails kafka, DepositRepository deposits,
    MeterRegistry meterRegistry, TransferRepository transfers, TransferCommandMapper mapper, TransferClaim claim,
    Clock clock) {
    super(port, context, objectMapper);
    this.context = context;
    this.transfers = transfers;
    this.mapper = mapper;
    this.claim = claim;
    this.clock = clock;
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

  // BitGo accepts the sweep, which publishes nothing; its webhook then reports the send confirmed,
  // with the fee actually paid.
  @Test
  void shouldSweepToTheVenueOnceAndPublishTheCompletedResultWhenTheSendConfirms() throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      "420000000000000"));
    publish(command);
    var transferId = acceptedTransferIdOf(command);
    var beforeItConfirms = results.readFor(QUIET);

    // when
    var answer = webhookReports(sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID,
      SOME_SEND_HASH, CONFIRMED, "21000000000000", transferId));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(beforeItConfirms).isEmpty();
    var result = theOneResultFor(command);
    assertThat(result).usingRecursiveComparison().ignoringFields("settledAt").isEqualTo(withTransferId(
      completedEvent(command, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.000021")), UUID.fromString(transferId)));
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(transferId);
  }

  @Test
  void shouldRefundBitcoinToTheGuestOnceTheSendConfirms() throws Exception {
    // given
    var command = requestTransferCommandBuilder().idempotencyReference("refund-" + UUID.randomUUID())
      .purpose(TransferPurpose.REFUND).exchangeId(UUID.randomUUID()).asset(AssetCode.BTC)
      .amount(new BigDecimal("0.01")).destinationAddress(SOME_BTC_BECH32_ADDRESS).build();
    bitGo.stubSendCoins(new SendCoinsCall(BTC_COIN, BTC_WALLET_ID, SOME_BTC_BECH32_ADDRESS, "1000000",
      BTC_PASSPHRASE, null), sent(BTC_COIN, BTC_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "5000"));
    publish(command);
    var transferId = acceptedTransferIdOf(command);

    // when
    webhookReports(sentTransfer(BTC_COIN, BTC_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      CONFIRMED, "5000", transferId));

    // then
    var result = theOneResultFor(command);
    assertThat(result).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(completedEvent(command, AssetCode.BTC, SOME_BTC_BECH32_ADDRESS, new BigDecimal("0.00005")));
    assertThat(bitGo.sequenceIdsSent(BTC_COIN, BTC_WALLET_ID)).containsExactly(transferId);
  }

  // The move confirms through the Deposit Address wallet's webhook and the refund out of the
  // holding wallet through the holding wallet's; the USDT fee is paid in ETH.
  @Test
  void shouldMoveTokensToTheHoldingWalletAndRefundThemOutOfIt() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var move = requestTransferCommandBuilder().idempotencyReference("hold-" + exchangeId)
      .purpose(TransferPurpose.MOVE_TO_HOLDING).exchangeId(exchangeId).asset(AssetCode.USDT_ERC20)
      .amount(new BigDecimal("100")).destinationAddress(null).build();
    var refund = requestTransferCommandBuilder().idempotencyReference("unhold-" + exchangeId)
      .purpose(TransferPurpose.REFUND_FROM_HOLDING).exchangeId(exchangeId).asset(AssetCode.USDT_ERC20)
      .amount(new BigDecimal("99")).destinationAddress(VENUE_ADDRESS).build();
    bitGo.stubSendCoins(new SendCoinsCall(USDT_COIN, ETH_WALLET_ID, ETH_HOLDING.address(), "100000000",
      ETH_PASSPHRASE, null), sent(USDT_COIN, ETH_WALLET_ID, MOVE_TRANSFER_ID, MOVE_HASH, "1500000000000000"));
    bitGo.stubSendCoins(new SendCoinsCall(USDT_COIN, ETH_HOLDING.walletId(), VENUE_ADDRESS, "99000000",
      ETH_HOLDING.walletPassphrase(), null),
      sent(USDT_COIN, ETH_HOLDING.walletId(), REFUND_TRANSFER_ID, REFUND_HASH, "1500000000000000"));
    publish(move);
    var moveId = acceptedTransferIdOf(move);
    webhookReports(sentTransfer(USDT_COIN, ETH_WALLET_ID, MOVE_TRANSFER_ID, MOVE_HASH, CONFIRMED,
      "1400000000000000", moveId));
    var moved = theOneResultFor(move);
    publish(refund);
    var refundId = acceptedTransferIdOf(refund);

    // when
    webhookReports(sentTransfer(USDT_COIN, ETH_HOLDING.walletId(), REFUND_TRANSFER_ID,
      REFUND_HASH, CONFIRMED, "1300000000000000", refundId));

    // then
    var refunded = theOneResultFor(refund);
    assertThat(List.of(moved, refunded)).usingRecursiveFieldByFieldElementComparatorIgnoringFields("transferId",
      "settledAt").containsExactly(
        withVendorTransfer(completedEvent(move, AssetCode.ETH, ETH_HOLDING.address(), new BigDecimal("0.0014")),
          MOVE_TRANSFER_ID, MOVE_HASH),
        withVendorTransfer(completedEvent(refund, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.0013")),
          REFUND_TRANSFER_ID, REFUND_HASH));
    assertThat(List.of(bitGo.sequenceIdsSent(USDT_COIN, ETH_WALLET_ID),
      bitGo.sequenceIdsSent(USDT_COIN, ETH_HOLDING.walletId()))).containsExactly(List.of(moveId), List.of(refundId));
  }

  @Test
  void shouldSendARedeliveredMoveToTheHoldingWalletOnce() {
    // given
    var exchangeId = UUID.randomUUID();
    var move = requestTransferCommandBuilder().idempotencyReference("hold-" + exchangeId)
      .purpose(TransferPurpose.MOVE_TO_HOLDING).exchangeId(exchangeId).destinationAddress(null).build();
    bitGo.stubSendCoins(new SendCoinsCall(ETH_COIN, ETH_WALLET_ID, ETH_HOLDING.address(), SWEEP_AMOUNT_WEI,
      ETH_PASSPHRASE, null), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "1"));
    publish(move);
    acceptedTransferIdOf(move);

    // when
    publish(move);

    // then
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(deadLetterRecords.readFor(Duration.ofSeconds(2))).isEmpty();
    assertThat(bitGo.sendCoinsBodies(ETH_COIN, ETH_WALLET_ID)).hasSize(1);
  }

  @Test
  void shouldReturnADepositNoExchangeHeldKeyedByItsDepositAddress() throws Exception {
    // given
    deposits.save(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 3));
    var command = requestTransferCommandBuilder().idempotencyReference("return-" + UUID.randomUUID())
      .purpose(TransferPurpose.RETURN_DEPOSIT).exchangeId(null).amount(new BigDecimal("0.4"))
      .destinationAddress(VENUE_ADDRESS).depositTransferId(SOME_TRANSFER_ID).depositAddress(SOME_ETH_ADDRESS)
      .build();
    bitGo.stubSendCoins(new SendCoinsCall(ETH_COIN, ETH_WALLET_ID, VENUE_ADDRESS, "400000000000000000",
      ETH_PASSPHRASE, null), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "1"));
    requests.send(CustodyTopics.TRANSFER_REQUESTS, SOME_ETH_ADDRESS, command);
    var transferId = acceptedTransferIdOf(command);

    // when
    webhookReports(sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      CONFIRMED, "1", transferId));

    // then
    var records = results.read(1, WAIT);
    assertThat(records).extracting(ConsumerRecord::key).containsExactly(SOME_ETH_ADDRESS);
    var result = resultsIn(records).getFirst();
    assertThat(result).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(completedEvent(command, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.000000000000000001")));
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(transferId);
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

    requests.send(CustodyTopics.TRANSFER_REQUESTS, SOME_ETH_ADDRESS, first);
    // Accepted by BitGo and not yet confirmed, the first return holds the deposit.
    var returning = acceptedTransferIdOf(first);

    // when
    requests.send(CustodyTopics.TRANSFER_REQUESTS, SOME_ETH_ADDRESS, second);

    // then
    assertThat(resultsIn(results.read(1, WAIT)).getFirst()).usingRecursiveComparison()
      .ignoringFields("transferId", "settledAt")
      .isEqualTo(failedEvent(second, "The deposit is returned by transfer " + returning));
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
      failedEvent(command, "No deposit %s to %s is recorded".formatted(SOME_TRANSFER_ID, SOME_ETH_ADDRESS)));
    assertThat(bitGo.sendCoinsRequests()).isZero();
  }

  @Test
  void shouldSendARedeliveredRequestOnceAndPublishOneResult() throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      "420000000000000"));
    publish(command);
    var transferId = acceptedTransferIdOf(command);
    webhookReports(sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      CONFIRMED, "420000000000000", transferId));
    theOneResultFor(command);

    // when
    publish(command);

    // then
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(deadLetterRecords.readFor(Duration.ofSeconds(2))).isEmpty();
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(transferId);
  }

  // A request redelivered while BitGo has accepted its send and it has not confirmed yet is neither
  // sent again nor settled.
  @Test
  void shouldNeitherSendNorPublishForARequestRedeliveredWhileItsSendConfirms() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      "420000000000000"));
    publish(command);
    var transferId = acceptedTransferIdOf(command);
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, transferId), sentTransfer(ETH_COIN,
      ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "unconfirmed", "420000000000000"));

    // when
    publish(command);

    // then
    await().atMost(WAIT).until(() -> bitGo.sequenceIdsLookedUp().contains(transferId));
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(deadLetterRecords.readFor(Duration.ofSeconds(2))).isEmpty();
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(transferId);
    assertThat(statusOf(command)).isEqualTo("SEND_COMPLETED");
  }

  // BitGo's webhook about the send's confirmation never came: a redelivered request looks the send
  // up, finds it confirmed and completes the transfer, once however often it is redelivered.
  @Test
  void shouldCompleteAnAcceptedSendARedeliveredRequestFindsConfirmed() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      "420000000000000"));
    publish(command);
    var transferId = acceptedTransferIdOf(command);
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, transferId), sentTransfer(ETH_COIN,
      ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, CONFIRMED, "420000000000000"));

    // when
    publish(command);
    publish(command);

    // then
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(completedEvent(command, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.00042")));
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(deadLetterRecords.readFor(Duration.ofSeconds(2))).isEmpty();
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(transferId);
    assertThat(statusOf(command)).isEqualTo("CONFIRMATION_COMPLETED");
  }

  // The look-up finds the send accepted and not confirmed; its webhook completes it later.
  @Test
  void shouldTakeTheSendFromTheVendorsRecordWhenTheFirstSendWasNotConfirmedThenCompleteItOnItsWebhook()
    throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, null), sentTransfer(ETH_COIN,
      ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "signed", "420000000000000"));
    publish(command);
    var transferId = acceptedTransferIdOf(command);

    // when
    webhookReports(sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      CONFIRMED, "420000000000000", transferId));

    // then
    var result = theOneResultFor(command);
    assertThat(result).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(completedEvent(command, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.00042")));
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(transferId);
    assertThat(bitGo.sequenceIdsLookedUp()).containsExactly(transferId);
    assertThat(deadLetterRecords.readFor(Duration.ofSeconds(2))).isEmpty();
  }

  // BitGo took the send and closed the connection without answering: the send is not repeated by
  // the client or by the next attempt, which finds it under its sequenceId, confirmed already.
  @Test
  void shouldCompleteFromTheVendorsRecordWhenTheConnectionClosedWithoutAnAnswer() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoinsEmptyResponse(ethSweepCall());
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, null), sentTransfer(ETH_COIN,
      ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, CONFIRMED, "420000000000000"));

    // when
    publish(command);

    // then
    var result = theOneResultFor(command);
    assertThat(result).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(completedEvent(command, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.00042")));
    var dedupeKey = result.transferId().toString();
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(dedupeKey);
    assertThat(bitGo.sequenceIdsLookedUp()).containsExactly(dedupeKey);
    assertThat(deadLetterRecords.readFor(Duration.ofSeconds(2))).isEmpty();
  }

  // The delivery that took the claim died after it asked BitGo to send; the claim is still live
  // when the request is delivered again. The attempts that meet the claim wait it out, within the
  // bounded attempts, and the first after it ends completes the transfer from BitGo's record, which
  // reports the send confirmed.
  @Test
  void shouldCompleteFromTheVendorsRecordOnceTheClaimOfADeadDeliveryEnds() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var abandoned = transfers.save(Transfer.createNew(mapper.toDomain(command), clock, claim.duration())
      .recordSendAttempt(clock, claim.duration()).transfer());
    var dedupeKey = abandoned.publicId().toString();
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, dedupeKey), sentTransfer(ETH_COIN,
      ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, CONFIRMED, "420000000000000"));

    // when
    publish(command);

    // then
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("settledAt")
      .isEqualTo(withTransferId(completedEvent(command, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.00042")),
        abandoned.publicId()));
    assertThat(bitGo.sequenceIdsLookedUp()).containsExactly(dedupeKey);
    assertThat(bitGo.sendCoinsRequests()).isZero();
    assertThat(deadLetterRecords.readFor(QUIET)).isEmpty();
  }

  // The first delivery stopped before it asked BitGo to send (the address check answered 503), so
  // the second delivery's refused send is the first, and the request fails.
  @Test
  void shouldPublishAFailedResultWhenTheFirstSendOfARetriedRequestIsRefused() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubVerifyAddressFailingOnceThen(ETH_COIN, VENUE_ADDRESS, true);
    bitGo.stubSendCoinsRefusing(ethSweepCall(), HttpStatus.BAD_REQUEST, "InsufficientBalance");

    // when
    publish(command);

    // then
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(failedEvent(command, "The custody vendor refused the send with status 400 (InsufficientBalance)"));
    assertThat(bitGo.verifyAddressRequests(ETH_COIN)).isEqualTo(2);
    assertThat(bitGo.transferBySequenceIdRequests()).isZero();
    assertThat(bitGo.sendCoinsBodies(ETH_COIN, ETH_WALLET_ID)).hasSize(1);
  }

  // ADR-0019: a check BitGo answered with something we cannot use is unavailable, not a refusal, so
  // the request is tried again rather than failed or dead-lettered, and sent once.
  @Test
  void shouldTryAgainARequestWhoseAddressCheckCannotBeUsedThenSendItOnce() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubVerifyAddressAnsweringOnceThen(ETH_COIN, VENUE_ADDRESS, "{}", true);
    bitGo.stubSendCoins(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      "420000000000000"));

    // when
    publish(command);

    // then
    var transferId = acceptedTransferIdOf(command);
    assertThat(bitGo.verifyAddressRequests(ETH_COIN)).isEqualTo(2);
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(transferId);
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(deadLetterRecords.readFor(Duration.ofSeconds(2))).isEmpty();
  }

  // ADR-0022: a send whose answer cannot be read may have gone out, so it is never failed; the next
  // attempt finds it under its sequenceId, confirmed, and completes it without sending again.
  @Test
  void shouldCompleteFromTheVendorsRecordWhenTheSendsAnswerCannotBeRead() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoinsAnswering(ethSweepCall(), HttpStatus.OK, "not json");
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, null), sentTransfer(ETH_COIN,
      ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, CONFIRMED, "420000000000000"));

    // when
    publish(command);

    // then
    var result = theOneResultFor(command);
    assertThat(result).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(completedEvent(command, AssetCode.ETH, VENUE_ADDRESS, new BigDecimal("0.00042")));
    var dedupeKey = result.transferId().toString();
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(dedupeKey);
    assertThat(bitGo.sequenceIdsLookedUp()).containsExactly(dedupeKey);
    assertThat(deadLetterRecords.readFor(Duration.ofSeconds(2))).isEmpty();
  }

  // BitGo has no transfer under the sequenceId and refuses the resend for another reason than the
  // sequenceId: nothing was sent, so the request fails.
  @Test
  void shouldPublishAFailedResultWhenTheResendIsRefusedForAnotherReason() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoinsFailingOnceThenRefusing(ethSweepCall(), HttpStatus.BAD_REQUEST, "InsufficientBalance");
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, null), HttpStatus.NOT_FOUND);

    // when
    publish(command);

    // then
    var result = theOneResultFor(command);
    assertThat(result).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(failedEvent(command, "The custody vendor refused the send with status 400 (InsufficientBalance)"));
    var dedupeKey = result.transferId().toString();
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(dedupeKey, dedupeKey);
    assertThat(bitGo.sequenceIdsLookedUp()).containsExactly(dedupeKey);
  }

  // BitGo holds the send for an approval: it is asked for it once, then only looked up, and the
  // request is dead-lettered for an operator while the approval is pending.
  @Test
  void shouldNeverSendAgainASendBitGoHoldsForAnApproval() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoinsAnswering(ethSweepCall(), HttpStatus.OK,
      "{\"pendingApproval\": {\"id\": \"655686880765e37f\"}}");
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, null), HttpStatus.NOT_FOUND);

    // when
    publish(command);

    // then
    assertThat(deadLetterArrives(command.exchangeId())).isTrue();
    var dedupeKey = publicIdOf(command);
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(dedupeKey);
    assertThat(bitGo.sequenceIdsLookedUp()).containsExactly(dedupeKey, dedupeKey, dedupeKey, dedupeKey);
    assertThat(jdbcTemplate.queryForObject("SELECT pending_approval_id FROM transfer WHERE public_id = ?",
      String.class, dedupeKey)).isEqualTo("655686880765e37f");
    assertThat(results.readFor(QUIET)).isEmpty();
  }

  // One key, one partition: the second delivery is processed after the first and finds it
  // accepted, so neither publishes a result before the send confirms.
  @Test
  void shouldSendOnceForTheSameRequestDeliveredTwiceAtOnce() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      "420000000000000"));
    publish(command);

    // when
    publish(command);

    // then
    var transferId = acceptedTransferIdOf(command);
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(deadLetterRecords.readFor(Duration.ofSeconds(2))).isEmpty();
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(transferId);
  }

  @Test
  void shouldSendOnceAndPublishOnceWhenTwoDeliveriesRaceForTheSameRequest() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoinsAfter(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      "420000000000000"), Duration.ofMillis(500));
    var start = new CountDownLatch(1);

    // when
    List<Optional<Class<?>>> failures;
    try (var executor = Executors.newFixedThreadPool(2)) {
      var first = CompletableFuture.supplyAsync(() -> deliverWhen(start, command), executor);
      var second = CompletableFuture.supplyAsync(() -> deliverWhen(start, command), executor);
      start.countDown();
      failures = List.of(first.join(), second.join());
    }

    // then
    // The later delivery meets the earlier one's claim, or, scheduled after it, finds it accepted.
    assertThat(failures).containsAnyOf(Optional.empty())
      .allMatch(failure -> failure.isEmpty() || failure.get() == TransferRaceException.class);
    assertThat(statusOf(command)).isEqualTo("SEND_COMPLETED");
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(bitGo.sendCoinsBodies(ETH_COIN, ETH_WALLET_ID)).hasSize(1);
  }

  @Test
  void shouldPublishAFailedResultWhenTheVendorRefusesTheSend() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoinsRefusing(ethSweepCall(), HttpStatus.UNPROCESSABLE_CONTENT, "InsufficientBalance");

    // when
    publish(command);

    // then
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(failedEvent(command, "The custody vendor refused the send with status 422 (InsufficientBalance)"));
    assertThat(bitGo.sendCoinsBodies(ETH_COIN, ETH_WALLET_ID)).hasSize(1);
  }

  @Test
  void shouldTryARequestTheBoundedNumberOfTimesThenDeadLetterIt() {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoins(ethSweepCall(), HttpStatus.SERVICE_UNAVAILABLE);
    bitGo.stubTransferBySequenceId(new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, null), HttpStatus.NOT_FOUND);
    var before = deadLetters();

    // when
    publish(command);

    // then
    assertThat(deadLetterArrives(command.exchangeId())).isTrue();
    var dedupeKey = publicIdOf(command);
    assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(dedupeKey, dedupeKey, dedupeKey,
      dedupeKey, dedupeKey);
    assertThat(bitGo.sequenceIdsLookedUp()).containsExactly(dedupeKey, dedupeKey, dedupeKey, dedupeKey);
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

  // Runs the requestTransfer binding's consumer on this thread once start opens; the type of what
  // it threw, if anything.
  @SuppressWarnings("unchecked")
  private Optional<Class<?>> deliverWhen(CountDownLatch start, RequestTransferCommand command) {
    var consumer = (Consumer<RequestTransferCommand>) context.getBean("requestTransfer", Consumer.class);
    try {
      start.await();
      consumer.accept(command);
      return Optional.empty();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return Optional.of(e.getClass());
    } catch (TransferRaceException e) {
      return Optional.of(e.getClass());
    }
  }

  // Waits until a delivery has recorded that BitGo accepted the request's send; its public ID.
  private String acceptedTransferIdOf(RequestTransferCommand command) {
    await().atMost(WAIT).until(() -> "SEND_COMPLETED".equals(statusOf(command)));
    return publicIdOf(command);
  }

  private String statusOf(RequestTransferCommand command) {
    return jdbcTemplate.queryForList("SELECT status FROM transfer WHERE idempotency_reference = ?", String.class,
      command.idempotencyReference()).stream().findFirst().orElse(null);
  }

  private String publicIdOf(RequestTransferCommand command) {
    return jdbcTemplate.queryForObject("SELECT public_id FROM transfer WHERE idempotency_reference = ?",
      String.class, command.idempotencyReference());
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
}
