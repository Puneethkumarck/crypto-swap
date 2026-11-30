package com.cryptoswap.venue.application.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.venue.test.TestcontainersConfiguration;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

// ADR-0017: venue-service serves internal routes only, admitted without a credential, and refuses
// every other path. Adding or widening a route changes the pinned list below.
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class InternalRoutesIntegrationTest {

  private static final Set<String> PUBLIC_ROUTES = Set.of();
  private static final Set<String> INTERNAL_ROUTES = Set.of("/internal/v1/quotes");
  // Spring's error page is mapped by the framework; it is refused like any path outside the lists.
  private static final String ERROR_PAGE = "/error";

  private final RequestMappingHandlerMapping handlerMapping;
  private final String serviceUrl;
  private final BinanceStubs binance = new BinanceStubs(WireMockHolder.server());

  @Autowired
  InternalRoutesIntegrationTest(@Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping,
    @LocalServerPort int port) {
    this.handlerMapping = handlerMapping;
    this.serviceUrl = "http://localhost:" + port;
  }

  @DynamicPropertySource
  static void vendorUrls(DynamicPropertyRegistry registry) {
    registry.add("application.binance.base-url", () -> WireMockHolder.server().baseUrl());
  }

  @BeforeEach
  void resetStubs() {
    WireMockHolder.server().resetAll();
  }

  @Test
  void shouldMapOnlyThePinnedRoutes() {
    // when
    var mapped = handlerMapping.getHandlerMethods().keySet().stream()
      .flatMap(info -> info.getPatternValues().stream())
      .collect(Collectors.toSet());

    // then
    var expected = new HashSet<String>();
    expected.addAll(PUBLIC_ROUTES);
    expected.addAll(INTERNAL_ROUTES);
    expected.add(ERROR_PAGE);
    assertThat(PUBLIC_ROUTES).isEmpty();
    assertThat(INTERNAL_ROUTES).allSatisfy(route -> assertThat(route).startsWith("/internal/v1/"));
    assertThat(mapped).containsExactlyInAnyOrderElementsOf(expected);
  }

  @Test
  void shouldAdmitAnInternalRouteWithoutACredential() throws Exception {
    // given
    binance.stubEveryMarket();

    // when
    var status = statusOf("/internal/v1/quotes?send=ETH&receive=USDT");

    // then
    assertThat(status).isEqualTo(200);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/actuator/health", "/actuator/prometheus", ERROR_PAGE, "/v1/quotes?send=ETH&receive=USDT",
    "/internal/quotes?send=ETH&receive=USDT", "/internal/v2/quotes?send=ETH&receive=USDT", "/"})
  void shouldRefuseEveryOtherPathWithoutCallingTheVenue(String path) throws Exception {
    // given
    binance.stubEveryMarket();

    // when
    var status = statusOf(path);

    // then
    assertThat(status).isEqualTo(403);
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  private int statusOf(String path) throws Exception {
    var request = HttpRequest.newBuilder(URI.create(serviceUrl + path)).GET().build();
    try (var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
      return client.send(request, BodyHandlers.discarding()).statusCode();
    }
  }
}
