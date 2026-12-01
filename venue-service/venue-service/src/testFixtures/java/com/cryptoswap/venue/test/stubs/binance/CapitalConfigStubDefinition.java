package com.cryptoswap.venue.test.stubs.binance;

import static com.cryptoswap.venue.test.stubs.binance.SignedRequests.signed;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.AllCoins;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.CoinConfigResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;
import java.util.List;

// GET /sapi/v1/capital/config/getall, signed, with no parameter of its own.
public class CapitalConfigStubDefinition extends StubDefinition<AllCoins, List<CoinConfigResponse>> {

  public CapitalConfigStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  public String path() {
    return "/sapi/v1/capital/config/getall";
  }

  @Override
  protected MappingBuilder requestMatcher(AllCoins request) {
    return signed(get(urlPathEqualTo(path())));
  }
}
