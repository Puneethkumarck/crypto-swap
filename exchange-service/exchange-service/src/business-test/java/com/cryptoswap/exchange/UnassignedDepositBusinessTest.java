package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.ReturnUnassignedDepositRequest;
import com.cryptoswap.exchange.api.model.UnassignedDepositResponse;
import com.cryptoswap.exchange.api.model.UnassignedDepositStatus;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingEntry;
import com.cryptoswap.ledger.api.model.PostingOutcome;
import com.cryptoswap.ledger.api.model.PostingProcessedEvent;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.Side;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

// A deposit to an address no Exchange held, driven to its return (#44): custody-service's notification, ledger-service's
// results and custody-service's transfer result on Kafka, custody-service's address check and fee estimate stubbed,
// and the operator's return and list called over HTTP.
class UnassignedDepositBusinessTest extends BusinessTest {

  // A Deposit Address and transfer no other test of the suite uses.
  private static final String DEPOSIT_ADDRESS = "bc1qunassigned0business0test0address0q8x7k2";
  private static final String TRANSFER_ID = "transfer-unassigned-business-" + UUID.randomUUID();
  private static final String DEPOSIT_HASH = "9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d3e2f1a0b9c8d7e6f5a4b3c2d1e0f9a8b";
  private static final String RETURN_ADDRESS = "bc1qsender0business0test0return0z7y6x5w4v3";
  private static final String RETURN_HASH = "1f2e3d4c5b6a7980f1e2d3c4b5a69788f1e2d3c4b5a69788f1e2d3c4b5a69788";
  private static final String REASON = "Sender asked for it back";
  private static final Instant SOME_TIME = Instant.parse("2026-12-03T09:00:00Z");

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

    // when: the deposit is confirmed and recorded in the Ledger
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, new DepositNotification(null, DEPOSIT_ADDRESS, TRANSFER_ID,
      DEPOSIT_HASH, 2, AssetCode.BTC, new BigDecimal("0.01"), SOME_TIME));
    var depositPosting = only(postingRequests.await(UnassignedDepositBusinessTest::keyedByTheAddress, 1, PATIENCE),
      PostingRequestedEvent.class);
    publish(context.postingResults(), posted(depositPosting));
    var recorded = awaitStatus(UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED);

    // and: an operator returns it, and custody-service sends it
    var returned = requestReturn(recorded.id());
    var transfer = only(transferRequests.await(UnassignedDepositBusinessTest::keyedByTheAddress, 1, PATIENCE),
      RequestTransferCommand.class);
    publish(CustodyTopics.TRANSFER_RESULTS, completed(transfer));
    var postings = postingRequests.await(UnassignedDepositBusinessTest::keyedByTheAddress, 2, PATIENCE);
    var returnPosting = objectMapper.readValue(postings.getLast().value(), PostingRequestedEvent.class);
    publish(context.postingResults(), posted(returnPosting));

    // then
    assertThat(returned.status()).isEqualTo(UnassignedDepositStatus.RETURN_TRIGGERED);
    assertThat(depositPosting).usingRecursiveComparison().ignoringFields("description", "reference")
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, DEPOSIT_ADDRESS, "", "", List.of(
        entry(Account.CUSTODY, Side.DEBIT, "0.01"),
        entry(Account.OWED_TO_UNKNOWN_SENDERS, Side.CREDIT, "0.01"))));
    assertThat(transfer).usingRecursiveComparison().ignoringFields("idempotencyReference")
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new RequestTransferCommand("", TransferPurpose.RETURN_DEPOSIT, null, AssetCode.BTC,
        new BigDecimal("0.00995"), RETURN_ADDRESS, TRANSFER_ID, DEPOSIT_ADDRESS));
    assertThat(returnPosting).usingRecursiveComparison().ignoringFields("description", "reference")
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, DEPOSIT_ADDRESS, "", "", List.of(
        entry(Account.OWED_TO_UNKNOWN_SENDERS, Side.DEBIT, "0.01"),
        entry(Account.CUSTODY, Side.CREDIT, "0.00995"),
        entry(Account.NETWORK_FEES, Side.CREDIT, "0.00005"),
        entry(Account.NETWORK_FEES, Side.DEBIT, "0.00004"),
        entry(Account.CUSTODY, Side.CREDIT, "0.00004"))));
    var listed = awaitStatus(UnassignedDepositStatus.RETURN_POSTING_COMPLETED);
    assertThat(listed.depositReturn()).isNotNull();
    assertThat(listed.depositReturn().transactionHash()).isEqualTo(RETURN_HASH);
  }

  private static PostingEntry entry(Account account, Side side, String amount) {
    return new PostingEntry(account, side, Asset.BTC, new BigDecimal(amount));
  }

  private static PostingProcessedEvent posted(PostingRequestedEvent request) {
    return new PostingProcessedEvent(null, DEPOSIT_ADDRESS, request.reference(), PostingOutcome.POSTED,
      UUID.randomUUID(), null);
  }

  private static TransferSettledEvent completed(RequestTransferCommand transfer) {
    return new TransferSettledEvent(UUID.randomUUID(), transfer.idempotencyReference(), TransferPurpose.RETURN_DEPOSIT,
      null, AssetCode.BTC, transfer.amount(), RETURN_ADDRESS, TRANSFER_ID, DEPOSIT_ADDRESS, TransferOutcome.COMPLETED,
      null, RETURN_HASH, new BigDecimal("0.00004"), AssetCode.BTC, null, SOME_TIME);
  }

  // Every record of this deposit, from any service, is keyed by its Deposit Address (ADR-0014).
  private static boolean keyedByTheAddress(ConsumerRecord<String, String> record) {
    return DEPOSIT_ADDRESS.equals(record.key());
  }

  private void publish(String topic, Object record) {
    otherServices.send(topic, DEPOSIT_ADDRESS, objectMapper.writeValueAsString(record));
  }

  private <T> T only(List<ConsumerRecord<String, String>> records, Class<T> type) {
    assertThat(records).hasSize(1);
    return objectMapper.readValue(records.getFirst().value(), type);
  }

  private UnassignedDepositResponse awaitStatus(UnassignedDepositStatus status) {
    return await().atMost(PATIENCE).until(this::listed, deposit -> deposit != null && deposit.status() == status);
  }

  private UnassignedDepositResponse listed() throws IOException, InterruptedException {
    var response = http
      .send(HttpRequest.newBuilder(URI.create(serviceUrl + OpsRoutes.UNASSIGNED_DEPOSITS + "?size=100"))
        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
        .GET()
        .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), Page.class).content().stream()
      .filter(deposit -> TRANSFER_ID.equals(deposit.transferId()))
      .findFirst()
      .orElse(null);
  }

  private UnassignedDepositResponse requestReturn(UUID id) throws IOException, InterruptedException {
    var path = OpsRoutes.RETURN_UNASSIGNED_DEPOSIT.replace("{unassignedDepositId}", id.toString());
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(GuestRoutes.IDEMPOTENCY_KEY_HEADER, "business-return-1")
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new ReturnUnassignedDepositRequest(RETURN_ADDRESS, REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), UnassignedDepositResponse.class);
  }
}
