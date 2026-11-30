package com.cryptoswap.compliance.application.controller.screening;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import com.cryptoswap.compliance.test.TestCallerAdmission;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import tools.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@AutoConfigureMockMvc
class RecipientAddressScreeningControllerIntegrationTest extends FullContextIntegrationTest {

  private static final String PATH = "/v1/screenings/recipient-address";
  private static final String ADDRESS = "0x94f1b9b64e2932f6a2db338f616844400cd58e8a";

  private record HttpAnswer<T>(int status, T body) {
  }

  private final MockMvc mockMvc;

  @Autowired
  RecipientAddressScreeningControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper);
    this.mockMvc = mockMvc;
  }

  @ParameterizedTest
  @CsvSource({"false, LOW, PROCEED", "true, LOW, REFUSE"})
  void shouldAnswerWithTheDecisionOnly(boolean sanctionsHit, String severity, Decision decision) throws Exception {
    // given
    var exchangeId = UUID.randomUUID();
    diditStubs.stubWalletScreening(new WalletScreeningRequest(ADDRESS, "ETH"),
      WalletScreeningAnswer.screened(sanctionsHit, severity));
    var body = """
      {"exchangeId": "%s", "asset": "USDC", "address": "%s"}
      """.formatted(exchangeId, ADDRESS);
    var expected = new HttpAnswer<>(200, Map.of("exchangeId", exchangeId.toString(), "decision", decision.name()));

    // when
    var result = admitted(body);

    // then
    assertThat(new HttpAnswer<>(result.getResponse().getStatus(), readMap(result)))
      .usingRecursiveComparison().isEqualTo(expected);
    assertThat(readAs(result, ScreeningDecisionResponse.class)).usingRecursiveComparison()
      .isEqualTo(new ScreeningDecisionResponse(exchangeId, decision));
  }

  @Test
  void shouldRefuseARequestWithMissingAndBlankFields() throws Exception {
    // given
    var body = """
      {"asset": "BTC", "address": " "}
      """;
    var expected = new HttpAnswer<>(400, new ApiError("CSW-CMP-0001", "BAD_REQUEST", "The request is invalid",
      new ApiError.Detail(null, Map.of(
        "address", List.of("must not be blank"),
        "exchangeId", List.of("must not be null")))));

    // when
    var result = admitted(body);

    // then
    assertThat(new HttpAnswer<>(result.getResponse().getStatus(), readAs(result, ApiError.class)))
      .usingRecursiveComparison().isEqualTo(expected);
    diditStubs.verifyNoWalletScreeningCalls();
  }

  @Test
  void shouldRefuseAnUnknownAsset() throws Exception {
    // given
    var body = """
      {"exchangeId": "%s", "asset": "DOGE", "address": "%s"}
      """.formatted(UUID.randomUUID(), ADDRESS);
    var expected = new HttpAnswer<>(400, new ApiError("CSW-CMP-0001", "BAD_REQUEST",
      "The request body cannot be read", null));

    // when
    var result = admitted(body);

    // then
    assertThat(new HttpAnswer<>(result.getResponse().getStatus(), readAs(result, ApiError.class)))
      .usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldRefuseACallerThatIsNotAdmitted() throws Exception {
    // given
    var body = """
      {"exchangeId": "%s", "asset": "ETH", "address": "%s"}
      """.formatted(UUID.randomUUID(), ADDRESS);
    var expected = new HttpAnswer<>(401, new ApiError("CSW-CMP-0002", "UNAUTHORIZED",
      "The caller is not admitted", null));

    // when
    var result = mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();

    // then
    assertThat(new HttpAnswer<>(result.getResponse().getStatus(), readAs(result, ApiError.class)))
      .usingRecursiveComparison().isEqualTo(expected);
    diditStubs.verifyNoWalletScreeningCalls();
  }

  @Test
  void shouldAnswerRequestErrorsWithTheirOwnStatus() throws Exception {
    // given
    var expected = List.of(
      new HttpAnswer<>(405, new ApiError("CSW-CMP-0001", "METHOD_NOT_ALLOWED", "Method Not Allowed", null)),
      new HttpAnswer<>(404, new ApiError("CSW-CMP-0001", "NOT_FOUND", "Not Found", null)),
      new HttpAnswer<>(415, new ApiError("CSW-CMP-0001", "UNSUPPORTED_MEDIA_TYPE", "Unsupported Media Type",
        null)));

    // when
    var results = List.of(
      mockMvc.perform(get(PATH).header(TestCallerAdmission.HEADER, TestCallerAdmission.ADMITTED)).andReturn(),
      mockMvc.perform(get("/v1/unknown").header(TestCallerAdmission.HEADER, TestCallerAdmission.ADMITTED))
        .andReturn(),
      mockMvc.perform(post(PATH).header(TestCallerAdmission.HEADER, TestCallerAdmission.ADMITTED)
        .contentType(MediaType.TEXT_PLAIN).content("address")).andReturn());

    // then
    var actual = new ArrayList<HttpAnswer<ApiError>>();
    for (var result : results) {
      actual.add(new HttpAnswer<>(result.getResponse().getStatus(), readAs(result, ApiError.class)));
    }
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldReportHealthWithoutAdmission() throws Exception {
    // when
    var result = mockMvc.perform(get("/actuator/health")).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
  }

  private MvcResult admitted(String body) throws Exception {
    return mockMvc.perform(post(PATH)
      .header(TestCallerAdmission.HEADER, TestCallerAdmission.ADMITTED)
      .contentType(MediaType.APPLICATION_JSON)
      .content(body)).andReturn();
  }

  private Map<?, ?> readMap(MvcResult result) throws Exception {
    return readAs(result, Map.class);
  }

  private <T> T readAs(MvcResult result, Class<T> type) throws Exception {
    return objectMapper.readValue(result.getResponse().getContentAsString(), type);
  }
}
