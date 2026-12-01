package com.cryptoswap.compliance.test.stubs;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.springframework.http.HttpStatus;

// One endpoint of an external service on the shared WireMock server (ADR-0016). A stub matches the
// request it is given, so a wrong request finds no stub and fails the test.
public abstract class StubDefinition<Req, Res> {

  protected final ObjectMapper objectMapper;
  protected final WireMockServer server;

  protected StubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    this.objectMapper = objectMapper;
    this.server = server;
  }

  protected abstract MappingBuilder requestMatcher(Req request);

  protected abstract RequestPatternBuilder requested(Req request);

  public void respondsWith(Req request, Res response) {
    server.stubFor(requestMatcher(request).willReturn(okJson(objectMapper.writeValueAsString(response))));
  }

  public void respondsWith(Req request, HttpStatus status, Object error) {
    server.stubFor(requestMatcher(request)
      .willReturn(jsonResponse(objectMapper.writeValueAsString(error), status.value())));
  }

  public void respondsWithBody(Req request, String body) {
    server.stubFor(requestMatcher(request).willReturn(aResponse()
      .withStatus(HttpStatus.OK.value())
      .withHeader("Content-Type", "application/json")
      .withBody(body)));
  }

  public void respondsLate(Req request, Res response, Duration delay) {
    server.stubFor(requestMatcher(request)
      .willReturn(okJson(objectMapper.writeValueAsString(response)).withFixedDelay((int) delay.toMillis())));
  }

  // The connection breaks: the service gets no HTTP answer at all.
  public void respondsWithFault(Req request, Fault fault) {
    server.stubFor(requestMatcher(request).willReturn(aResponse().withFault(fault)));
  }

  public void verifyCalls(int count, Req request) {
    server.verify(count, requested(request));
  }
}
