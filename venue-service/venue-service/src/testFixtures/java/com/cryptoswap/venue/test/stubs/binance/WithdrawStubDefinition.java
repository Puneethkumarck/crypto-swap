package com.cryptoswap.venue.test.stubs.binance;

import static com.cryptoswap.venue.test.stubs.binance.SignedRequests.signed;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.ErrorResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.WithdrawRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.WithdrawResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.springframework.http.HttpStatus;

// POST /sapi/v1/capital/withdraw/apply?coin=&network=&address=&amount=&withdrawOrderId=, signed.
public class WithdrawStubDefinition extends StubDefinition<WithdrawRequest, WithdrawResponse> {

  public static final String PATH = "/sapi/v1/capital/withdraw/apply";
  // A withdrawOrderId is venue-service's public ID of the withdrawal: a UUID.
  static final String WITHDRAW_ORDER_ID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
  private static final int ANY_REQUEST_PRIORITY = 1;

  public WithdrawStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  public String path() {
    return PATH;
  }

  @Override
  protected MappingBuilder requestMatcher(WithdrawRequest request) {
    return signed(post(urlPathEqualTo(path()))
      .withQueryParam("coin", equalTo(request.coin()))
      .withQueryParam("network", equalTo(request.network()))
      .withQueryParam("address", equalTo(request.address()))
      .withQueryParam("amount", equalTo(request.amount()))
      .withQueryParam("withdrawOrderId", matching(WITHDRAW_ORDER_ID_PATTERN)));
  }

  // Binance's refusal: 400 with its error code.
  public void refuses(WithdrawRequest request, int code, String message) {
    server.stubFor(requestMatcher(request).willReturn(refusal(code, message)));
  }

  // Answers the first send late, past the client's read timeout, then every later one as given.
  public void answersLateOnceThenRespondsWith(WithdrawRequest request, Duration delay, WithdrawResponse response) {
    var scenario = "withdrawal of " + request;
    server.stubFor(requestMatcher(request).inScenario(scenario).whenScenarioStateIs(Scenario.STARTED)
      .willReturn(okJson(objectMapper.writeValueAsString(response)).withFixedDelay((int) delay.toMillis()))
      .willSetStateTo("late"));
    server.stubFor(requestMatcher(request).inScenario(scenario).whenScenarioStateIs("late")
      .willReturn(okJson(objectMapper.writeValueAsString(response))));
  }

  @Override
  public void answersEveryRequestWith(ResponseDefinitionBuilder response) {
    server.stubFor(post(urlPathEqualTo(path())).atPriority(ANY_REQUEST_PRIORITY).willReturn(response));
  }

  private ResponseDefinitionBuilder refusal(int code, String message) {
    return aResponse().withStatus(HttpStatus.BAD_REQUEST.value())
      .withHeader("Content-Type", "application/json")
      .withBody(objectMapper.writeValueAsString(new ErrorResponse(code, message)));
  }
}
