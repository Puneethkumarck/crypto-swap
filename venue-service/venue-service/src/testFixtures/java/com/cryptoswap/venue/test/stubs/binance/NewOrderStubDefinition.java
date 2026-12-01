package com.cryptoswap.venue.test.stubs.binance;

import static com.cryptoswap.venue.test.stubs.binance.SignedRequests.signed;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.ErrorResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.NewOrderRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.OrderResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.matching.StringValuePattern;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import tools.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

// POST /api/v3/order?symbol=&side=&type=MARKET&quantity=|quoteOrderQty=&newClientOrderId=&newOrderRespType=FULL,
// signed. The answer is templated, so CLIENT_ORDER_ID in it is the newClientOrderId the request carried.
public class NewOrderStubDefinition extends StubDefinition<NewOrderRequest, OrderResponse> {

  // A client order ID is venue-service's public ID of the order: a UUID.
  static final String CLIENT_ORDER_ID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
  public static final String CLIENT_ORDER_ID = "{{request.query.newClientOrderId}}";
  private static final int ANY_REQUEST_PRIORITY = 1;

  public NewOrderStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  public String path() {
    return "/api/v3/order";
  }

  @Override
  protected MappingBuilder requestMatcher(NewOrderRequest request) {
    return signed(post(urlPathEqualTo(path()))
      .withQueryParam("symbol", equalTo(request.symbol()))
      .withQueryParam("side", equalTo(request.side()))
      .withQueryParam("type", equalTo("MARKET"))
      .withQueryParam("quantity", valueOrAbsent(request.quantity()))
      .withQueryParam("quoteOrderQty", valueOrAbsent(request.quoteOrderQty()))
      .withQueryParam("newClientOrderId", matching(CLIENT_ORDER_ID_PATTERN))
      .withQueryParam("newOrderRespType", equalTo("FULL")));
  }

  @Override
  public void respondsWith(NewOrderRequest request, OrderResponse response) {
    server.stubFor(requestMatcher(request)
      .willReturn(okJson(objectMapper.writeValueAsString(response)).withTransformers("response-template")));
  }

  // Binance's refusal: 400 with its error code.
  public void refuses(NewOrderRequest request, int code, String message) {
    server.stubFor(requestMatcher(request).willReturn(aResponse().withStatus(HttpStatus.BAD_REQUEST.value())
      .withHeader("Content-Type", "application/json")
      .withBody(objectMapper.writeValueAsString(new ErrorResponse(code, message)))));
  }

  // Refuses the first placement with the status, then answers every later one as the order given.
  public void refusesOnceThenRespondsWith(NewOrderRequest request, HttpStatus status, OrderResponse response) {
    var scenario = "placement of " + request;
    server.stubFor(requestMatcher(request).inScenario(scenario).whenScenarioStateIs(Scenario.STARTED)
      .willReturn(aResponse().withStatus(status.value())).willSetStateTo("refused"));
    server.stubFor(requestMatcher(request).inScenario(scenario).whenScenarioStateIs("refused")
      .willReturn(okJson(objectMapper.writeValueAsString(response)).withTransformers("response-template")));
  }

  @Override
  public void answersEveryRequestWith(ResponseDefinitionBuilder response) {
    server.stubFor(post(urlPathEqualTo(path())).atPriority(ANY_REQUEST_PRIORITY).willReturn(response));
  }

  private static StringValuePattern valueOrAbsent(@Nullable String value) {
    return value == null ? absent() : equalTo(value);
  }
}
