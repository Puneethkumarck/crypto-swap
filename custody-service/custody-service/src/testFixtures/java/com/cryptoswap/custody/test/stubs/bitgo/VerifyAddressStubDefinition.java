package com.cryptoswap.custody.test.stubs.bitgo;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoVerifyAddressResponse;
import com.cryptoswap.custody.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;

public class VerifyAddressStubDefinition extends StubDefinition<VerifyAddressCall, BitGoVerifyAddressResponse> {

  public VerifyAddressStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(VerifyAddressCall call) {
    return post(urlEqualTo(path(call.coin())))
      .withHeader("Authorization", equalTo("Bearer " + BitGoStubs.ACCESS_TOKEN))
      .withRequestBody(equalToJson(objectMapper.writeValueAsString(new AddressBody(call.address()))));
  }

  public static String path(String coin) {
    return "/express/api/v2/%s/verifyaddress".formatted(coin);
  }

  private record AddressBody(String address) {
  }
}
