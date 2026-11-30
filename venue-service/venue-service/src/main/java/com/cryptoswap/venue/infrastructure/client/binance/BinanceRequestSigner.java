package com.cryptoswap.venue.infrastructure.client.binance;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

// Binance's SIGNED requests: the query string ends with the timestamp, and its HMAC-SHA256 under
// the secret key is appended as `signature`. The secret itself is never sent.
class BinanceRequestSigner {

  private static final String ALGORITHM = "HmacSHA256";

  private final SecretKeySpec key;
  private final Clock clock;

  record Signature(long timestamp, String signature) {
  }

  BinanceRequestSigner(String secretKey, Clock clock) {
    this.key = new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    this.clock = clock;
  }

  // `parameters` is the query string as sent, without the leading `?`.
  Signature sign(String parameters) {
    var timestamp = clock.millis();
    var stamped = "timestamp=" + timestamp;
    var payload = parameters.isEmpty() ? stamped : parameters + "&" + stamped;
    return new Signature(timestamp, hmac(payload));
  }

  private String hmac(String payload) {
    try {
      var mac = Mac.getInstance(ALGORITHM);
      mac.init(key);
      return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException | InvalidKeyException e) {
      throw new IllegalStateException("Cannot sign a Binance request", e);
    }
  }
}
