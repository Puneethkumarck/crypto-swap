package com.cryptoswap.exchange.application.config;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.cryptoswap.exchange.test.FullContextIntegrationTest;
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
// on the application port like any path outside the admitted lists. Both ports are chosen at
// start-up (ADR-0016), so this is real HTTP, not MockMvc, which starts no management server.
@SpringBootTest(webEnvironment = RANDOM_PORT)
class ManagementPortIntegrationTest extends FullContextIntegrationTest {

  private static final List<String> ACTUATOR_PATHS = List.of("/actuator/health", "/actuator/health/liveness",
    "/actuator/health/readiness", "/actuator/prometheus");

  private final int serverPort;
  private final int managementPort;

  @Autowired
  ManagementPortIntegrationTest(ObjectMapper objectMapper, @LocalServerPort int serverPort,
    @LocalManagementPort int managementPort) {
    super(objectMapper);
    this.serverPort = serverPort;
    this.managementPort = managementPort;
  }

  @Test
  void shouldListenOnTwoPorts() {
    assertThat(managementPort).isPositive().isNotEqualTo(serverPort);
  }

  @Test
  void shouldAnswerTheProbesAndTheScrapeOnTheManagementPort() {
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
    assertThat(statuses).containsExactly(401, 401, 401, 401);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/v1/estimates", "/actuator/other", "/"})
  void shouldRefuseEveryOtherPathOnTheManagementPort(String path) {
    // when
    var status = statusOf(managementPort, path);

    // then
    assertThat(status).isEqualTo(401);
  }

  // The guest routes are admitted on whatever port a request arrives; the management server maps
  // none, so it finds no handler there and venue-service is not asked.
  @Test
  void shouldServeNoEstimateOnTheManagementPort() {
    // given
    venueService.stubQuote(BTC_ETH_QUOTE);

    // when
    var status = statusOf(managementPort, "/v1/guest/estimates?send=BTC&receive=ETH&side=SEND&amount=0.5");

    // then
    assertThat(status).isEqualTo(404);
    assertThat(venueService.quoteQueries()).isZero();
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
