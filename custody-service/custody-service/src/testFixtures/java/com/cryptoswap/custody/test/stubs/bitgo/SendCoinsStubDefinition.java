package com.cryptoswap.custody.test.stubs.bitgo;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoSendCoinsResponse;
import com.cryptoswap.custody.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;
import java.util.Objects;

public class SendCoinsStubDefinition extends StubDefinition<SendCoinsCall, BitGoSendCoinsResponse> {

  public SendCoinsStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(SendCoinsCall call) {
    return post(urlEqualTo(path(call.coin(), call.walletId())))
      .withHeader("Authorization", equalTo("Bearer " + BitGoStubs.ACCESS_TOKEN))
      .withRequestBody(equalToJson(body(call)));
  }

  public static String path(String coin, String walletId) {
    return "/api/v2/%s/wallet/%s/sendcoins".formatted(coin, walletId);
  }

  // The body BitGo Express is sent; any sequenceId when the call names none.
  public static String body(SendCoinsCall call) {
    return """
      {"address": "%s", "amount": "%s", "walletPassphrase": "%s", "sequenceId": "%s"}
      """.formatted(call.address(), call.amount(), call.walletPassphrase(),
      Objects.requireNonNullElse(call.sequenceId(), "${json-unit.any-string}"));
  }
}
