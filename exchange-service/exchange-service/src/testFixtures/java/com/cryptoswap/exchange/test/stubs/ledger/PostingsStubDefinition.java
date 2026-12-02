package com.cryptoswap.exchange.test.stubs.ledger;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.exchange.test.stubs.StubDefinition;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import tools.jackson.databind.ObjectMapper;

// GET /internal/v1/exchanges/{exchangeId}/postings?page=&size=, matched on the Exchange ID, the page and on
// carrying no credential (ADR-0017).
public class PostingsStubDefinition extends StubDefinition<PostingsQuery, PostingPageResponse> {

  private static final String RECOVERY = "ledger-service recovers";
  private static final String RECOVERED = "recovered";

  PostingsStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(PostingsQuery query) {
    return get(urlPathEqualTo(query.path()))
      .withQueryParam("page", equalTo(String.valueOf(query.page())))
      .withQueryParam("size", equalTo(String.valueOf(query.size())))
      .withHeader("Authorization", absent());
  }

  @Override
  protected RequestPatternBuilder requested(PostingsQuery query) {
    return getRequestedFor(urlPathEqualTo(query.path()))
      .withQueryParam("page", equalTo(String.valueOf(query.page())))
      .withQueryParam("size", equalTo(String.valueOf(query.size())));
  }

  // Answers the status once with an empty body, then the page.
  public void failsOnceThenRespondsWith(PostingsQuery query, int status, PostingPageResponse response) {
    server.stubFor(requestMatcher(query).inScenario(RECOVERY).whenScenarioStateIs(Scenario.STARTED)
      .willReturn(aResponse().withStatus(status))
      .willSetStateTo(RECOVERED));
    server.stubFor(requestMatcher(query).inScenario(RECOVERY).whenScenarioStateIs(RECOVERED)
      .willReturn(okJson(objectMapper.writeValueAsString(response))));
  }
}
