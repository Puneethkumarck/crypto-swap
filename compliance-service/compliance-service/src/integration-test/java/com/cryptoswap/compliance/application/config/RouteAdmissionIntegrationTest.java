package com.cryptoswap.compliance.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.WalletScreeningRequest;
import tools.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

// ADR-0017: the internal route answers with no credential, and a path outside the admitted lists
// is refused before it reaches a controller.
@AutoConfigureMockMvc
class RouteAdmissionIntegrationTest extends FullContextIntegrationTest {

  private static final String INTERNAL_PATH = "/internal/v1/screenings/recipient-address";
  private static final String ADDRESS = "0x94f1b9b64e2932f6a2db338f616844400cd58e8a";
  private static final HttpAnswer NOT_ADMITTED = new HttpAnswer(401, new ApiError("CSW-CMP-0002", "UNAUTHORIZED",
    "The caller is not admitted", null));

  private record HttpAnswer(int status, ApiError body) {
  }

  private final MockMvc mockMvc;
  private final RequestMappingHandlerMapping handlerMapping;

  @Autowired
  RouteAdmissionIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping) {
    super(objectMapper);
    this.mockMvc = mockMvc;
    this.handlerMapping = handlerMapping;
  }

  @Test
  void shouldServeEveryOwnControllerRouteUnderTheInternalPrefix() {
    // when
    var actual = new ArrayList<String>();
    handlerMapping.getHandlerMethods().forEach((info, handler) -> {
      if (handler.getBeanType().getPackageName().startsWith("com.cryptoswap.")) {
        info.getPatternValues().forEach(path -> actual.add(info.getMethodsCondition().getMethods() + " " + path));
      }
    });

    // then
    assertThat(actual).containsExactly("[POST] " + INTERNAL_PATH);
  }

  @Test
  void shouldAnswerTheInternalRouteWithoutACredential() throws Exception {
    // given
    diditStubs.stubWalletScreening(new WalletScreeningRequest(ADDRESS, "ETH"),
      WalletScreeningAnswer.screened(false, "LOW"));

    // when
    var result = mockMvc.perform(post(INTERNAL_PATH).contentType(MediaType.APPLICATION_JSON).content(body()))
      .andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "/v1/screenings/recipient-address",
    "/internal",
    "/internal/screenings/recipient-address",
    "/internalx/v1/screenings/recipient-address",
    "/internal/v10/screenings/recipient-address",
    "/internal/v2/screenings/recipient-address",
    "/v1/guest/estimates",
    "/webhooks/vendor/events"})
  void shouldRefuseAScreeningOutsideTheAdmittedLists(String path) throws Exception {
    // when
    var result = mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body())).andReturn();

    // then
    assertThat(answerOf(result)).usingRecursiveComparison().isEqualTo(NOT_ADMITTED);
    diditStubs.verifyNoWalletScreeningCalls();
  }

  @ParameterizedTest
  @ValueSource(strings = {"/", "/error", "/actuator", "/actuator/env", "/actuator/prometheus",
    "/actuator/health/liveness"})
  void shouldRefuseAReadOutsideTheAdmittedLists(String path) throws Exception {
    // when
    var result = mockMvc.perform(get(path)).andReturn();

    // then
    assertThat(answerOf(result)).usingRecursiveComparison().isEqualTo(NOT_ADMITTED);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/actuator/health", "/actuator/info"})
  void shouldReportHealthWithoutACredential(String path) throws Exception {
    // when
    var result = mockMvc.perform(get(path)).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
  }

  private static String body() {
    return """
      {"exchangeId": "%s", "asset": "ETH", "address": "%s"}
      """.formatted(UUID.randomUUID(), ADDRESS);
  }

  private HttpAnswer answerOf(MvcResult result) throws Exception {
    return new HttpAnswer(result.getResponse().getStatus(),
      objectMapper.readValue(result.getResponse().getContentAsString(), ApiError.class));
  }
}
