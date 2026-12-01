package com.cryptoswap.venue.infrastructure.client.binance;

import feign.RequestInterceptor;
import feign.RequestTemplate;

// Signs every call under /sapi/ (Binance's USER_DATA endpoints): the API key goes in a header, and
// the timestamp and the signature of the query string are appended to it. The secret is not sent.
class BinanceSigningInterceptor implements RequestInterceptor {

  static final String SIGNED_PREFIX = "/sapi/";
  static final String API_KEY_HEADER = "X-MBX-APIKEY";

  private final String apiKey;
  private final BinanceRequestSigner signer;

  BinanceSigningInterceptor(String apiKey, BinanceRequestSigner signer) {
    this.apiKey = apiKey;
    this.signer = signer;
  }

  @Override
  public void apply(RequestTemplate template) {
    if (!template.path().startsWith(SIGNED_PREFIX)) {
      return;
    }
    var query = template.queryLine();
    var signature = signer.sign(query.startsWith("?") ? query.substring(1) : query);
    template.query("timestamp", Long.toString(signature.timestamp()));
    template.query("signature", signature.signature());
    template.header(API_KEY_HEADER, apiKey);
  }
}
