package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExtraDepositReturnRequest;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.VerifyingReason;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {
  "application.exchange.deposit-window=PT5S",
  "application.exchange.late-deposit-window=PT3S",
  "application.exchange.deposit-address-cooldown=PT15S"})
class ExtraDepositBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final Duration LATE_DEPOSIT_WINDOW = Duration.ofSeconds(3);
  private static final Duration COOLDOWN = Duration.ofSeconds(15);
  private static final String RETURN_ADDRESS = "0x52908400098527886E0F7030069857D2E4169EE7";
  private static final String REASON = "Guest asked for it back";

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final HttpClient http = HttpClient.newHttpClient();

  private KafkaTestProducer otherServices;
  private KafkaTestTopic postingRequests;
  private KafkaTestTopic transferRequests;
  private KafkaTestTopic releaseTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  ExtraDepositBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    postingRequests = new KafkaTestTopic(context.kafkaBrokers(), context.postingRequests());
    transferRequests = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.TRANSFER_REQUESTS);
    releaseTopic = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.DEPOSIT_ADDRESS_RELEASES);
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
  }

  @AfterEach
  void closeTopics() {
    releaseTopic.close();
    transferRequests.close();
    postingRequests.close();
    otherServices.close();
  }

  @Test
  void shouldPostHoldTheAddressReturnAndPostAnotherAssetSentToAnExpiredExchangeThenReleaseTheAddress()
    throws Exception {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var transferId = "transfer-extra-" + UUID.randomUUID();
    var prefix = created.exchangeId() + ":X" + ExtraDeposit.referenceHashOf(transferId);
    helper.publishDeposit(ethDeposit(created, transferId, 30));
    helper.publishPosted(postingRequest(created, prefix + ":DEPOSIT:1"));
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> read.status() == ExchangeStatus.VERIFYING && read.ownStatus() == ExchangeStatus.EXPIRED
        && read.verifyingReason() == VerifyingReason.IRREGULAR_DEPOSIT);
    var pastTheCooldown = created.depositDeadline().plus(LATE_DEPOSIT_WINDOW).plus(COOLDOWN).plusSeconds(3);
    await().atMost(PATIENCE).until(() -> Instant.now().isAfter(pastTheCooldown));
    assertThat(releaseTopic.readFor(keyedBy(created), Duration.ofSeconds(3))).isEmpty();
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, RETURN_ADDRESS, true, null, null));
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.ETH, AssetCode.ETH, new BigDecimal("0.001")));

    // when
    orderReturn(created);
    var request = transferRequest(created, prefix + ":RETURN:1");
    helper.publishTransferResult(completed(request, "0xreturn", new BigDecimal("0.0004"), AssetCode.ETH));
    helper.publishPosted(postingRequest(created, prefix + ":RETURNED:1"));

    // then
    assertThat(request.amount()).isEqualByComparingTo("0.199");
    assertThat(request.destinationAddress()).isEqualTo(RETURN_ADDRESS);
    assertThat(releaseTopic.await(keyedBy(created), 1, PATIENCE)).hasSize(1);
    var read = exchangeServiceClient.exchange(created.exchangeId());
    assertThat(List.of(read.status(), read.ownStatus())).containsExactly(ExchangeStatus.EXPIRED,
      ExchangeStatus.EXPIRED);
  }

  @Test
  void shouldForgetAnotherAssetDroppedWhileConfirmingWithNoPosting() {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var transferId = "transfer-extra-dropped-" + UUID.randomUUID();
    var prefix = created.exchangeId() + ":X" + ExtraDeposit.referenceHashOf(transferId);
    helper.publishDeposit(ethDeposit(created, transferId, 0));
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.VERIFYING);

    // when
    otherServices.send(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, created.exchangeId().toString(),
      objectMapper.writeValueAsString(new DepositDroppedNotification(created.exchangeId(), created.depositAddress(),
        transferId, "0xextra", AssetCode.ETH, new BigDecimal("0.2"), Instant.now())));

    // then
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.EXPIRED);
    assertThat(postingRequests.readFor(record -> record.value().contains(prefix), Duration.ofSeconds(3)))
      .isEmpty();
  }

  private ExchangeResponse expired() {
    var created = exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(),
      CREATE_EXCHANGE_REQUEST);
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.EXPIRED);
    return created;
  }

  private static DepositNotification ethDeposit(ExchangeResponse created, String transferId, int confirmations) {
    return new DepositNotification(created.exchangeId(), created.depositAddress(), transferId, "0xextra",
      confirmations, AssetCode.ETH, new BigDecimal("0.2"), Instant.now());
  }

  private PostingRequestedEvent postingRequest(ExchangeResponse created, String reference) {
    var records = postingRequests.await(record -> keyedBy(created).test(record)
      && reference.equals(objectMapper.readValue(record.value(), PostingRequestedEvent.class).reference()), 1,
      PATIENCE);
    return objectMapper.readValue(records.getFirst().value(), PostingRequestedEvent.class);
  }

  private RequestTransferCommand transferRequest(ExchangeResponse created, String reference) {
    var records = transferRequests.await(record -> keyedBy(created).test(record)
      && reference.equals(objectMapper.readValue(record.value(), RequestTransferCommand.class)
        .idempotencyReference()),
      1, PATIENCE);
    return objectMapper.readValue(records.getFirst().value(), RequestTransferCommand.class);
  }

  private void orderReturn(ExchangeResponse created) throws IOException, InterruptedException {
    var depositId = ops(created).extraDeposits().getFirst().extraDepositId();
    var path = OpsRoutes.RETURN_EXTRA_DEPOSIT.replace("{exchangeId}", created.exchangeId().toString())
      .replace("{depositId}", depositId.toString());
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "business-extra-return-" + depositId)
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new ExtraDepositReturnRequest(RETURN_ADDRESS, REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
  }

  private OpsExchangeResponse ops(ExchangeResponse created) throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE.replace("{exchangeId}", created.exchangeId().toString());
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET().build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), OpsExchangeResponse.class);
  }
}
