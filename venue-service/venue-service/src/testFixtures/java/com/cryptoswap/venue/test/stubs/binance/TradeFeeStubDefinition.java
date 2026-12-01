package com.cryptoswap.venue.test.stubs.binance;

import static com.cryptoswap.venue.test.stubs.binance.SignedRequests.signed;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.TradeFeeResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;
import java.util.List;

// GET /sapi/v1/asset/tradeFee?symbol=, signed: the request is the symbol.
public class TradeFeeStubDefinition extends StubDefinition<String, List<TradeFeeResponse>> {

  public TradeFeeStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  public String path() {
    return "/sapi/v1/asset/tradeFee";
  }

  @Override
  protected MappingBuilder requestMatcher(String symbol) {
    return signed(get(urlPathEqualTo(path())).withQueryParam("symbol", equalTo(symbol)));
  }
}
