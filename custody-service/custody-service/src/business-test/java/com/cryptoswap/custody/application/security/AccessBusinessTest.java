package com.cryptoswap.custody.application.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.BusinessTest;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;

// Over real HTTP, through the whole filter chain: only /internal/v1/** (ADR-0017) and the custody
// vendor's webhook route (ADR-0012) are admitted.
class AccessBusinessTest extends BusinessTest {

  private record Answer(String method, String path, int status) {
  }

  @Autowired
  AccessBusinessTest(@LocalServerPort int port, ApplicationContext context, ObjectMapper objectMapper) {
    super(port, context, objectMapper);
  }

  @Test
  void shouldRefuseEveryRouteOutsideTheAdmittedOnes() throws Exception {
    // given
    var paths = List.of("/actuator/health", "/internal/v2/deposit-address-pools/BTC", "/v1/guest/estimates",
      "/webhooks/other/transfers");
    var expected = new ArrayList<Answer>();
    paths.forEach(path -> {
      expected.add(new Answer("GET", path, 403));
      expected.add(new Answer("PUT", path, 403));
    });

    // when
    var actual = new ArrayList<Answer>();
    try (var client = HttpClient.newHttpClient()) {
      for (var path : paths) {
        actual.add(call(client, "GET", path));
        actual.add(call(client, "PUT", path));
      }
    }

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldAdmitAnInternalCallWithoutACredential() throws Exception {
    // when
    Answer answer;
    try (var client = HttpClient.newHttpClient()) {
      answer = call(client, "GET", "/internal/v1/deposit-address-pools/BTC");
    }

    // then
    assertThat(answer).isEqualTo(new Answer("GET", "/internal/v1/deposit-address-pools/BTC", 200));
  }

  @Test
  void shouldAdmitTheVendorsWebhookWithoutACredential() throws Exception {
    // when
    Answer answer;
    try (var client = HttpClient.newHttpClient()) {
      answer = call(client, "POST", "/webhooks/bitgo/transfers");
    }

    // then: admitted, and refused by the route itself for its missing signature
    assertThat(answer).isEqualTo(new Answer("POST", "/webhooks/bitgo/transfers", 401));
  }

  private Answer call(HttpClient client, String method, String path) throws Exception {
    var body = method.equals("GET") ? BodyPublishers.noBody() : BodyPublishers.ofString("{}");
    var request = HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .method(method, body)
      .header("Content-Type", "application/json")
      .build();
    return new Answer(method, path, client.send(request, BodyHandlers.discarding()).statusCode());
  }
}
