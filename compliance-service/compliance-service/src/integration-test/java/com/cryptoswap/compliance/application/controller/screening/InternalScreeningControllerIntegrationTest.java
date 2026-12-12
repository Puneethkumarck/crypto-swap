package com.cryptoswap.compliance.application.controller.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_BTC_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.recipientAddressScreeningRequestBuilder;
import static com.cryptoswap.compliance.test.fixtures.AddressScreeningFixtures.addressScreeningBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.InvalidRecipientAddressScreeningRequestProvider;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.application.controller.ErrorCodes;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.domain.screening.model.core.AddressScreening;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.test.RestControllerAbstractTest;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import tools.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@ExtendWith(OutputCaptureExtension.class)
class InternalScreeningControllerIntegrationTest extends RestControllerAbstractTest {

  private static final String PATH = "/internal/v1/screenings/recipient-address";

  private final ComplianceRecordRepository complianceRecord;

  @Autowired
  InternalScreeningControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    ComplianceRecordRepository complianceRecord) {
    super(objectMapper, mockMvc);
    this.complianceRecord = complianceRecord;
  }

  @ParameterizedTest
  @CsvSource({"false, LOW, PROCEED", "true, LOW, REFUSE"})
  void shouldAnswerWithTheDecisionOnly(boolean sanctionsHit, String severity, Decision decision) throws Exception {
    // given
    var request = recipientAddressScreeningRequestBuilder().exchangeId(UUID.randomUUID())
      .reference(UUID.randomUUID() + ":RECIPIENT_ADDRESS").asset(Asset.USDC).build();
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH"),
      WalletScreeningAnswer.screened(sanctionsHit, severity));
    var expected = new Answer(200, answerBody(request.exchangeId(), decision.name(), null));

    // when
    var result = screen(objectMapper.writeValueAsString(request));

    // then
    assertThat(new Answer(result.getResponse().getStatus(), responseReader.read(result, Map.class)))
      .usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldAnswerFromAClearResultEvenWhenALaterScreeningWasUnavailable() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var clear = addressScreeningBuilder().exchangeId(exchangeId).reference(exchangeId + ":RECIPIENT_ADDRESS")
      .result(ScreeningResult.CLEAR)
      .decision(com.cryptoswap.compliance.domain.screening.model.core.Decision.PROCEED).build();
    complianceRecord.save(clear);
    complianceRecord.save(addressScreeningBuilder().exchangeId(exchangeId).reference(exchangeId + ":RECIPIENT_ADDRESS")
      .result(ScreeningResult.UNAVAILABLE)
      .screenedAt(clear.screenedAt().plusSeconds(5)).build());
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":RECIPIENT_ADDRESS").build();

    // when
    var result = screen(objectMapper.writeValueAsString(request));

    // then
    assertThat(new Answer(result.getResponse().getStatus(), responseReader.read(result, Map.class)))
      .usingRecursiveComparison()
      .isEqualTo(new Answer(200, answerBody(exchangeId, "PROCEED", null)));
    diditStubs.verifyNoWalletScreeningCalls();
  }

  @Test
  void shouldRefuseAReferenceOnRecordForAnAddressThatDiffersOnlyInLetterCase() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var upperCase = SOME_BTC_ADDRESS.toUpperCase(Locale.ROOT);
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_BTC_ADDRESS, "BTC"),
      WalletScreeningAnswer.screened(false, "LOW"));
    var lowerCaseRequest = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":RECIPIENT_ADDRESS").asset(Asset.BTC)
      .address(SOME_BTC_ADDRESS).build();
    screen(objectMapper.writeValueAsString(lowerCaseRequest));
    var upperCaseRequest = lowerCaseRequest.toBuilder().address(upperCase).build();

    // when
    var result = screen(objectMapper.writeValueAsString(upperCaseRequest));

    // then
    assertThat(List.of(result.getResponse().getStatus(), responseReader.read(result, Map.class).get("code"),
      complianceRecord.findByExchangeId(exchangeId).size()))
      .isEqualTo(List.of(422, "CSW-CMP-0008", 1));
    diditStubs.verifyWalletScreeningCalls(1, new WalletScreeningRequest(SOME_BTC_ADDRESS, "BTC"));
  }

  @Test
  void shouldScreenAnAddressForAnUnassignedDepositAndRecordItUnderTheDeposit() throws Exception {
    // given
    var depositId = UUID.randomUUID();
    var request = RecipientAddressScreeningRequest.forUnassignedDeposit(depositId, Asset.BTC, SOME_BTC_ADDRESS,
      depositId + ":RETURN_DESTINATION:U0123456789abcdef");
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_BTC_ADDRESS, "BTC"),
      WalletScreeningAnswer.screened(true, "CRITICAL"));
    var expected = new Answer(200, answerBody(null, "REFUSE", depositId));

    // when
    var result = screen(objectMapper.writeValueAsString(request));

    // then
    assertThat(new Answer(result.getResponse().getStatus(), responseReader.read(result, Map.class)))
      .usingRecursiveComparison().isEqualTo(expected);
    assertThat(complianceRecord.findFirstSettled(request.reference())).get()
      .extracting(AddressScreening::unassignedDepositId, AddressScreening::exchangeId)
      .containsExactly(depositId, null);
  }

  @Test
  void shouldRefuseAReferenceOfAnUnassignedDepositReusedForAnotherDepositOrAnExchange() throws Exception {
    // given
    var depositId = UUID.randomUUID();
    var request = RecipientAddressScreeningRequest.forUnassignedDeposit(depositId, Asset.BTC, SOME_BTC_ADDRESS,
      depositId + ":RETURN_DESTINATION:U0123456789abcdef");
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_BTC_ADDRESS, "BTC"),
      WalletScreeningAnswer.screened(false, "LOW"));
    screen(objectMapper.writeValueAsString(request));

    // when
    var forAnotherDeposit = screen(objectMapper.writeValueAsString(request.toBuilder()
      .unassignedDepositId(UUID.randomUUID()).build()));
    var forAnExchange = screen(objectMapper.writeValueAsString(request.toBuilder().unassignedDepositId(null)
      .exchangeId(UUID.randomUUID()).build()));

    // then
    assertThat(List.of(forAnotherDeposit.getResponse().getStatus(), forAnExchange.getResponse().getStatus()))
      .containsExactly(422, 422);
    diditStubs.verifyWalletScreeningCalls(1, new WalletScreeningRequest(SOME_BTC_ADDRESS, "BTC"));
  }

  @Test
  void shouldScreenTheSameAddressAgainUnderANewReference() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH");
    diditStubs.stubWalletScreening(didit, WalletScreeningAnswer.screened(false, "LOW"));
    var first = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":REFUND_ADDRESS:CREATION").build();
    screen(objectMapper.writeValueAsString(first));

    // when
    screen(objectMapper.writeValueAsString(first.toBuilder()
      .reference(exchangeId + ":REFUND_ADDRESS:G0123456789abcdef").build()));

    // then
    assertThat(complianceRecord.findByExchangeId(exchangeId)).extracting(AddressScreening::reference)
      .containsExactly(exchangeId + ":REFUND_ADDRESS:CREATION", exchangeId + ":REFUND_ADDRESS:G0123456789abcdef");
    diditStubs.verifyWalletScreeningCalls(2, didit);
  }

  @Test
  void shouldRefuseAndRecordUnavailableWhenDiditLimitsUs() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH"),
      HttpStatus.TOO_MANY_REQUESTS);
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":RECIPIENT_ADDRESS").build();
    var expected = addressScreeningBuilder().exchangeId(exchangeId).reference(exchangeId + ":RECIPIENT_ADDRESS")
      .result(ScreeningResult.UNAVAILABLE).build();

    // when
    var result = screen(objectMapper.writeValueAsString(request));

    // then
    assertThat(new Answer(result.getResponse().getStatus(), responseReader.read(result, Map.class)))
      .usingRecursiveComparison()
      .isEqualTo(new Answer(200, answerBody(exchangeId, "REFUSE", null)));
    assertThat(complianceRecord.findByExchangeId(exchangeId)).usingRecursiveComparison()
      .ignoringFields("id", "publicId", "screenedAt").isEqualTo(List.of(expected));
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"UNAUTHORIZED", "FORBIDDEN", "BAD_REQUEST"})
  void shouldAnswerASanitisedServerErrorAndRecordNothingWhenDiditRefusesOurRequest(HttpStatus status,
    CapturedOutput output) throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var didit = new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH");
    diditStubs.stubWalletScreening(didit, status);
    var request = recipientAddressScreeningRequestBuilder().exchangeId(exchangeId)
      .reference(exchangeId + ":RECIPIENT_ADDRESS").build();

    // when
    var result = screen(objectMapper.writeValueAsString(request));

    // then
    assertApiError(result, HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SCREENING_PROVIDER_REFUSED,
      "Internal Server Error");
    assertThat(complianceRecord.findByExchangeId(exchangeId)).isEmpty();
    diditStubs.verifyWalletScreeningCalls(1, didit);
    assertThat(output.getOut())
      .contains("ERROR")
      .contains("Screening provider refused our request")
      .doesNotContain(DiditStubs.API_KEY);
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidRecipientAddressScreeningRequestProvider.class)
  void shouldRefuseAnInvalidRequestWithoutScreeningIt(RecipientAddressScreeningRequest request, String field,
    String message) throws Exception {
    // when
    var result = screen(objectMapper.writeValueAsString(request));

    // then
    assertApiError(result, HttpStatus.BAD_REQUEST, ErrorCodes.INVALID_REQUEST, "The request is invalid",
      Map.of(field, List.of(message)));
    assertNothingScreenedFor(SOME_EXCHANGE_ID);
  }

  @Test
  void shouldRefuseAnUnknownAssetWithoutScreeningIt() throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    var body = """
      {"exchangeId": "%s", "asset": "DOGE", "address": "%s"}
      """.formatted(exchangeId, SOME_ETH_ADDRESS);

    // when
    var result = screen(body);

    // then
    assertBadRequestApiError(result, ErrorCodes.INVALID_REQUEST, "The request body cannot be read");
    assertNothingScreenedFor(exchangeId);
  }

  @Test
  void shouldAnswerAWrongMethodWithItsOwnCode() throws Exception {
    // when
    var result = mockMvc.perform(get(PATH)).andReturn();

    // then
    assertApiError(result, HttpStatus.METHOD_NOT_ALLOWED, ErrorCodes.METHOD_NOT_ALLOWED, "Method Not Allowed");
  }

  @Test
  void shouldAnswerAnUnknownInternalRouteWithItsOwnCode() throws Exception {
    // when
    var result = mockMvc.perform(get("/internal/v1/unknown")).andReturn();

    // then
    assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.ROUTE_NOT_FOUND, "Not Found");
  }

  @Test
  void shouldAnswerAWrongMediaTypeWithItsOwnCode() throws Exception {
    // when
    var result = mockMvc.perform(post(PATH).contentType(MediaType.TEXT_PLAIN).content("address")).andReturn();

    // then
    assertApiError(result, HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCodes.UNSUPPORTED_MEDIA_TYPE,
      "Unsupported Media Type");
  }

  private record Answer(int status, Map<?, ?> body) {
  }

  private static Map<String, @Nullable String> answerBody(@Nullable UUID exchangeId, String decision,
    @Nullable UUID unassignedDepositId) {
    var body = new HashMap<String, @Nullable String>();
    body.put("exchangeId", exchangeId == null ? null : exchangeId.toString());
    body.put("decision", decision);
    body.put("unassignedDepositId", unassignedDepositId == null ? null : unassignedDepositId.toString());
    return body;
  }

  private MvcResult screen(String body) throws Exception {
    return mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
  }

  private void assertNothingScreenedFor(UUID exchangeId) {
    diditStubs.verifyNoWalletScreeningCalls();
    assertThat(complianceRecord.findByExchangeId(exchangeId)).isEmpty();
  }
}
