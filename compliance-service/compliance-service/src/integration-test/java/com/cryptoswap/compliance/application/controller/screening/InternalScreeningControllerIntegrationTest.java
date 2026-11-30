package com.cryptoswap.compliance.application.controller.screening;

import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.compliance.api.model.RecipientAddressScreeningFixtures.recipientAddressScreeningRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.Asset;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.InvalidRecipientAddressScreeningRequestProvider;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.application.controller.ErrorCodes;
import com.cryptoswap.compliance.domain.screening.ComplianceRecordRepository;
import com.cryptoswap.compliance.test.RestControllerAbstractTest;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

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
    var request = recipientAddressScreeningRequestBuilder().exchangeId(UUID.randomUUID()).asset(Asset.USDC).build();
    diditStubs.stubWalletScreening(new WalletScreeningRequest(SOME_ETH_ADDRESS, "ETH"),
      WalletScreeningAnswer.screened(sanctionsHit, severity));
    var expected = new Answer(200, Map.of("exchangeId", request.exchangeId().toString(), "decision",
      decision.name()));

    // when
    var result = screen(objectMapper.writeValueAsString(request));

    // then
    assertThat(new Answer(result.getResponse().getStatus(), responseReader.read(result, Map.class)))
      .usingRecursiveComparison().isEqualTo(expected);
    assertThat(responseReader.read(result, ScreeningDecisionResponse.class)).usingRecursiveComparison()
      .isEqualTo(new ScreeningDecisionResponse(request.exchangeId(), decision));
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
    assertNothingScreenedFor(request.exchangeId());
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

  private MvcResult screen(String body) throws Exception {
    return mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
  }

  private void assertNothingScreenedFor(UUID exchangeId) {
    diditStubs.verifyNoWalletScreeningCalls();
    if (exchangeId != null) {
      assertThat(complianceRecord.findByExchangeId(exchangeId)).isEmpty();
    }
  }
}
