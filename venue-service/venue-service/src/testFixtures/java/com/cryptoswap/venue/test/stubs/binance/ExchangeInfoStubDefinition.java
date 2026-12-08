package com.cryptoswap.venue.test.stubs.binance;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.ExchangeInfoResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;

public class ExchangeInfoStubDefinition extends StubDefinition<String, ExchangeInfoResponse> {

  public ExchangeInfoStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  public String path() {
    return "/api/v3/exchangeInfo";
  }

  @Override
  protected MappingBuilder requestMatcher(String symbol) {
    return get(urlPathEqualTo(path())).withQueryParam("symbol", equalTo(symbol));
  }
}
