package com.cryptoswap.compliance.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = PRIVATE)
public final class IdempotencyKey {

  public static final String HEADER = "Idempotency-Key";
  public static final String PATTERN = "[!-~]{3,36}";
  public static final String MESSAGE = "must be 3 to 36 visible ASCII characters";
}
