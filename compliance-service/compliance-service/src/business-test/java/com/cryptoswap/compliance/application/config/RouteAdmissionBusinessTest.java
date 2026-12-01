package com.cryptoswap.compliance.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.compliance.BusinessTest;
import com.cryptoswap.compliance.api.model.ApiError;
import tools.jackson.databind.json.JsonMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

// Over real HTTP, a screening sent outside /internal/v1/ is refused (ADR-0017).
class RouteAdmissionBusinessTest extends BusinessTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private record HttpAnswer(int status, ApiError body) {
  }

  @Autowired
  RouteAdmissionBusinessTest(@LocalServerPort int port) {
    super(port);
  }

  @Test
  void shouldRefuseAScreeningOutsideTheInternalRoutes() throws Exception {
    // given
    var request = HttpRequest.newBuilder(URI.create(serviceUrl + "/v1/screenings/recipient-address"))
      .header("Content-Type", "application/json")
      .POST(HttpRequest.BodyPublishers.ofString("""
        {"exchangeId": "%s", "asset": "BTC", "address": "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq"}
        """.formatted(UUID.randomUUID())))
      .build();
    var expected = new HttpAnswer(401, new ApiError("CSW-CMP-0002", "UNAUTHORIZED", "The caller is not admitted",
      new ApiError.Detail("https://errors.test/compliance/CSW-CMP-0002", Map.of())));

    // when
    HttpAnswer actual;
    try (var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
      var response = client.send(request, BodyHandlers.ofString());
      actual = new HttpAnswer(response.statusCode(), JSON.readValue(response.body(), ApiError.class));
    }

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    diditStubs.verifyNoWalletScreeningCalls();
  }
}
