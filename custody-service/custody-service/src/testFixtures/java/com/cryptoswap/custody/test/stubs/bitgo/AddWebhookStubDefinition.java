package com.cryptoswap.custody.test.stubs.bitgo;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoWebhooksResponse;
import com.cryptoswap.custody.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;

public class AddWebhookStubDefinition extends StubDefinition<AddWebhookCall, BitGoWebhooksResponse.Webhook> {

  public AddWebhookStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(AddWebhookCall call) {
    return post(urlEqualTo(ListWebhooksStubDefinition.path(call.wallet())))
      .withHeader("Authorization", equalTo("Bearer " + BitGoStubs.ACCESS_TOKEN))
      .withRequestBody(equalToJson("""
        {"type": "transfer", "url": "%s", "numConfirmations": %d, "allToken": %s, "label": "crypto-swap transfers",
         "listenToFailureStates": true}
        """.formatted(BitGoStubs.OUR_WEBHOOK_URL, call.numConfirmations(), call.allToken())));
  }
}
