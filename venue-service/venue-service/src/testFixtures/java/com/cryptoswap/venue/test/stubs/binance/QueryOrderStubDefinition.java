package com.cryptoswap.venue.test.stubs.binance;

import static com.cryptoswap.venue.test.stubs.binance.SignedRequests.signed;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.ErrorResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.OrderResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.QueryOrderRequest;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;

// GET /api/v3/order?symbol=&origClientOrderId=, signed.
public class QueryOrderStubDefinition extends StubDefinition<QueryOrderRequest, OrderResponse> {

  // Binance's NO_SUCH_ORDER.
  public static final int NO_SUCH_ORDER = -2013;
  private static final int OTHER_ORDERS_PRIORITY = 10;

  public QueryOrderStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  public String path() {
    return "/api/v3/order";
  }

  @Override
  protected MappingBuilder requestMatcher(QueryOrderRequest request) {
    return signed(get(urlPathEqualTo(path()))
      .withQueryParam("symbol", equalTo(request.symbol()))
      .withQueryParam("origClientOrderId", equalTo(request.origClientOrderId())));
  }

  // Below the request stubs: an order no stub names does not exist, as Binance answers it.
  public void findsNothingForOtherOrders() {
    server.stubFor(signed(get(urlPathEqualTo(path()))).atPriority(OTHER_ORDERS_PRIORITY)
      .willReturn(aResponse().withStatus(HttpStatus.BAD_REQUEST.value())
        .withHeader("Content-Type", "application/json")
        .withBody(objectMapper.writeValueAsString(new ErrorResponse(NO_SUCH_ORDER, "Order does not exist.")))));
  }
}
