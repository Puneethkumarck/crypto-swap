package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.transferSettled;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.unassignedDepositNotification;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.posted;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.DepositReturnResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.ReturnUnassignedDepositRequest;
import com.cryptoswap.exchange.api.model.UnassignedDepositResponse;
import com.cryptoswap.exchange.api.model.UnassignedDepositStatus;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class UnassignedDepositBusinessTest extends BusinessTest {

  private static final String DEPOSIT_ADDRESS = "bc1qunassigned0business0test0address0q8x7k2";
  private static final String TRANSFER_ID = "transfer-unassigned-business-" + UUID.randomUUID();
  private static final String DROPPED_ADDRESS = "bc1qunassigned0business0test0dropped0q8x7k3";
  private static final String DROPPED_TRANSFER_ID = "transfer-unassigned-dropped-" + UUID.randomUUID();
  private static final String DEPOSIT_HASH = "9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d3e2f1a0b9c8d7e6f5a4b3c2d1e0f9a8b";
  private static final String RETURN_ADDRESS = "bc1qsender0business0test0return0z7y6x5w4v3";
  private static final String RETURN_HASH = "1f2e3d4c5b6a7980f1e2d3c4b5a69788f1e2d3c4b5a69788f1e2d3c4b5a69788";
  private static final String REASON = "Sender asked for it back";
  private static final Instant SOME_TIME = Instant.parse("2026-12-03T09:00:00Z");
  private static final String KEY = UnassignedDeposit.keyOf(TRANSFER_ID, DEPOSIT_ADDRESS);
  private static final String DROPPED_KEY = UnassignedDeposit.keyOf(DROPPED_TRANSFER_ID, DROPPED_ADDRESS);

  private final ObjectMapper objectMapper;
  private final TestContext context;
  private final HttpClient http = HttpClient.newHttpClient();

  private KafkaTestProducer otherServices;
  private KafkaTestTopic postingRequests;
  private KafkaTestTopic transferRequests;

  private record Page(List<UnassignedDepositResponse> content) {
  }

  @Autowired
  UnassignedDepositBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, Environment environment,
    EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    postingRequests = new KafkaTestTopic(context.kafkaBrokers(), context.postingRequests());
    transferRequests = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.TRANSFER_REQUESTS);
  }

  @AfterEach
  void closeTopics() {
    transferRequests.close();
    postingRequests.close();
    otherServices.close();
  }

  @Test
  void shouldRecordReturnAndRecordTheReturnOfADepositNoExchangeHeld() throws Exception {
    // given
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, RETURN_ADDRESS, true, null, null));
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.00005")));

    // when
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, unassignedDepositNotification(DEPOSIT_ADDRESS, TRANSFER_ID,
      DEPOSIT_HASH, 2, AssetCode.BTC, "0.01", SOME_TIME));
    var depositPosting = only(postingRequests.await(record -> DEPOSIT_ADDRESS.equals(record.key()), 1, PATIENCE),
      PostingRequestedEvent.class);
    publish(context.postingResults(), posted(depositPosting));
    var recorded = awaitStatus(UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED);

    var returned = requestReturn(recorded.id());
    var transfer = only(transferRequests.await(record -> DEPOSIT_ADDRESS.equals(record.key()), 1, PATIENCE),
      RequestTransferCommand.class);
    publish(CustodyTopics.TRANSFER_RESULTS, transferSettled(transfer, TransferOutcome.COMPLETED, RETURN_HASH,
      new BigDecimal("0.00004"), AssetCode.BTC, null, SOME_TIME));
    var postings = postingRequests.await(record -> DEPOSIT_ADDRESS.equals(record.key()), 2, PATIENCE);
    var returnPosting = objectMapper.readValue(postings.getLast().value(), PostingRequestedEvent.class);
    publish(context.postingResults(), posted(returnPosting));

    // then
    assertThat(returned.status()).isEqualTo(UnassignedDepositStatus.RETURN_TRIGGERED);
    assertThat(depositPosting).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, DEPOSIT_ADDRESS, KEY + ":DEPOSIT_POSTING_TRIGGERED",
        UnassignedDeposit.DEPOSIT_RECEIVED, List.of(
          debit(Account.CUSTODY, Asset.BTC, "0.01"),
          credit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"))));
    assertThat(transfer).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new RequestTransferCommand(KEY + ":RETURN_TRIGGERED:1", TransferPurpose.RETURN_DEPOSIT, null,
        AssetCode.BTC, new BigDecimal("0.00995"), RETURN_ADDRESS, TRANSFER_ID, DEPOSIT_ADDRESS));
    assertThat(returnPosting).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, DEPOSIT_ADDRESS, KEY + ":RETURN_POSTING_TRIGGERED:1",
        UnassignedDeposit.DEPOSIT_RETURNED, List.of(
          debit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"),
          credit(Account.CUSTODY, Asset.BTC, "0.00995"),
          credit(Account.NETWORK_FEES, Asset.BTC, "0.00005"),
          debit(Account.NETWORK_FEES, Asset.BTC, "0.00004"),
          credit(Account.CUSTODY, Asset.BTC, "0.00004"))));
    assertThat(awaitStatus(UnassignedDepositStatus.RETURN_POSTING_COMPLETED)).usingRecursiveComparison()
      .ignoringFields("firstSeenAt", "statusChangedAt")
      .isEqualTo(new UnassignedDepositResponse(recorded.id(), TRANSFER_ID, DEPOSIT_ADDRESS, DEPOSIT_HASH,
        btc("0.01"), 2, 2, UnassignedDepositStatus.RETURN_POSTING_COMPLETED, Instant.EPOCH, null, Instant.EPOCH,
        new DepositReturnResponse(1, RETURN_ADDRESS, REASON, ALICE, btc("0.00995"), btc("0.00005"), RETURN_HASH,
          btc("0.00004"), null)));
  }

  @Test
  void shouldReverseTheRecordOfADepositDroppedAfterItsPosting() throws Exception {
    // given
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, DROPPED_ADDRESS, unassignedDepositNotification(DROPPED_ADDRESS,
      DROPPED_TRANSFER_ID, DEPOSIT_HASH, 2, AssetCode.BTC, "0.01", SOME_TIME));
    var depositPosting = only(postingRequests.await(record -> DROPPED_ADDRESS.equals(record.key()), 1, PATIENCE),
      PostingRequestedEvent.class);
    publish(context.postingResults(), DROPPED_ADDRESS, posted(depositPosting));
    var recorded = awaitStatus(DROPPED_TRANSFER_ID, UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED);

    // when
    publish(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, DROPPED_ADDRESS, new DepositDroppedNotification(null,
      DROPPED_ADDRESS, DROPPED_TRANSFER_ID, DEPOSIT_HASH, AssetCode.BTC, new BigDecimal("0.01"), SOME_TIME));
    var postings = postingRequests.await(record -> DROPPED_ADDRESS.equals(record.key()), 2, PATIENCE);
    var mirror = objectMapper.readValue(postings.getLast().value(), PostingRequestedEvent.class);
    publish(context.postingResults(), DROPPED_ADDRESS, posted(mirror));

    // then
    assertThat(mirror).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, DROPPED_ADDRESS, DROPPED_KEY + ":DEPOSIT_DROPPED",
        UnassignedDeposit.DEPOSIT_DROPPED, List.of(
          debit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"),
          credit(Account.CUSTODY, Asset.BTC, "0.01"))));
    assertThat(awaitStatus(DROPPED_TRANSFER_ID, UnassignedDepositStatus.DROP_POSTING_COMPLETED))
      .usingRecursiveComparison().ignoringFields("firstSeenAt", "statusChangedAt")
      .withComparatorForFields(UnassignedDepositBusinessTest::bothRecorded, "droppedAt")
      .isEqualTo(new UnassignedDepositResponse(recorded.id(), DROPPED_TRANSFER_ID, DROPPED_ADDRESS, DEPOSIT_HASH,
        btc("0.01"), 2, 2, UnassignedDepositStatus.DROP_POSTING_COMPLETED, Instant.EPOCH, Instant.EPOCH,
        Instant.EPOCH, null));
  }

  private static int bothRecorded(@Nullable Object actual, @Nullable Object expected) {
    return actual != null && expected != null ? 0 : 1;
  }

  private static CryptoAmountResponse btc(String value) {
    return new CryptoAmountResponse(value, com.cryptoswap.exchange.api.model.Asset.BTC);
  }

  private void publish(String topic, Object record) {
    publish(topic, DEPOSIT_ADDRESS, record);
  }

  private void publish(String topic, String key, Object record) {
    otherServices.send(topic, key, objectMapper.writeValueAsString(record));
  }

  private <T> T only(List<ConsumerRecord<String, String>> records, Class<T> type) {
    assertThat(records).hasSize(1);
    return objectMapper.readValue(records.getFirst().value(), type);
  }

  private UnassignedDepositResponse awaitStatus(UnassignedDepositStatus status) {
    return awaitStatus(TRANSFER_ID, status);
  }

  private UnassignedDepositResponse awaitStatus(String transferId, UnassignedDepositStatus status) {
    return await().atMost(PATIENCE).until(() -> listed(transferId),
      deposit -> deposit != null && deposit.status() == status);
  }

  private UnassignedDepositResponse listed(String transferId) throws IOException, InterruptedException {
    var response = http
      .send(HttpRequest.newBuilder(URI.create(serviceUrl + OpsRoutes.UNASSIGNED_DEPOSITS + "?size=100"))
        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
        .GET()
        .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), Page.class).content().stream()
      .filter(deposit -> transferId.equals(deposit.transferId()))
      .findFirst()
      .orElse(null);
  }

  private UnassignedDepositResponse requestReturn(UUID id) throws IOException, InterruptedException {
    var path = OpsRoutes.RETURN_UNASSIGNED_DEPOSIT.replace("{unassignedDepositId}", id.toString());
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "business-return-1")
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new ReturnUnassignedDepositRequest(RETURN_ADDRESS, REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), UnassignedDepositResponse.class);
  }
}
