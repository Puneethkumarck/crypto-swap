package com.cryptoswap.exchange.test.stubs.ledger;

import com.cryptoswap.ledger.api.model.ApiError;
import com.cryptoswap.ledger.api.model.PostingPageResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import tools.jackson.databind.ObjectMapper;

// ledger-service as exchange-service sees it: the read of an Exchange's Postings for the Ops Console (#36),
// answered from ledger-service-api's own contract types.
public class LedgerServiceStubs {

  private final PostingsStubDefinition postings;

  public LedgerServiceStubs(ObjectMapper objectMapper, WireMockServer server) {
    this.postings = new PostingsStubDefinition(objectMapper, server);
  }

  public void stubPostings(PostingsQuery query, PostingPageResponse response) {
    postings.respondsWith(query, response);
  }

  public void stubPostingsError(PostingsQuery query, int status, ApiError error) {
    postings.respondsWithError(query, status, error);
  }

  public void stubPostingsBody(PostingsQuery query, int status, String body) {
    postings.respondsWithBody(query, status, body);
  }

  public void stubPostingsFault(PostingsQuery query, Fault fault) {
    postings.respondsWithFault(query, fault);
  }

  public void stubPostingsFailingOnce(PostingsQuery query, int status, PostingPageResponse response) {
    postings.failsOnceThenRespondsWith(query, status, response);
  }

  public int postingReads(PostingsQuery query) {
    return postings.calls(query);
  }
}
