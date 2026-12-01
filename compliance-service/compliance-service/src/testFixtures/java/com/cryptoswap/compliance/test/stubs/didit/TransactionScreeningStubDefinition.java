package com.cryptoswap.compliance.test.stubs.didit;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.cryptoswap.compliance.test.stubs.StubDefinition;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.TransactionScreeningAnswer;
import com.cryptoswap.compliance.test.stubs.didit.DiditStubs.TransactionScreeningRequest;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import com.github.tomakehurst.wiremock.matching.StringValuePattern;
import tools.jackson.databind.ObjectMapper;

// POST /v3/transactions/, matched on the whole body and the API key header. The transaction id is new on every
// call, so the body matches any string there.
public class TransactionScreeningStubDefinition
  extends
    StubDefinition<TransactionScreeningRequest, TransactionScreeningAnswer> {

  static final String PATH = "/v3/transactions/";

  TransactionScreeningStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(TransactionScreeningRequest request) {
    return post(urlEqualTo(PATH))
      .withHeader("x-api-key", equalTo(DiditStubs.API_KEY))
      .withRequestBody(bodyOf(request));
  }

  @Override
  protected RequestPatternBuilder requested(TransactionScreeningRequest request) {
    return postRequestedFor(urlEqualTo(PATH))
      .withHeader("x-api-key", equalTo(DiditStubs.API_KEY))
      .withRequestBody(bodyOf(request));
  }

  private static StringValuePattern bodyOf(TransactionScreeningRequest request) {
    return equalToJson("""
      {
        "transaction_id": "${json-unit.any-string}",
        "transaction_category": "finance",
        "include_crypto_screening": true,
        "transaction_details": {
          "direction": "INBOUND",
          "amount": "%s",
          "currency": "%s",
          "currency_kind": "crypto",
          "action_type": "deposit",
          "payment_reference_id": "%s",
          "crypto_params": {"crypto_chain": "%s"}
        },
        "subject": {
          "entity_type": "individual",
          "vendor_data": "%s",
          "full_name": "Guest",
          "payment_method": {"method_type": "crypto_wallet", "account_id": "%s"}
        }
      }
      """.formatted(request.amount(), request.currency(), request.transactionHash(), request.chain(),
      request.exchangeId(), request.depositAddress()));
  }
}
