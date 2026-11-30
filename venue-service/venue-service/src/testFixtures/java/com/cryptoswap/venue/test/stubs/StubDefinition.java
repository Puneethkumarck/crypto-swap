package com.cryptoswap.venue.test.stubs;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.springframework.http.HttpStatus;

// One endpoint of an external service. The vendor calls are GETs, so a request is matched on its
// path and query parameters instead of a JSON body. The stubs take the shared WireMock server
// rather than a WireMockRuntimeInfo (ADR-0016).
public abstract class StubDefinition<Req, Res> {

  // Above the request stubs: an answer for every request to the path, whatever its parameters.
  private static final int ANY_REQUEST_PRIORITY = 1;

  protected final ObjectMapper objectMapper;
  protected final WireMockServer server;

  protected StubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    this.objectMapper = objectMapper;
    this.server = server;
  }

  public abstract String path();

  protected abstract MappingBuilder requestMatcher(Req request);

  public void respondsWith(Req request, Res response) {
    server.stubFor(requestMatcher(request).willReturn(okJson(objectMapper.writeValueAsString(response))));
  }

  public void respondsWith(Req request, HttpStatus status) {
    server.stubFor(requestMatcher(request).willReturn(aResponse().withStatus(status.value())));
  }

  public void answersEveryRequestWith(HttpStatus status) {
    answersEveryRequestWith(aResponse().withStatus(status.value()));
  }

  public void answersEveryRequestWith(ResponseDefinitionBuilder response) {
    server.stubFor(get(urlPathEqualTo(path())).atPriority(ANY_REQUEST_PRIORITY).willReturn(response));
  }

  public void answersEveryRequestLate(Duration delay) {
    answersEveryRequestWith(okJson("{}").withFixedDelay((int) delay.toMillis()));
  }
}
