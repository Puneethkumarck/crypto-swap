package com.cryptoswap.exchange.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import lombok.NoArgsConstructor;

// The operators of the test profiles (application.ops.operators), with their keys as `make operator-key`
// makes them: 32 random bytes in base64url, and the SHA-256 of that text in lower-case hex (ADR-0025).
@NoArgsConstructor(access = PRIVATE)
public final class OperatorFixtures {

  public static final String ALICE = "ops-alice";
  public static final String ALICE_KEY = "owmkXhjpFeDTY0cV6gAWt-1XL3iFkteIZobG1RDDGiE";
  public static final String ALICE_KEY_HASH = "d037e50fb13ba462f32a11acfd64d9f847af5c2bc0e86d416709bde3e6240819";

  public static final String BOB = "ops-bob";
  public static final String BOB_KEY = "NfIEfZvXdv_9hLK3NlGHMylELH5x67JAWmHD0YIZhiA";
  public static final String BOB_KEY_HASH = "9435bea561925170fa9f076d2f032bab140f88b0a055d1c401ed418316509831";

  // A key of the right form that no operator has.
  public static final String UNKNOWN_KEY = "Xq3mVt8LpR2wZc9Nf5Hj7Kd1Gb4Ys6Ua0Oe2Ti8Ml3Q";

  public static final UserDetails ALICE_USER = new UserDetails(ALICE);
  public static final UserDetails BOB_USER = new UserDetails(BOB);

  public static String bearer(String key) {
    return "Bearer " + key;
  }
}
