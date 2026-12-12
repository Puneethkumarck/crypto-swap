package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.valid;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.OTHER_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRequest;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.addressScreeningRequest;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningReference;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.api.model.AddressScreeningRequest;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.api.model.SetRefundAddressRequest;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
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

class RefundScreeningBusinessTest extends BusinessTest {

  private static final VenueQuoteResponse LOWER_MAXIMUM_QUOTE = new VenueQuoteResponse(
    com.cryptoswap.venue.api.model.Asset.BTC, com.cryptoswap.venue.api.model.Asset.ETH, "20",
    new CryptoAmountResponse("0.0001", com.cryptoswap.venue.api.model.Asset.BTC),
    new CryptoAmountResponse("0.1", com.cryptoswap.venue.api.model.Asset.BTC), "0.001",
    new CryptoAmountResponse("0.001", com.cryptoswap.venue.api.model.Asset.ETH));

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic addressScreeningTopic;
  private KafkaTestTopic transferTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  RefundScreeningBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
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
    addressScreeningTopic = new KafkaTestTopic(context.kafkaBrokers(), context.addressScreeningRequests());
    transferTopic = new KafkaTestTopic(context.kafkaBrokers(), context.transferRequests());
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
  }

  @AfterEach
  void closeTopics() {
    transferTopic.close();
    addressScreeningTopic.close();
    screeningTopic.close();
    postingTopic.close();
    otherServices.close();
  }

  @Test
  void shouldScreenTheRefundAddressThenSendTheRefundOnlyOnAProceed() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = refundDue(helper.createdWithRunningWorkflow());
    assertThat(addressScreeningTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), AddressScreeningRequest.class))
      .containsExactly(addressScreeningRequest(created.exchangeId(), refundScreeningReference(created.exchangeId(),
        1), Asset.BTC, SOME_REFUND_ADDRESS));
    var sentBeforeTheDecision = transferTopic.readToEnd(keyedBy(created));

    // when
    helper.publishRefundAddressCleared(created);

    // then
    assertThat(sentBeforeTheDecision).isEmpty();
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(refundRequest(created.exchangeId(), AssetCode.BTC, "0.4999", SOME_REFUND_ADDRESS));
  }

  @Test
  void shouldStopOnARefusalThenSendToTheAddressAnOperatorGaveOnceItIsScreened() throws Exception {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    custodyService.stubValidation(valid(new ValidateAddressRequest(AssetCode.BTC, OTHER_REFUND_ADDRESS)));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.BTC,
      OTHER_REFUND_ADDRESS, Decision.PROCEED);
    var created = refundDue(helper.createdWithRunningWorkflow());
    addressScreeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishRefundAddressDecision(created, 1, Decision.REFUSE);
    helper.awaitAnswer(refundExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, ExchangeStatus.REFUND_PENDING, refundResponse(RefundState.REFUNDING), true));
    var sentAfterTheRefusal = transferTopic.readToEnd(keyedBy(created));

    // when
    var given = setRefundAddressAsOperator(created);

    // then
    assertThat(given.statusCode()).as(given.body()).isEqualTo(200);
    assertThat(sentAfterTheRefusal).isEmpty();
    assertThat(addressScreeningTopic.await(keyedBy(created), 2, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), AddressScreeningRequest.class))
      .last()
      .isEqualTo(addressScreeningRequest(created.exchangeId(), refundScreeningReference(created.exchangeId(), 2),
        Asset.BTC, OTHER_REFUND_ADDRESS));
    helper.publishRefundAddressDecision(created, 2, Decision.PROCEED);
    assertThat(transferTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(refundRequest(created.exchangeId(), AssetCode.BTC, "0.4999", OTHER_REFUND_ADDRESS));
  }

  private ExchangeResponse refundDue(ExchangeResponse created) {
    venueService.stubQuote(LOWER_MAXIMUM_QUOTE);
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishDecision(created, Decision.PROCEED);
    return created;
  }

  private HttpResponse<String> setRefundAddressAsOperator(ExchangeResponse created)
    throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE_REFUND_ADDRESS.replace("{exchangeId}", created.exchangeId().toString());
    return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, "business-refund-screening-1")
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new SetRefundAddressRequest(OTHER_REFUND_ADDRESS, "The screened address was refused"))))
      .build(), HttpResponse.BodyHandlers.ofString());
  }
}
