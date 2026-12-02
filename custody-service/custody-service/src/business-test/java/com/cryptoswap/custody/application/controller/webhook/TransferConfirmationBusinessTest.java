package com.cryptoswap.custody.application.controller.webhook;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.requestTransferCommandBuilder;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.eth;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.completedEvent;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.ethSweepCall;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.failedOnChainEvent;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.sweepCommand;
import static com.cryptoswap.custody.test.fixtures.TransferContractFixtures.withVendorTransfer;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SEND_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_VENDOR_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.CONFIRMED;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_PASSPHRASE;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.UNCONFIRMED;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.replacedSend;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.replacementSend;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.sent;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.sentTransfer;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.sign;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.transferNotification;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.BusinessTest;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.custody.domain.deposit.DepositRepository;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoTransferResponse;
import com.cryptoswap.custody.test.KafkaTopicReader;
import com.cryptoswap.custody.test.KafkaTopicWriter;
import com.cryptoswap.custody.test.stubs.bitgo.GetTransferCall;
import com.cryptoswap.custody.test.stubs.bitgo.SendCoinsCall;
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
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

// BitGo's signed webhooks about sends out of our wallets, over real HTTP, to the transfer results on
// Kafka (#85). Each transfer is requested through Kafka and accepted by the BitGo stub first; the
// webhook then says what happened to the send on chain, as BitGo's API reports it (ADR-0012).
@ExtendWith(OutputCaptureExtension.class)
class TransferConfirmationBusinessTest extends BusinessTest {

  private static final Duration WAIT = Duration.ofSeconds(30);
  // Long enough for the outbox to have sent anything a test must show was not sent.
  private static final Duration QUIET = Duration.ofSeconds(4);
  private static final String SWEEP_FEE = "420000000000000";
  private static final String REPLACEMENT_ID = "7c3e0a2f1d9b8c7e6f5a4b3c2d1e0f9a";
  private static final String REPLACEMENT_HASH = "0x3333333333333333333333333333333333333333333333333333333333333333";
  private static final String REPLACEMENT_FEE = "630000000000000";

  private final JdbcTemplate jdbcTemplate;
  private final DepositRepository deposits;
  private final KafkaTopicWriter requests;
  private final String bootstrapServers;
  private KafkaTopicReader results;

  @Autowired
  TransferConfirmationBusinessTest(@LocalServerPort int port, ApplicationContext context, ObjectMapper objectMapper,
    JdbcTemplate jdbcTemplate, KafkaConnectionDetails kafka, DepositRepository deposits) {
    super(port, context, objectMapper);
    this.jdbcTemplate = jdbcTemplate;
    this.deposits = deposits;
    this.bootstrapServers = String.join(",", kafka.getBootstrapServers());
    this.requests = new KafkaTopicWriter(bootstrapServers, objectMapper);
  }

  @BeforeEach
  void startEmpty() {
    jdbcTemplate.update("DELETE FROM transfer");
    jdbcTemplate.update("DELETE FROM deposit");
    results = new KafkaTopicReader(bootstrapServers, CustodyTopics.TRANSFER_RESULTS);
    bitGo.stubVerifyAddress(ETH_COIN, VENUE_ADDRESS, true);
  }

  @AfterEach
  void closeReader() {
    results.close();
  }

