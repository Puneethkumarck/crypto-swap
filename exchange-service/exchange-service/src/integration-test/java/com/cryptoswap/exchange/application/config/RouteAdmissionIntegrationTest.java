package com.cryptoswap.exchange.application.config;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.test.RestControllerAbstractTest;
import tools.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

// ADR-0012: only the guest routes are public, and they take no credential. ADR-0017 admits
// /internal/v1/**, where exchange-service maps nothing yet. Every other path, the actuator
// (ADR-0018) and custody-service's webhook path among them, is refused before it reaches a
// controller. The routes exchange-service maps are pinned, so adding or widening one is a visible
// change.
class RouteAdmissionIntegrationTest extends RestControllerAbstractTest {

  private final RequestMappingHandlerMapping handlerMapping;

  @Autowired
  RouteAdmissionIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping) {
    super(objectMapper, mockMvc);
    this.handlerMapping = handlerMapping;
  }

  @Test
  void shouldMapOnlyThePinnedGuestRoutes() {
    // when
    var actual = new ArrayList<String>();
    handlerMapping.getHandlerMethods().forEach((info, handler) -> {
      if (handler.getBeanType().getPackageName().startsWith("com.cryptoswap.")) {
        info.getPatternValues().forEach(path -> actual.add(info.getMethodsCondition().getMethods() + " " + path));
      }
    });

    // then
    assertThat(actual).containsExactlyInAnyOrder("[GET] /v1/guest/assets", "[GET] /v1/guest/pairs",
      "[GET] /v1/guest/limits", "[GET] /v1/guest/estimates", "[POST] /v1/guest/exchanges",
      "[GET] /v1/guest/exchanges/{exchangeId}");
  }

  @Test
  void shouldPinTheAdmittedLists() {
    // when
    var admitted = List.of(SecurityConfiguration.PUBLIC_ROUTES, SecurityConfiguration.INTERNAL_ROUTES);

    // then
    assertThat(admitted).isEqualTo(List.of(List.of("/v1/guest/**"), List.of("/internal/v1/**")));
  }

  @Test
  void shouldAnswerAGuestRouteWithoutACredential() throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = mockMvc.perform(get("/v1/guest/estimates").param("send", "BTC").param("receive", "ETH")
      .param("side", "SEND").param("amount", "0.5")).andReturn();

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/v1/estimates", "/v1/guestx/estimates", "/v2/guest/estimates",
    "/guest/estimates", "/webhooks/bitgo/transfers", "/internal/estimates", "/", "/error", "/actuator",
    "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness", "/actuator/info",
    "/actuator/prometheus", "/v3/api-docs"})
  void shouldRefuseAPathOutsideTheAdmittedListsWithoutAskingTheVenue(String path) throws Exception {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var result = mockMvc.perform(get(path).param("send", "BTC").param("receive", "ETH").param("side", "SEND")
      .param("amount", "0.5")).andReturn();

    // then
    assertNotAdmitted(result);
    assertThat(venueService.quoteQueries()).isZero();
  }

  @Test
  void shouldRefuseAWebhookCall() throws Exception {
    // when
    var result = mockMvc.perform(post("/webhooks/bitgo/transfers").content("{}")).andReturn();

    // then
    assertNotAdmitted(result);
  }

  // The chain admits the whole of /internal/v1/** (ADR-0017); a path there that no controller maps
  // finds no handler.
  @Test
  void shouldAnswerNotFoundForAnUnmappedInternalPath() throws Exception {
    // when
    var result = mockMvc.perform(get("/internal/v1/quotes")).andReturn();

    // then
    assertApiError(result, HttpStatus.NOT_FOUND, ErrorCodes.ROUTE_NOT_FOUND, "No static resource internal/v1/quotes.");
  }

  @Test
  void shouldAnswerMethodNotAllowedForAWrongMethodOnAGuestRoute() throws Exception {
    // when
    var result = mockMvc.perform(post("/v1/guest/estimates")).andReturn();

    // then
    assertApiError(result, HttpStatus.METHOD_NOT_ALLOWED, ErrorCodes.METHOD_NOT_ALLOWED,
      "Method 'POST' is not supported.");
  }

  private void assertNotAdmitted(MvcResult result) throws Exception {
    assertApiError(result, HttpStatus.UNAUTHORIZED, ErrorCodes.NOT_ADMITTED, "The caller is not admitted");
  }
}
