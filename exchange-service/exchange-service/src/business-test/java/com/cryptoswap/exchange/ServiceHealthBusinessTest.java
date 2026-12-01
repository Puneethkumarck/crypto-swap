package com.cryptoswap.exchange;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;

// The probes answer on the management port (ADR-0018).
class ServiceHealthBusinessTest extends BusinessTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final int managementPort;

  private record HealthResponse(int httpStatus, Health body) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record Health(String status) {
  }

  @Autowired
  ServiceHealthBusinessTest(@LocalServerPort int port, @LocalManagementPort int managementPort,
    ObjectMapper objectMapper) {
    super(port, objectMapper);
    this.managementPort = managementPort;
  }

  @Test
  void shouldReportHealthyOverHttp() throws Exception {
    // given
    var request = HttpRequest.newBuilder(URI.create("http://localhost:" + managementPort + "/actuator/health"))
      .GET().build();
    var expected = new HealthResponse(200, new Health("UP"));

    // when
    HealthResponse actual;
    try (var client = HttpClient.newHttpClient()) {
      var response = client.send(request, BodyHandlers.ofString());
      actual = new HealthResponse(response.statusCode(), JSON.readValue(response.body(), Health.class));
    }

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }
}
