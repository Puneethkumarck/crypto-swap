package com.cryptoswap.venue.application.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.venue.test.RestControllerAbstractTest;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import tools.jackson.databind.ObjectMapper;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class InternalRoutesIntegrationTest extends RestControllerAbstractTest {

  private static final Set<String> PUBLIC_ROUTES = Set.of();
  private static final Set<String> INTERNAL_ROUTES = Set.of("/internal/v1/quotes", "/internal/v1/funding-addresses");
  private static final String ERROR_PAGE = "/error";

  private final RequestMappingHandlerMapping handlerMapping;
  private final BinanceStubs binance;

  @Autowired
  InternalRoutesIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping) {
    super(objectMapper, mockMvc);
    this.handlerMapping = handlerMapping;
    this.binance = new BinanceStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldMapOnlyThePinnedRoutes() {
    // given
    var expected = new HashSet<String>();
    expected.addAll(PUBLIC_ROUTES);
    expected.addAll(INTERNAL_ROUTES);
    expected.add(ERROR_PAGE);

    // when
    var mapped = handlerMapping.getHandlerMethods().keySet().stream()
      .flatMap(info -> info.getPatternValues().stream())
      .collect(Collectors.toSet());

    // then
    assertThat(PUBLIC_ROUTES).isEmpty();
    assertThat(INTERNAL_ROUTES).allSatisfy(route -> assertThat(route).startsWith("/internal/v1/"));
    assertThat(mapped).containsExactlyInAnyOrderElementsOf(expected);
  }

  @Test
  void shouldAdmitAnInternalRouteWithoutACredential() throws Exception {
    // given
    binance.stubEveryMarket();

    // when
    var mvcResult = perform(get("/internal/v1/quotes").param("send", "ETH").param("receive", "USDT"));

    // then
    assertThat(mvcResult.getResponse().getStatus()).isEqualTo(HttpStatus.OK.value());
  }

  @ParameterizedTest
  @ValueSource(strings = {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness",
    "/actuator/prometheus", ERROR_PAGE, "/v1/quotes", "/internal/quotes",
    "/internal/v2/quotes", "/"})
  void shouldRefuseEveryPathOutsideTheInternalRoutesWithoutCallingTheVenue(String path) throws Exception {
    // given
    binance.stubEveryMarket();

    // when
    var mvcResult = perform(get(path).param("send", "ETH").param("receive", "USDT"));

    // then
    assertForbidden(mvcResult);
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  @Test
  void shouldAnswerNotFoundForAnUnmappedInternalPathWithoutCallingTheVenue() throws Exception {
    // given
    binance.stubEveryMarket();

    // when
    var mvcResult = perform(get("/internal/v1/other").param("send", "ETH").param("receive", "USDT"));

    // then
    assertApiError(mvcResult, HttpStatus.NOT_FOUND, "CSW-VEN-0005", "No static resource internal/v1/other.");
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }
}
