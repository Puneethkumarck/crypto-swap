package com.cryptoswap.venue.application.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.venue.test.FullContextIntegrationTest;
import com.cryptoswap.venue.test.WireMockHolder;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubs;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;

// ADR-0018: the actuator answers on its own port, which the ingress never reaches, and is refused
// on the application port like any path outside ADR-0017's lists. Both ports are chosen at start-up
// (ADR-0016), so this is real HTTP, not MockMvc, which starts no management server.
@SpringBootTest(webEnvironment = RANDOM_PORT)
class ManagementPortIntegrationTest extends FullContextIntegrationTest {

  private static final List<String> ACTUATOR_PATHS = List.of("/actuator/health", "/actuator/health/liveness",
    "/actuator/health/readiness", "/actuator/prometheus");

  private final int serverPort;
  private final int managementPort;
  private final BinanceStubs binance;

  @Autowired
  ManagementPortIntegrationTest(ObjectMapper objectMapper, @LocalServerPort int serverPort,
    @LocalManagementPort int managementPort) {
    super(objectMapper);
    this.serverPort = serverPort;
    this.managementPort = managementPort;
    this.binance = new BinanceStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldListenOnTwoPorts() {
    assertThat(managementPort).isPositive().isNotEqualTo(serverPort);
  }

  @Test
  void shouldAnswerTheProbesAndTheScrapeOnTheManagementPort() throws Exception {
    // when
    var statuses = ACTUATOR_PATHS.stream().map(path -> statusOf(managementPort, path)).toList();

    // then
    assertThat(statuses).containsExactly(200, 200, 200, 200);
  }

  @Test
  void shouldRefuseTheActuatorOnTheApplicationPort() {
    // when
    var statuses = ACTUATOR_PATHS.stream().map(path -> statusOf(serverPort, path)).toList();

    // then
    assertThat(statuses).containsExactly(403, 403, 403, 403);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/v1/quotes", "/actuator/other", "/"})
  void shouldRefuseEveryOtherPathOnTheManagementPort(String path) {
    // when
    var status = statusOf(managementPort, path);

    // then
    assertThat(status).isEqualTo(403);
  }

  // ADR-0017 admits /internal/v1/** on whatever port a request arrives; the management server maps
  // no such route, so it finds no handler there and the Venue is not asked.
  @Test
  void shouldServeNoQuoteOnTheManagementPort() {
    // given
    binance.stubEveryMarket();

    // when
    var status = statusOf(managementPort, "/internal/v1/quotes?send=BTC&receive=ETH");

    // then
    assertThat(status).isEqualTo(404);
    assertThat(WireMockHolder.server().getAllServeEvents()).isEmpty();
  }

  private static int statusOf(int port, String path) {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
    try (var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
      return http.send(request, BodyHandlers.discarding()).statusCode();
    } catch (IOException e) {
      throw new IllegalStateException("No answer from " + request.uri(), e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted calling " + request.uri(), e);
    }
  }
}