  @Test
  void shouldPublishNothingWhileTheSendIsUnconfirmed() throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);

    // when
    var answer = webhookReports(sweep(UNCONFIRMED, transferId));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(statusOf(command)).isEqualTo("SEND_COMPLETED");
  }

  @Test
  void shouldPublishAFailedResultAndAlertWhenAnAcceptedSendFailsOnChain(CapturedOutput output) throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);

    // when
    var answer = webhookReports(sweep("failed", transferId));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(failedOnChainEvent(command, AssetCode.ETH, new BigDecimal("0.00042")));
    assertThat(output.getOut())
      .containsPattern("ERROR .*Transfer accepted by the vendor failed on chain; an operator must check it "
        + "transferId=" + transferId);
  }

  // The deposit is let go, so another return of it is sent.
  @Test
  void shouldSendAnotherReturnOfADepositWhoseAcceptedReturnFailedOnChain() throws Exception {
    // given
    deposits.save(seenDeposit(SOME_ETH_ADDRESS, eth("0.5"), null, 3));
    var first = returnOfTheDeposit();
    var second = returnOfTheDeposit();
    bitGo.stubSendCoins(new SendCoinsCall(ETH_COIN, ETH_WALLET_ID, VENUE_ADDRESS, "400000000000000000",
      ETH_PASSPHRASE, null), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "1"));
    requests.send(CustodyTopics.TRANSFER_REQUESTS, SOME_ETH_ADDRESS, first);
    var firstId = acceptedTransferIdOf(first);
    webhookReports(sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "failed", "1",
      firstId));
    results.read(1, WAIT);

    // when
    requests.send(CustodyTopics.TRANSFER_REQUESTS, SOME_ETH_ADDRESS, second);

    // then
    acceptedTransferIdOf(second);
    assertThat(bitGo.sendCoinsBodies(ETH_COIN, ETH_WALLET_ID)).hasSize(2);
  }

  @Test
  void shouldCompleteFromTheReplacementOfAReplacedSend() throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID), sentTransfer(ETH_COIN,
      ETH_WALLET_ID, REPLACEMENT_ID, REPLACEMENT_HASH, CONFIRMED, REPLACEMENT_FEE, transferId));

    // when
    var answer = webhookReports(replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      transferId, REPLACEMENT_ID, REPLACEMENT_HASH));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(withVendorTransfer(completedEvent(command, AssetCode.ETH, VENUE_ADDRESS,
        new BigDecimal("0.00063")), REPLACEMENT_ID, REPLACEMENT_HASH));
  }

  // The replacement names no sequenceId; it is matched through the send it replaces.
  @Test
  void shouldCompleteFromAReplacementWhoseWebhookComesFirst() throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    accepted(command);

    // when
    var answer = webhookReports(replacementSend(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID, REPLACEMENT_HASH,
      CONFIRMED, REPLACEMENT_FEE, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(withVendorTransfer(completedEvent(command, AssetCode.ETH, VENUE_ADDRESS,
        new BigDecimal("0.00063")), REPLACEMENT_ID, REPLACEMENT_HASH));
  }

  // The replacement reached through replacedBy moved no coins: the send it replaced may still.
  @Test
  void shouldLeaveTheTransferInFlightAndAlertWhenTheReplacementCannotBeResolved(CapturedOutput output)
    throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID), replacementSend(ETH_COIN,
      ETH_WALLET_ID, REPLACEMENT_ID, REPLACEMENT_HASH, "failed", REPLACEMENT_FEE, SOME_VENDOR_TRANSFER_ID,
      SOME_SEND_HASH));

    // when
    var answer = webhookReports(replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      transferId, REPLACEMENT_ID, REPLACEMENT_HASH));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(statusOf(command)).isEqualTo("SEND_COMPLETED");
    assertThat(output.getOut())
      .containsPattern("ERROR .*Transfer send replaced by a transfer that cannot be read; it is left as it "
        + "is for an operator transferId=" + transferId);
  }

  // A failed read is answered as the webhook's own transfer read is (ADR-0019: a refusal with a
  // sanitised 500, an answer that cannot be used with 503), so BitGo delivers it again.
  @ParameterizedTest
  @CsvSource({"404, , 500", "403, , 500", "200, not json, 503"})
  void shouldAnswerAnErrorAndChangeNothingWhenTheReplacementsReadFails(int status, String body, int expected)
    throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);
    bitGo.stubGetTransferAnswering(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID),
      HttpStatus.valueOf(status), body == null ? "" : body);

    // when
    var answer = webhookReports(replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      transferId, REPLACEMENT_ID, REPLACEMENT_HASH));

    // then
    assertThat(answer).isEqualTo(expected);
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(statusOf(command)).isEqualTo("SEND_COMPLETED");
  }

  // ADR-0019: BitGo delivers a webhook answered 503 again, and the redelivery settles the transfer once.
  @Test
  void shouldAnswerUnavailableForAnUnreadableReplacementAndCompleteOnceOnRedelivery() throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);
    var replacementRead = new GetTransferCall(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID);
    var replaced = replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, transferId,
      REPLACEMENT_ID, REPLACEMENT_HASH);
    bitGo.stubGetTransferAnswering(replacementRead, HttpStatus.OK, "not json");
    var whileBroken = webhookReports(replaced);
    var nothingYet = results.readFor(QUIET);
    bitGo.stubGetTransfer(replacementRead, sentTransfer(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID, REPLACEMENT_HASH,
      CONFIRMED, REPLACEMENT_FEE, transferId));

    // when
    var redelivered = webhookReports(replaced);

    // then
    assertThat(List.of(whileBroken, redelivered)).containsExactly(503, 200);
    assertThat(nothingYet).isEmpty();
    assertThat(theOneResultFor(command)).usingRecursiveComparison().ignoringFields("transferId", "settledAt")
      .isEqualTo(withVendorTransfer(completedEvent(command, AssetCode.ETH, VENUE_ADDRESS,
        new BigDecimal("0.00063")), REPLACEMENT_ID, REPLACEMENT_HASH));
    assertThat(results.readFor(QUIET)).isEmpty();
  }

  @Test
  void shouldAnswerUnavailableAndChangeNothingWhileTheReplacementCannotBeReached() throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID),
      HttpStatus.SERVICE_UNAVAILABLE);

    // when
    var answer = webhookReports(replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      transferId, REPLACEMENT_ID, REPLACEMENT_HASH));

    // then
    assertThat(answer).isEqualTo(503);
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(statusOf(command)).isEqualTo("SEND_COMPLETED");
  }

  // The replacement's own webhook reports it dead: the send it replaced may still move the coins.
  @Test
  void shouldLeaveTheTransferInFlightAndAlertWhenItsReplacementMovedNoCoins(CapturedOutput output)
    throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);

    // when
    var answer = webhookReports(replacementSend(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID, REPLACEMENT_HASH, "failed",
      REPLACEMENT_FEE, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(statusOf(command)).isEqualTo("SEND_COMPLETED");
    assertThat(output.getOut())
      .containsPattern("ERROR .*Transfer send replaced by a transfer that cannot be read; it is left as it "
        + "is for an operator transferId=" + transferId);
  }

  // The transfer records the replacement; the send it replaced is then reported dead, not replaced.
  @Test
  void shouldLeaveTheTransferInFlightAndAlertWhenASendItNoLongerRecordsMovedNoCoins(CapturedOutput output)
    throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);
    webhookReports(replacementSend(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID, REPLACEMENT_HASH, UNCONFIRMED,
      REPLACEMENT_FEE, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH));

    // when
    var answer = webhookReports(sweep("removed", transferId));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(statusOf(command)).isEqualTo("SEND_COMPLETED");
    assertThat(output.getOut())
      .containsPattern("ERROR .*Transfer reported moved no coins under a send it no longer records; it is left "
        + "as it is for an operator transferId=" + transferId);
  }

  @Test
  void shouldPublishNothingMoreAndAlertWhenACompletedSendIsRemoved(CapturedOutput output) throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);
    webhookReports(sweep(CONFIRMED, transferId));
    theOneResultFor(command);

    // when
    var answer = webhookReports(sweep("removed", transferId));

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(statusOf(command)).isEqualTo("CONFIRMATION_COMPLETED");
    assertThat(output.getOut())
      .containsPattern("ERROR .*Transfer undone on chain after its completed result was published; "
        + "nothing more is published, an operator must check it transferId=" + transferId);
  }

  @Test
  void shouldPublishOnceForAReplayedConfirmation() throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);
    var send = sweep(CONFIRMED, transferId);

    // when
    var answers = List.of(webhookReports(send), webhookReports(send), webhookReports(send));

    // then
    assertThat(answers).containsExactly(200, 200, 200);
    theOneResultFor(command);
    assertThat(results.readFor(QUIET)).isEmpty();
  }

  // The webhook whose change loses the race on the transfer's version is answered with an error, so
  // BitGo delivers it again.
  @Test
  void shouldPublishOnceForTheSameConfirmationDeliveredTwiceAtOnce() throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    var transferId = accepted(command);
    var send = sweep(CONFIRMED, transferId);
    bitGo.stubGetTransferAfter(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID), send,
      Duration.ofMillis(300));
    var webhook = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, CONFIRMED);
    var start = new CountDownLatch(1);

    // when
    List<Integer> answers;
    try (var executor = Executors.newFixedThreadPool(2)) {
      var first = CompletableFuture.supplyAsync(() -> deliverWhen(start, webhook), executor);
      var second = CompletableFuture.supplyAsync(() -> deliverWhen(start, webhook), executor);
      start.countDown();
      answers = List.of(first.join(), second.join());
    }

    // then
    assertThat(answers).contains(200).allMatch(answer -> answer == 200 || answer == 409);
    theOneResultFor(command);
    assertThat(results.readFor(QUIET)).isEmpty();
  }

  // BitGo answers the send late: its webhook, matched by the sequenceId, completes the transfer
  // first, and the delivery that then records BitGo's answer publishes nothing.
  @Test
  void shouldPublishOnceWhenTheSendConfirmsBeforeTheDeliveryRecordsItsAcceptance() throws Exception {
    // given
    var command = sweepCommand(UUID.randomUUID());
    bitGo.stubSendCoinsAfter(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      SWEEP_FEE), Duration.ofSeconds(2));
    publish(command);
    await().atMost(WAIT).until(() -> bitGo.sendCoinsRequests() == 1);
    var transferId = publicIdOf(command);

    // when
    var answer = webhookReports(sweep(CONFIRMED, transferId));

    // then
    assertThat(answer).isEqualTo(200);
    theOneResultFor(command);
    assertThat(results.readFor(QUIET)).isEmpty();
    assertThat(statusOf(command)).isEqualTo("CONFIRMATION_COMPLETED");
  }

  @Test
  void shouldAcknowledgeASendThatIsNoneOfOursWithoutPublishing() throws Exception {
    // given
    var send = sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, CONFIRMED, SWEEP_FEE,
      "not-one-of-ours");

    // when
    var answer = webhookReports(send);

    // then
    assertThat(answer).isEqualTo(200);
    assertThat(results.readFor(QUIET)).isEmpty();
  }

  // The sweep's send under its transfer's public ID as BitGo's sequenceId, in the given state.
  private static BitGoTransferResponse sweep(String state, String transferId) {
    return sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, state, SWEEP_FEE,
      transferId);
  }

  private static RequestTransferCommand returnOfTheDeposit() {
    return requestTransferCommandBuilder().idempotencyReference("return-" + UUID.randomUUID())
      .purpose(TransferPurpose.RETURN_DEPOSIT).exchangeId(null).amount(new BigDecimal("0.4"))
      .destinationAddress(VENUE_ADDRESS).depositTransferId(SOME_TRANSFER_ID).depositAddress(SOME_ETH_ADDRESS)
      .build();
  }

  // Publishes the request, has BitGo accept its send, and waits until that is recorded; the
  // transfer's public ID.
  private String accepted(RequestTransferCommand command) {
    bitGo.stubSendCoins(ethSweepCall(), sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
      SWEEP_FEE));
    publish(command);
    return acceptedTransferIdOf(command);
  }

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

  private int deliverWhen(CountDownLatch start, String webhook) {
    try {
      start.await();
      return deliverWebhook(webhook, sign(webhook));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private void publish(RequestTransferCommand command) {
    requests.send(CustodyTopics.TRANSFER_REQUESTS, String.valueOf(command.exchangeId()), command);
  }

  private TransferSettledEvent theOneResultFor(RequestTransferCommand command) {
    var records = results.read(1, WAIT);
    assertThat(records).extracting(ConsumerRecord::key).containsExactly(String.valueOf(command.exchangeId()));
    return objectMapper.readValue(records.getFirst().value(), TransferSettledEvent.class);
  }
}
