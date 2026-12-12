package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.verifyingExchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRequest;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.FailedReason;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.ReviewDecisionRequest;
import com.cryptoswap.exchange.api.model.ReviewOutcome;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class ExchangeReviewBusinessTest extends BusinessTest {

  private static final String REASON = "Source of funds checked";

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic transferTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  ExchangeReviewBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    postingTopic = new KafkaTestTopic(context.kafkaBrokers(), context.postingRequests());
    screeningTopic = new KafkaTestTopic(context.kafkaBrokers(), context.screeningRequests());
    transferTopic = new KafkaTestTopic(context.kafkaBrokers(), context.transferRequests());
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
  }

  @AfterEach
  void closeTopics() {
    transferTopic.close();
    screeningTopic.close();
    postingTopic.close();
    otherServices.close();
  }

  @Test
  void shouldSweepAHeldDepositOnceAnOperatorReleasesIt() throws Exception {
    // given
    var created = held();
    givenTheVenueGivesItsFundingAddress();
    recordedInCompliance(created, "business-release-1", ReviewOutcome.RELEASE);

    // when
    var actual = decide(created, "business-release-1", ReviewOutcome.RELEASE);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .usingRecursiveFieldByFieldElementComparator()
      .containsExactly(ExchangeBusinessTestHelper.sweepOf(created));
    helper.awaitAnswer(exchangingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, false));
    assertThat(complianceService.review().reviewCalls(created.exchangeId())).isEqualTo(1);
  }

  @Test
  void shouldRefundAHeldDepositToTheRefundAddressOnceAnOperatorRefusesIt() throws Exception {
    // given
    var created = held();
    helper.publishRefundAddressCleared(created);
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    recordedInCompliance(created, "business-refund-1", ReviewOutcome.REFUND);

    // when
    var actual = decide(created, "business-refund-1", ReviewOutcome.REFUND);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(refundRequest(created.exchangeId(), AssetCode.BTC, "0.4999", SOME_REFUND_ADDRESS));
    var read = exchangeServiceClient.exchange(created.exchangeId());
    assertThat(read.status()).isEqualTo(ExchangeStatus.FAILED);
    assertThat(read.failedReason()).isEqualTo(FailedReason.REVIEW_REFUSED);
    assertThat(complianceService.review().reviewCalls(created.exchangeId())).isEqualTo(1);
  }

  private ExchangeResponse held() {
    givenEveryCheckPasses();
    var created = helper.createdWithRunningWorkflow();
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishDecision(created, Decision.HOLD);
    helper.awaitAnswer(verifyingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH));
    return created;
  }

  private void recordedInCompliance(ExchangeResponse created, String key, ReviewOutcome outcome) {
    complianceService.review().recordsReview(created.exchangeId(), key,
      new com.cryptoswap.compliance.api.model.ReviewDecisionRequest(
        com.cryptoswap.compliance.api.model.ReviewOutcome.valueOf(outcome.name()), ALICE));
  }

  private HttpResponse<String> decide(ExchangeResponse created, String key, ReviewOutcome outcome)
    throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE_REVIEW_DECISION.replace("{exchangeId}", created.exchangeId().toString());
    return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key)
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new ReviewDecisionRequest(outcome, REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
  }
}
