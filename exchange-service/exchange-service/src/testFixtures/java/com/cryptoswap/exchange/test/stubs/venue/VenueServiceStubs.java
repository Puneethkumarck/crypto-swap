package com.cryptoswap.exchange.test.stubs.venue;

import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

import com.cryptoswap.venue.api.model.ApiError;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import com.cryptoswap.venue.api.model.VenueRoutes;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;

// venue-service as exchange-service sees it: the quote and funding-address routes of venue-service-api, answered from
// venue-service's own contract types.
public class VenueServiceStubs {

  private final WireMockServer server;
  private final QuoteStubDefinition quote;
  private final FundingAddressStubDefinition fundingAddress;

  public VenueServiceStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.server = server;
    this.quote = new QuoteStubDefinition(objectMapper, server);
    this.fundingAddress = new FundingAddressStubDefinition(objectMapper, server);
  }

  public void stubFundingAddress(FundingAddressResponse response) {
    fundingAddress.respondsWith(response.asset(), response);
  }

  // Any status and body for the funding address of the Asset: an error, or a 200 for another Asset.
  public void stubFundingAddressBody(Asset asset, int status, String body) {
    fundingAddress.respondsWithBody(asset, status, body);
  }

  public int fundingAddressQueries(Asset asset) {
    return fundingAddress.calls(asset);
  }

  public void stubQuote(VenueQuoteResponse response) {
    quote.respondsWith(QuoteQuery.of(response), response);
  }

  public void stubQuoteLate(VenueQuoteResponse response, Duration delay) {
    quote.respondsLate(QuoteQuery.of(response), response, delay);
  }

  public void stubError(QuoteQuery query, int status, ApiError error) {
    quote.respondsWithError(query, status, error);
  }

  public void stubBody(QuoteQuery query, int status, String body) {
    quote.respondsWithBody(query, status, body);
  }

  public void stubConnectionReset(QuoteQuery query) {
    stubFault(query, Fault.CONNECTION_RESET_BY_PEER);
  }

  public void stubFault(QuoteQuery query, Fault fault) {
    quote.respondsWithFault(query, fault);
  }

  // Every quote query, whatever the pair.
  public int quoteQueries() {
    return server.findAll(getRequestedFor(urlPathEqualTo(VenueRoutes.QUOTES))).size();
  }

  public int quoteQueries(QuoteQuery query) {
    return quote.calls(query);
  }
}
