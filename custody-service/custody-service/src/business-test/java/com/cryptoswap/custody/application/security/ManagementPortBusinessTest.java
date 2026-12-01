package com.cryptoswap.custody.application.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.BusinessTest;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;

// ADR-0018: the probes and the Prometheus scrape answer on the management port and are refused
// on the application port, like every other route outside ADR-0017's lists.
class ManagementPortBusinessTest extends BusinessTest {

  private static final List<String> ACTUATOR_PATHS = List.of("/actuator/health", "/actuator/health/liveness",
    "/actuator/health/readiness", "/actuator/info", "/actuator/prometheus");

  private record Answer(String path, int status) {
  }

  private final int managementPort;
  private final int applicationPort;

  @Autowired
  ManagementPortBusinessTest(@LocalServerPort int port, @LocalManagementPort int managementPort,
    ApplicationContext context, ObjectMapper objectMapper) {
    super(port, context, objectMapper);
    this.managementPort = managementPort;
    this.applicationPort = port;
  }

  @Test
  void shouldAnswerTheProbesAndTheScrapeOnTheManagementPort() throws Exception {
    // given
    var expected = ACTUATOR_PATHS.stream().map(path -> new Answer(path, 200)).toList();

    // when
    var actual = callAll(managementPort);

    // then
    assertThat(managementPort).isNotEqualTo(applicationPort);
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseTheActuatorOnTheApplicationPort() throws Exception {
    // given
    var expected = ACTUATOR_PATHS.stream().map(path -> new Answer(path, 403)).toList();

    // when
    var actual = callAll(applicationPort);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldServeNoInternalRouteOnTheManagementPort() throws Exception {
    // when
    Answer answer;
    try (var client = HttpClient.newHttpClient()) {
      answer = call(client, managementPort, "/internal/v1/deposit-address-pools/BTC");
    }

    // then
    assertThat(answer.status()).isNotEqualTo(200);
  }

  @Test
  void shouldExposeTheScrapeInPrometheusFormat() throws Exception {
    // when
    String body;
    try (var client = HttpClient.newHttpClient()) {
      var request = HttpRequest.newBuilder(URI.create("http://localhost:" + managementPort + "/actuator/prometheus"))
        .GET()
        .build();
      body = client.send(request, BodyHandlers.ofString()).body();
    }

    // then
    assertThat(body).contains("# TYPE jvm_memory_used_bytes gauge");
  }

  private List<Answer> callAll(int port) throws Exception {
    var answers = new ArrayList<Answer>();
    try (var client = HttpClient.newHttpClient()) {
      for (var path : ACTUATOR_PATHS) {
        answers.add(call(client, port, path));
      }
    }
    return answers;
  }

  private static Answer call(HttpClient client, int port, String path) throws Exception {
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
    return new Answer(path, client.send(request, BodyHandlers.discarding()).statusCode());
  }
}
