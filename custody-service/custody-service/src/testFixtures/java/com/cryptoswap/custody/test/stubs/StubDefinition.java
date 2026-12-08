package com.cryptoswap.custody.test.stubs;

import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;

public abstract class StubDefinition<Req, Res> {

  protected final ObjectMapper objectMapper;
  protected final WireMockServer server;

  protected StubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    this.objectMapper = objectMapper;
    this.server = server;
  }

  protected abstract MappingBuilder requestMatcher(Req request);

  public void respondsWith(Req request, Res response) {
    server.stubFor(requestMatcher(request).willReturn(okJson(objectMapper.writeValueAsString(response))));
  }

  public void respondsWith(Req request, HttpStatus status, Object body) {
    server.stubFor(requestMatcher(request)
      .willReturn(jsonResponse(objectMapper.writeValueAsString(body), status.value())));
  }
}
