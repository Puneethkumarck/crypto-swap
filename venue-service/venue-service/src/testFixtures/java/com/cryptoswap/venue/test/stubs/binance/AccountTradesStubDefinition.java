package com.cryptoswap.venue.test.stubs.binance;

import static com.cryptoswap.venue.test.stubs.binance.SignedRequests.signed;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.AccountTradeResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.AccountTradesRequest;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;
import java.util.List;

// GET /api/v3/myTrades?symbol=&orderId=, signed: the trades of one order, with their commissions.
public class AccountTradesStubDefinition extends StubDefinition<AccountTradesRequest, List<AccountTradeResponse>> {

  public AccountTradesStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  public String path() {
    return "/api/v3/myTrades";
  }

  @Override
  protected MappingBuilder requestMatcher(AccountTradesRequest request) {
    return signed(get(urlPathEqualTo(path()))
      .withQueryParam("symbol", equalTo(request.symbol()))
      .withQueryParam("orderId", equalTo(Long.toString(request.orderId()))));
  }
}
