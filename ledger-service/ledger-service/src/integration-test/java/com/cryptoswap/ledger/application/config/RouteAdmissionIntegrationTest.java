package com.cryptoswap.ledger.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.ledger.application.controller.ErrorCodes;
import com.cryptoswap.ledger.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

// ADR-0017: the internal routes answer with no credential, and a path outside the admitted lists, the actuator
// among them (ADR-0018), is refused before it reaches a controller.
class RouteAdmissionIntegrationTest extends RestControllerAbstractTest {

  private static final String BALANCES_PATH = "/internal/v1/balances";
  private static final String POSTINGS_PATH = "/internal/v1/exchanges/{exchangeId}/postings";

  private final RequestMappingHandlerMapping handlerMapping;

  @Autowired
  RouteAdmissionIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping) {
    super(objectMapper, mockMvc);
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
    assertThat(actual).containsExactlyInAnyOrder("[GET] " + BALANCES_PATH, "[GET] " + POSTINGS_PATH);
  }

  @ParameterizedTest
  @ValueSource(strings = {BALANCES_PATH, "/internal/v1/exchanges/0b6f2d1e-5a7c-4e3b-9f10-7c2a4d8e6b31/postings"})
  void shouldAnswerTheInternalRoutesWithoutACredential(String path) throws Exception {
    // when
    var result = mockMvc.perform(get(path)).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "/v1/balances",
    "/internal",
    "/internal/balances",
    "/internalx/v1/balances",
    "/internal/v10/balances",
    "/internal/v2/balances",
    "/v1/exchanges/0b6f2d1e-5a7c-4e3b-9f10-7c2a4d8e6b31/postings",
    "/v1/guest/estimates",
    "/webhooks/vendor/events",
    "/",
    "/error",
    "/actuator",
    "/actuator/health",
    "/actuator/health/liveness",
    "/actuator/health/readiness",
    "/actuator/info",
    "/actuator/env",
    "/actuator/prometheus"})
  void shouldRefuseAReadOutsideTheAdmittedLists(String path) throws Exception {
    // when
    var result = mockMvc.perform(get(path)).andReturn();

    // then
    assertNotAdmitted(result);
  }

  private void assertNotAdmitted(MvcResult result) throws Exception {
    assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
  }
}
