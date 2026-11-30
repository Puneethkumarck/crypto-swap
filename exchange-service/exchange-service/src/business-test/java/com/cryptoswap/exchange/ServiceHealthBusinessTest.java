package com.cryptoswap.exchange;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.json.JsonMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;

class ServiceHealthBusinessTest extends BusinessTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private record HealthResponse(int httpStatus, Health body) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  private record Health(String status) {
  }

  @Test
  void shouldReportHealthyOverHttp() throws Exception {
    // given
    var request = HttpRequest.newBuilder(URI.create(SERVICE_URL + "/actuator/health")).GET().build();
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
