package com.cryptoswap.custody.test.stubs.bitgo;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoAddressResponse;
import com.cryptoswap.custody.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;

public class CreateAddressStubDefinition extends StubDefinition<CreateAddressCall, BitGoAddressResponse> {

  public CreateAddressStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(CreateAddressCall call) {
    return post(urlEqualTo(path(call)))
      .withHeader("Authorization", equalTo("Bearer " + BitGoStubs.ACCESS_TOKEN))
      .withRequestBody(equalToJson("""
        {"label": "crypto-swap deposit address"}
        """));
  }

  public static String path(CreateAddressCall call) {
    return "/api/v2/%s/wallet/%s/address".formatted(call.coin(), call.walletId());
  }
}
