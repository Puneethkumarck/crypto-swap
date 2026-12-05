package com.cryptoswap.exchange.test.stubs.postmark;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import tools.jackson.databind.ObjectMapper;

// POST /email, matched on the whole email and the test profiles' server token (ADR-0028).
public class SendEmailStubDefinition extends StubDefinition<PostmarkEmail, PostmarkAnswer> {

  static final String PATH = "/email";
  static final String TOKEN_HEADER = "X-Postmark-Server-Token";
  static final String TEST_SERVER_TOKEN = "test-postmark-server-token";

  SendEmailStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(PostmarkEmail request) {
    return post(urlPathEqualTo(PATH))
      .withHeader(TOKEN_HEADER, equalTo(TEST_SERVER_TOKEN))
      .withHeader("Accept", equalTo("application/json"))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(request)));
  }

  @Override
  protected RequestPatternBuilder requested(PostmarkEmail request) {
    return postRequestedFor(urlPathEqualTo(PATH))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(request)));
  }
}
