package com.cryptoswap.exchange.common;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.WriteOffOrderRequest;
import com.cryptoswap.exchange.api.model.WriteOffResponse;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

public class WriteOffBusinessTestHelper {

  private final HttpClient http = HttpClient.newHttpClient();
  private final String serviceUrl;
  private final ObjectMapper objectMapper;

  public WriteOffBusinessTestHelper(String serviceUrl, ObjectMapper objectMapper) {
    this.serviceUrl = serviceUrl;
    this.objectMapper = objectMapper;
  }

  public Optional<WriteOffResponse> writeOffOf(String origin) throws IOException, InterruptedException {
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + OpsRoutes.WRITE_OFFS + "?size=100"))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET().build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), WriteOffPage.class).content().stream()
      .filter(writeOff -> writeOff.origin().equals(origin)).findFirst();
  }

  public void approve(UUID writeOffId, String reason) throws IOException, InterruptedException {
    order(OpsRoutes.APPROVE_WRITE_OFF, writeOffId, reason);
  }

  public void retryPosting(UUID writeOffId, String reason) throws IOException, InterruptedException {
    order(OpsRoutes.RETRY_WRITE_OFF_POSTING, writeOffId, reason);
  }

  private void order(String route, UUID writeOffId, String reason) throws IOException, InterruptedException {
    var path = route.replace("{writeOffId}", writeOffId.toString());
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, UUID.randomUUID().toString())
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(new WriteOffOrderRequest(reason))))
      .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
  }

  private record WriteOffPage(List<WriteOffResponse> content) {
  }
}
