package com.cryptoswap.exchange.domain.creationlimit.model.core;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class IpKeyHasher {

  private static final String ALGORITHM = "HmacSHA256";
  private static final int MIN_SECRET_LENGTH = 32;
  private static final int IPV6_PREFIX_BYTES = 8;

  private final SecretKeySpec secret;

  public IpKeyHasher(String secret) {
    if (secret.length() < MIN_SECRET_LENGTH) {
      throw new IllegalArgumentException(
        "The IP key secret must be at least %d characters".formatted(MIN_SECRET_LENGTH));
    }
    this.secret = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
  }

  public IpKey keyOf(ClientAddress address) {
    var bytes = address.isIpv6() ? Arrays.copyOf(address.bytes(), IPV6_PREFIX_BYTES) : address.bytes();
    try {
      var mac = Mac.getInstance(ALGORITHM);
      mac.init(secret);
      return new IpKey(HexFormat.of().formatHex(mac.doFinal(bytes)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HmacSHA256 is not available", e);
    }
  }

  @Override
  public String toString() {
    return "IpKeyHasher[hidden]";
  }
}
