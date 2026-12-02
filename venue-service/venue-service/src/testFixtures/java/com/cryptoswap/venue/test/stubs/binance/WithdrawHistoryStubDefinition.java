package com.cryptoswap.venue.test.stubs.binance;

import static com.cryptoswap.venue.test.stubs.binance.SignedRequests.signed;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.ErrorResponse;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.WithdrawHistoryRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.WithdrawalRecordResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import org.springframework.http.HttpStatus;

// GET /sapi/v1/capital/withdraw/history?coin=&withdrawOrderId=&startTime=&endTime=, signed.
public class WithdrawHistoryStubDefinition
  extends
    StubDefinition<WithdrawHistoryRequest, List<WithdrawalRecordResponse>> {

  public static final String PATH = "/sapi/v1/capital/withdraw/history";
  private static final int OTHER_WITHDRAWALS_PRIORITY = 10;

  public WithdrawHistoryStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  public String path() {
    return PATH;
  }

  @Override
  protected MappingBuilder requestMatcher(WithdrawHistoryRequest request) {
    return signed(get(urlPathEqualTo(path()))
      .withQueryParam("coin", equalTo(request.coin()))
      .withQueryParam("withdrawOrderId", equalTo(request.withdrawOrderId()))
      .withQueryParam("startTime", matching("[0-9]{13}"))
      .withQueryParam("endTime", matching("[0-9]{13}")));
  }

  // Below the request stubs: a withdrawOrderId no stub names is not in the history, as Binance
  // answers for a withdrawal it has not seen, rather than WireMock's 404, which would read as a
  // refusal.
  public void listsNothingForOtherWithdrawals() {
    server.stubFor(signed(get(urlPathEqualTo(path()))).atPriority(OTHER_WITHDRAWALS_PRIORITY)
      .willReturn(okJson("[]")));
  }

  // A 200 whose body is given as is, for an answer that is not the documented list.
  public void answersWithBody(WithdrawHistoryRequest request, String body) {
    answersWithBody(request, "application/json", body);
  }

  // A 200 with this content type and body, such as a page put in front of Binance.
  public void answersWithBody(WithdrawHistoryRequest request, String contentType, String body) {
    server.stubFor(requestMatcher(request).willReturn(aResponse().withStatus(HttpStatus.OK.value())
      .withHeader("Content-Type", contentType)
      .withBody(body)));
  }

  // Binance's refusal of the query: 400 with its error code.
  public void refuses(WithdrawHistoryRequest request, int code, String message) {
    server.stubFor(requestMatcher(request).willReturn(aResponse().withStatus(HttpStatus.BAD_REQUEST.value())
      .withHeader("Content-Type", "application/json")
      .withBody(objectMapper.writeValueAsString(new ErrorResponse(code, message)))));
  }
}
