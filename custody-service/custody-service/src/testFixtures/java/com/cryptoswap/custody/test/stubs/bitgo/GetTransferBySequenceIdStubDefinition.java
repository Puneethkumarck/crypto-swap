package com.cryptoswap.custody.test.stubs.bitgo;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;

import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoTransferResponse;
import com.cryptoswap.custody.test.stubs.StubDefinition;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import tools.jackson.databind.ObjectMapper;
import java.util.regex.Pattern;

public class GetTransferBySequenceIdStubDefinition extends StubDefinition<SequenceIdCall, BitGoTransferResponse> {

  public GetTransferBySequenceIdStubDefinition(ObjectMapper objectMapper, WireMockServer server) {
    super(objectMapper, server);
  }

  @Override
  protected MappingBuilder requestMatcher(SequenceIdCall call) {
    return get(urlMatching(pathPattern(call)))
      .withHeader("Authorization", equalTo("Bearer " + BitGoStubs.ACCESS_TOKEN));
  }

  public static String pathPattern(SequenceIdCall call) {
    var sequenceId = call.sequenceId() == null ? "[^/]+" : Pattern.quote(call.sequenceId());
    return Pattern.quote("/api/v2/%s/wallet/%s/transfer/sequenceId/".formatted(call.coin(), call.walletId()))
      + sequenceId;
  }
}
