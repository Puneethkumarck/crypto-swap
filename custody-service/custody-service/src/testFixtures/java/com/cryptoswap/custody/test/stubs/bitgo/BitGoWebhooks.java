package com.cryptoswap.custody.test.stubs.bitgo;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

// BitGo's webhook notifications as BitGo sends them: a JSON body and X-Signature-SHA256, the hex
// HMAC-SHA256 of the body under the webhook's secret. The secret is the test profile's.
@NoArgsConstructor(access = PRIVATE)
public final class BitGoWebhooks {

  public static final String WEBHOOK_SECRET = "test-bitgo-webhook-secret";
  public static final String SIGNATURE_HEADER = "X-Signature-SHA256";

  // A transfer notification as BitGo's docs show one; hash and state are what the webhook says,
  // which custody-service must not trust.
  public static String transferNotification(String walletId, String coin, String transferId, String hash,
    String state) {
    return """
      {"id":"6853262b9da229cea98569ce71fc060e","type":"transfer","wallet":"%s","coin":"%s","transfer":"%s",\
      "hash":"%s","state":"%s","simulation":false,"retries":0,"webhook":"68531e154d28af627819bd3e183a930e",\
      "updatedAt":"2026-12-01T09:00:00.000Z","idempotencyKey":"e3094fa873a8e5b5"}"""
      .formatted(walletId, coin, transferId, hash, state);
  }

  public static String sign(String body) {
    return sign(body, WEBHOOK_SECRET);
  }

  public static String sign(String body, String secret) {
    try {
      var mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }
}
