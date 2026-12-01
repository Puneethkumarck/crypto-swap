package com.cryptoswap.venue.test.stubs.binance;

import static com.cryptoswap.venue.test.stubs.binance.SignedRequests.signed;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.test.stubs.StubDefinition;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.DepositHistoryRequest;
import com.cryptoswap.venue.test.stubs.binance.BinanceStubModels.DepositRecordResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import tools.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;

// GET /sapi/v1/capital/deposit/hisrec?coin=&txId=&startTime=&endTime=, signed. A script plays a
// transaction's history over several polls, such as a late credit: each step answers for a number of
// polls, and the last step is held for every poll after it.
public class DepositHistoryStubDefinition extends StubDefinition<DepositHistoryRequest, List<DepositRecordResponse>> {

  // What the history answers for a number of polls.
  public record Step(List<DepositRecordResponse> answer, int polls) {

    public Step {
      if (polls < 1) {
        throw new IllegalArgumentException("A step answers at least one poll, got " + polls);
      }
    }
  }

  public DepositHistoryStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  public String path() {
    return "/sapi/v1/capital/deposit/hisrec";
  }

  @Override
  protected MappingBuilder requestMatcher(DepositHistoryRequest request) {
    return signed(get(urlPathEqualTo(path()))
      .withQueryParam("coin", equalTo(request.coin()))
      .withQueryParam("txId", equalTo(request.txId()))
      .withQueryParam("startTime", matching("[0-9]{13}"))
      .withQueryParam("endTime", matching("[0-9]{13}")));
  }

  public void plays(DepositHistoryRequest request, List<Step> script) {
    var answers = new ArrayList<List<DepositRecordResponse>>();
    script.forEach(step -> {
      for (var poll = 0; poll < step.polls(); poll++) {
        answers.add(step.answer());
      }
    });
    var scenario = "deposit history of " + request.txId();
    for (var poll = 0; poll < answers.size(); poll++) {
      var state = poll == 0 ? Scenario.STARTED : "poll " + poll;
      var mapping = requestMatcher(request).inScenario(scenario).whenScenarioStateIs(state)
        .willReturn(okJson(objectMapper.writeValueAsString(answers.get(poll))));
      if (poll < answers.size() - 1) {
        mapping = mapping.willSetStateTo("poll " + (poll + 1));
      }
      server.stubFor(mapping);
    }
  }
}
