package com.cryptoswap.custody.application.controller.webhook;

import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.SIGNATURE_HEADER;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.sign;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.transferNotification;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.test.RestControllerAbstractTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import com.cryptoswap.custody.test.stubs.bitgo.GetTransferCall;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// How the webhook route answers the custody vendor. The deposits it records and publishes are
// covered by DepositNotificationBusinessTest.
class BitGoWebhookControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String PATH = "/webhooks/bitgo/transfers";
  private static final GetTransferCall ETH_CALL = new GetTransferCall(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID);
  private static final String REPLACEMENT_ID = "7c3e0a2f1d9b8c7e6f5a4b3c2d1e0f9a";
  private static final String REPLACEMENT_HASH = "0x3333333333333333333333333333333333333333333333333333333333333333";
  private static final ApiError UNAVAILABLE = new ApiError("CSW-CUS-0006", "Service Unavailable",
    "A service custody-service depends on is unavailable; try again later",
    new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0006", Map.of()));

  private final BitGoStubs bitGo;

  @Autowired
  BitGoWebhookControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper, mockMvc);
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldRefuseAWebhookSignedWithAnotherSecretWithoutCallingTheVendor() throws Exception {
    // given
    var body = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");
    var expected = new ApiError("CSW-CUS-0007", "Unauthorized", "The webhook's signature is missing or not valid",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0007", Map.of()));

    // when
    var result = deliver(body, sign(body, "a-forger's-secret"));

    // then
    assertApiError(result, 401, expected);
    assertThat(bitGo.getTransferRequests()).isZero();
  }

  @Test
  void shouldRefuseAWebhookWithoutASignature() throws Exception {
    // given
    var body = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");

    // when
    var result = mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(401);
    assertThat(read(result, ApiError.class).code()).isEqualTo("CSW-CUS-0007");
  }

  @Test
  void shouldRefuseAnEmptyUnsignedDelivery() throws Exception {
    // when
    var result = mockMvc.perform(post(PATH)).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(401);
  }

  @Test
  void shouldRefuseABodyLargerThanANotificationCanBeBeforeCheckingIt() throws Exception {
    // given
    var body = "x".repeat(BitGoWebhookController.MAX_BODY + 1);
    var expected = new ApiError("CSW-CUS-0001", "Bad Request", "The webhook's body is larger than 65536 bytes",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0001", Map.of()));

    // when
    var result = deliver(body, sign(body));

    // then
    assertApiError(result, 400, expected);
    assertThat(bitGo.getTransferRequests()).isZero();
  }

  @Test
  void shouldRefuseASignedWebhookNamingAMalformedTransfer() throws Exception {
    // given
    var body = transferNotification(ETH_WALLET_ID, ETH_COIN, "../../wallet", SOME_TX_HASH, "confirmed");
    var expected = new ApiError("CSW-CUS-0001", "Bad Request",
      "The webhook names a transfer ID that is not 32 lowercase hex characters",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0001", Map.of()));

    // when
    var result = deliver(body, sign(body));

    // then
    assertApiError(result, 400, expected);
    assertThat(bitGo.getTransferRequests()).isZero();
  }

  @Test
  void shouldAcknowledgeASignedWebhookAboutNoWalletOfOursWithoutCallingTheVendor() throws Exception {
    // given
    var body = transferNotification("ffffffffffffffffffffffffffffffff", ETH_COIN, SOME_TRANSFER_ID, SOME_TX_HASH,
      "confirmed");

    // when
    var result = deliver(body, sign(body));

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(bitGo.getTransferRequests()).isZero();
  }

  @Test
  void shouldAnswerUnavailableWhenTheVendorCannotReportTheTransfer() throws Exception {
    // given
    var body = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");
    bitGo.stubGetTransfer(ETH_CALL, HttpStatus.SERVICE_UNAVAILABLE);
    var expected = new ApiError("CSW-CUS-0006", "Service Unavailable",
      "A service custody-service depends on is unavailable; try again later",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0006", Map.of()));

    // when
    var result = deliver(body, sign(body));

    // then
    assertApiError(result, 503, expected);
  }

  // ADR-0019: an answer we cannot use (a body that cannot be read, the transfer's ID missing, a redirect) is
  // unavailable, so BitGo delivers the webhook again.
  @ParameterizedTest
  @CsvSource({"200, not json", "200, {}", "302, ''"})
  void shouldAnswerUnavailableWhenTheVendorsTransferCannotBeUsed(int status, String answer) throws Exception {
    // given
    var body = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");
    bitGo.stubGetTransferAnswering(ETH_CALL, HttpStatus.valueOf(status), answer);

    // when
    var result = deliver(body, sign(body));

    // then
    assertApiError(result, 503, UNAVAILABLE);
  }

  @ParameterizedTest
  @CsvSource({"200, not json", "200, null", "302, ''"})
  void shouldAnswerUnavailableWhenTheReplacementOfASendCannotBeUsed(int status, String answer) throws Exception {
    // given
    var body = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_TRANSFER_ID, SOME_TX_HASH, "replaced");
    bitGo.stubGetTransfer(ETH_CALL, BitGoStubs.replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH,
      null, REPLACEMENT_ID, REPLACEMENT_HASH));
    bitGo.stubGetTransferAnswering(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID),
      HttpStatus.valueOf(status), answer);

    // when
    var result = deliver(body, sign(body));

    // then
    assertApiError(result, 503, UNAVAILABLE);
  }

  @Test
  void shouldAnswerASanitisedFailureWhenTheVendorRefusesUs() throws Exception {
    // given
    var body = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");
    bitGo.stubGetTransfer(ETH_CALL, HttpStatus.NOT_FOUND);

    // when
    var result = deliver(body, sign(body));

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(500);
    assertThat(read(result, ApiError.class).code()).isEqualTo("CSW-CUS-0004");
    assertThat(result.getResponse().getContentAsString()).doesNotContainIgnoringCase("bitgo")
      .doesNotContain("transfer not found");
  }

  @Test
  void shouldAcknowledgeATransferThatIsNotADeposit() throws Exception {
    // given
    var body = transferNotification(ETH_WALLET_ID, ETH_COIN, SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");
    bitGo.stubGetTransfer(ETH_CALL, BitGoStubs.transfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 4,
      "failed", BitGoStubs.RECEIVE, List.of()));

    // when
    var result = deliver(body, sign(body));

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString()).isEmpty();
  }

  private MvcResult deliver(String body, String signature) throws Exception {
    return mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
      .header(SIGNATURE_HEADER, signature)
      .content(body)).andReturn();
  }
}
