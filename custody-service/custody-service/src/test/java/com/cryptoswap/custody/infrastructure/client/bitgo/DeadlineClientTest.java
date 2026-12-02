package com.cryptoswap.custody.infrastructure.client.bitgo;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.test.StalledBodyServer;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import feign.Client;
import feign.Request;
import feign.Response;
import feign.http2client.Http2Client;
import java.io.IOException;
import java.net.ConnectException;
import java.net.ServerSocket;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

// The BitGo client's whole call, the answer's body included, ends within its connect and read
// timeouts: the JDK client's request timeout stops when the headers arrive.
class DeadlineClientTest {

  private static final Request.Options STALL_OPTIONS = new Request.Options(200, MILLISECONDS, 500, MILLISECONDS, true);

  // A server that answers at once gets deadlines a cold CI runner cannot miss; only the stall
  // tests need short ones.
  private static final Request.Options OPTIONS = new Request.Options(5, SECONDS, 5, SECONDS, true);

  private final Client client = new DeadlineClient(
    new Http2Client(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()));

  @Test
  @Timeout(10)
  void shouldEndACallWhoseBodyStallsAfterTheHeaders() throws IOException {
    try (var server = StalledBodyServer.start()) {
      // given
      var request = get(server.url() + "/api/v2/eth/wallet/w");
      var started = System.nanoTime();

      // when / then
      assertThatThrownBy(() -> readBody(client.execute(request, STALL_OPTIONS)))
        .isInstanceOf(HttpTimeoutException.class)
        .hasNoCause();
      assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
      assertThat(server.requests()).isOne();
    }
  }

  @Test
  @Timeout(10)
  void shouldEndACallWhoseGzippedBodyStallsBeforeItsGzipHeader() throws IOException {
    try (var server = StalledBodyServer.startGzipped()) {
      // given
      var request = get(server.url() + "/api/v2/eth/wallet/w");
      var started = System.nanoTime();

      // when / then
      assertThatThrownBy(() -> readBody(client.execute(request, STALL_OPTIONS)))
        .isInstanceOf(HttpTimeoutException.class)
        .hasNoCause();
      assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
      assertThat(server.requests()).isOne();
    }
  }

  // OPTIONS ask for redirects to be followed, as Spring Cloud OpenFeign's default does; a POST
  // followed to a 307's Location would be sent twice.
  @Test
  void shouldNeverFollowARedirect() throws IOException {
    var server = new WireMockServer(wireMockConfig().dynamicPort());
    server.start();
    try {
      // given
      server.stubFor(WireMock.post("/api/v2/eth/wallet/w/sendcoins").willReturn(WireMock.aResponse()
        .withStatus(307).withHeader("Location", "/elsewhere")));
      server.stubFor(WireMock.any(WireMock.urlEqualTo("/elsewhere")).willReturn(WireMock.ok()));
      var request = Request.create(Request.HttpMethod.POST, server.baseUrl() + "/api/v2/eth/wallet/w/sendcoins",
        Map.of(), "{}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8, null);

      // when
      try (var actual = client.execute(request, OPTIONS)) {

        // then
        assertThat(actual.status()).isEqualTo(307);
        assertThat(server.findAll(WireMock.anyRequestedFor(WireMock.urlEqualTo("/elsewhere")))).isEmpty();
      }
    } finally {
      server.stop();
    }
  }

  @Test
  void shouldHandOverTheWholeAnswer() throws IOException {
    var server = new WireMockServer(wireMockConfig().dynamicPort());
    server.start();
    try {
      // given
      server.stubFor(WireMock.get("/api/v2/eth/wallet/w").willReturn(WireMock.aResponse()
        .withStatus(202).withHeader("Content-Type", "application/json").withBody("{\"id\":\"w\"}")));

      // when
      try (var actual = client.execute(get(server.baseUrl() + "/api/v2/eth/wallet/w"), OPTIONS)) {

        // then
        var expected = new Answer(202, List.of("application/json"), "{\"id\":\"w\"}");
        assertThat(Answer.of(actual)).usingRecursiveComparison().isEqualTo(expected);
      }
    } finally {
      server.stop();
    }
  }

  @Test
  void shouldKeepARefusedConnectionAsTheCause() throws IOException {
    // given
    String url;
    try (var socket = new ServerSocket(0)) {
      url = "http://localhost:" + socket.getLocalPort();
    }

    // when / then
    assertThatThrownBy(() -> client.execute(get(url + "/api/v2/eth/wallet/w"), OPTIONS))
      .isInstanceOf(ConnectException.class);
  }

  // What the caller reads of an answer: WireMock adds headers of its own, so only Content-Type.
  private record Answer(int status, List<String> contentType, String body) {

    static Answer of(Response response) throws IOException {
      return new Answer(response.status(), List.copyOf(response.headers().get("content-type")), readBody(response));
    }
  }

  private static Request get(String url) {
    return Request.create(Request.HttpMethod.GET, url, Map.of(), null, StandardCharsets.UTF_8, null);
  }

  private static String readBody(Response response) throws IOException {
    try (var body = response.body().asInputStream()) {
      return new String(body.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
