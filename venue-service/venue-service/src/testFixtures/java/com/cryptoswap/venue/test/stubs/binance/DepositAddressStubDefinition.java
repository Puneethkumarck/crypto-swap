package com.cryptoswap.venue.test.stubs.binance;

import static com.cryptoswap.venue.test.stubs.binance.SignedRequests.signed;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.DepositAddressRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.DepositAddressResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;

// GET /sapi/v1/capital/deposit/address?coin=&network=, signed.
public class DepositAddressStubDefinition extends StubDefinition<DepositAddressRequest, DepositAddressResponse> {

  public DepositAddressStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  public String path() {
    return "/sapi/v1/capital/deposit/address";
  }

  @Override
  protected MappingBuilder requestMatcher(DepositAddressRequest request) {
    return signed(get(urlPathEqualTo(path()))
      .withQueryParam("coin", equalTo(request.coin()))
      .withQueryParam("network", equalTo(request.network())));
  }
}
