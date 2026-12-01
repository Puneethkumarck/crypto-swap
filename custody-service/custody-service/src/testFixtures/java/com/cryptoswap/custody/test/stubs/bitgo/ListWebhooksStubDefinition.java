package com.cryptoswap.custody.test.stubs.bitgo;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoWebhooksResponse;
import com.cryptoswap.custody.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;

public class ListWebhooksStubDefinition extends StubDefinition<WebhooksCall, BitGoWebhooksResponse> {

  public ListWebhooksStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(WebhooksCall call) {
    return get(urlPathEqualTo(path(call)))
      .withQueryParam("allTokens", call.allTokens() ? equalTo("true") : absent())
      .withHeader("Authorization", equalTo("Bearer " + BitGoStubs.ACCESS_TOKEN));
  }

  public static String path(WebhooksCall call) {
    return "/api/v2/%s/wallet/%s/webhooks".formatted(call.coin(), call.walletId());
  }
}
