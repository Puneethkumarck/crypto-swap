package com.cryptoswap.venue.test.stubs.binance;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static lombok.AccessLevel.PRIVATE;

import com.github.tomakehurst.wiremock.client.MappingBuilder;
import lombok.NoArgsConstructor;

// What a SIGNED (USER_DATA) Binance request carries: the API key header, a millisecond timestamp
// and a hex HMAC-SHA256 signature. A request without them finds no stub.
@NoArgsConstructor(access = PRIVATE)
final class SignedRequests {

  // The test profile's application.binance.api-key.
  static final String TEST_API_KEY = "test-api-key";

  static MappingBuilder signed(MappingBuilder request) {
    return request.withHeader("X-MBX-APIKEY", equalTo(TEST_API_KEY))
      .withQueryParam("timestamp", matching("[0-9]{13}"))
      .withQueryParam("signature", matching("[0-9a-f]{64}"));
  }
}
