package com.cryptoswap.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.ledger.api.model.ApiError;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.json.JsonMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;

// The probes and the scrape answer on the management port, and only there (ADR-0018).
class ServiceHealthBusinessTest extends BusinessTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final String managementUrl;

  private record HealthResponse(int httpStatus, Health body) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record Health(String status) {
  }

  private record ScrapeResponse(int httpStatus, boolean hasJvmMetrics) {
  }

  private record HttpAnswer(int status, ApiError body) {
  }

  @Autowired
  ServiceHealthBusinessTest(@LocalServerPort int port, @LocalManagementPort int managementPort,
    KafkaConnectionDetails kafkaConnection) {
    super(port, kafkaConnection);
    this.managementUrl = "http://localhost:" + managementPort;
  }

  @ParameterizedTest
  @ValueSource(strings = {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"})
  void shouldReportHealthyOnTheManagementPort(String path) throws Exception {
    // given
    var expected = new HealthResponse(200, new Health("UP"));

    // when
    var response = get(managementUrl + path);
    var actual = new HealthResponse(response.statusCode(), JSON.readValue(response.body(), Health.class));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldAnswerInfoOnTheManagementPort() throws Exception {
    // when
    var actual = get(managementUrl + "/actuator/info");

    // then
    assertThat(actual.statusCode()).isEqualTo(200);
  }

  @Test
  void shouldAnswerTheScrapeOnTheManagementPort() throws Exception {
    // given
    var expected = new ScrapeResponse(200, true);

    // when
    var response = get(managementUrl + "/actuator/prometheus");
    var actual = new ScrapeResponse(response.statusCode(), response.body().contains("jvm_memory_used_bytes"));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness",
    "/actuator/info", "/actuator/prometheus"})
  void shouldRefuseTheActuatorOnTheApplicationPort(String path) throws Exception {
    // given
    var expected = notAdmitted();

    // when
    var response = get(serviceUrl + path);
    var actual = new HttpAnswer(response.statusCode(), JSON.readValue(response.body(), ApiError.class));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  // The same chain guards the management port: a path outside every list is refused there too.
  @Test
  void shouldRefuseAnUnlistedPathOnTheManagementPort() throws Exception {
    // given
    var expected = notAdmitted();

    // when
    var response = get(managementUrl + "/v1/balances");
    var actual = new HttpAnswer(response.statusCode(), JSON.readValue(response.body(), ApiError.class));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  private static HttpAnswer notAdmitted() {
    return new HttpAnswer(401, new ApiError("CSW-LED-0002", "UNAUTHORIZED", "The caller is not admitted",
      new ApiError.Detail("https://errors.test/ledger/CSW-LED-0002", Map.of())));
  }

  private static HttpResponse<String> get(String url) throws Exception {
    try (var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
      return client.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), BodyHandlers.ofString());
    }
  }
}
