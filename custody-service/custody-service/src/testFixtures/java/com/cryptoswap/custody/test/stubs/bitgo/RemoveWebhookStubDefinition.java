package com.cryptoswap.custody.test.stubs.bitgo;

import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.cryptoswap.custody.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;

public class RemoveWebhookStubDefinition extends StubDefinition<RemoveWebhookCall, Map<String, Integer>> {

  public RemoveWebhookStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(RemoveWebhookCall call) {
    return delete(urlEqualTo(ListWebhooksStubDefinition.path(call.wallet())))
      .withHeader("Authorization", equalTo("Bearer " + BitGoStubs.ACCESS_TOKEN))
      .withRequestBody(equalToJson("""
        {"type": "transfer", "url": "%s", "id": "%s"}
        """.formatted(call.url(), call.id())));
  }
}
