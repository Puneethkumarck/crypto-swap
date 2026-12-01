package com.cryptoswap.ledger.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.ledger.BusinessTest;
import com.cryptoswap.ledger.api.model.ApiError;
import tools.jackson.databind.json.JsonMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.web.server.LocalServerPort;

// Over real HTTP, a balance read outside /internal/v1/ is refused (ADR-0017).
class RouteAdmissionBusinessTest extends BusinessTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private record HttpAnswer(int status, ApiError body) {
  }

  @Autowired
  RouteAdmissionBusinessTest(@LocalServerPort int port, KafkaConnectionDetails kafkaConnection) {
    super(port, kafkaConnection);
  }

  @Test
  void shouldRefuseABalanceReadOutsideTheInternalRoutes() throws Exception {
    // given
    var request = HttpRequest.newBuilder(URI.create(serviceUrl + "/v1/balances")).GET().build();
    var expected = new HttpAnswer(401, new ApiError("CSW-LED-0002", "UNAUTHORIZED", "The caller is not admitted",
      new ApiError.Detail("https://errors.test/ledger/CSW-LED-0002", Map.of())));

    // when
    HttpAnswer actual;
    try (var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
      var response = client.send(request, BodyHandlers.ofString());
      actual = new HttpAnswer(response.statusCode(), JSON.readValue(response.body(), ApiError.class));
    }

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }
}
