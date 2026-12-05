package com.cryptoswap.exchange.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.exchange.api.model.GuestExchangeFixtures;
import com.cryptoswap.exchange.domain.creationlimit.model.core.ClientAddress;
import com.cryptoswap.exchange.domain.creationlimit.model.core.CreationLimits;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKeyHasher;
import lombok.NoArgsConstructor;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

// A Guest's address and the IP key it gives under the test profiles' secret (ADR-0027), and the limits a creation is
// checked against: 3 attempts an hour and 2 Exchanges waiting for a deposit, small enough for a test to reach.
@NoArgsConstructor(access = PRIVATE)
public final class CreationLimitFixtures {

  // The test profiles' application.creation-limits.ip-key-secret.
  public static final String SOME_IP_KEY_SECRET = "test-ip-key-secret-0123456789abcdef";
  public static final IpKeyHasher SOME_IP_KEY_HASHER = new IpKeyHasher(SOME_IP_KEY_SECRET);
  public static final String SOME_CLIENT_IP = GuestExchangeFixtures.SOME_CLIENT_IP;
  public static final ClientAddress SOME_CLIENT_ADDRESS = ClientAddress.parse(SOME_CLIENT_IP);
  public static final IpKey SOME_IP_KEY = SOME_IP_KEY_HASHER.keyOf(SOME_CLIENT_ADDRESS);
  public static final String OTHER_CLIENT_IP = "203.0.113.7";
  public static final IpKey OTHER_IP_KEY = SOME_IP_KEY_HASHER.keyOf(ClientAddress.parse(OTHER_CLIENT_IP));

  public static final CreationLimits SOME_CREATION_LIMITS = new CreationLimits(3, Duration.ofHours(1), 2);

  // An address from 10.0.0.0/8 no other test is likely to use, so tests that share a database and create Exchanges
  // do not meet each other's limits.
  public static String uniqueClientIp() {
    var random = ThreadLocalRandom.current();
    return "10.%d.%d.%d".formatted(random.nextInt(256), random.nextInt(256), random.nextInt(1, 255));
  }

  // A key no other test uses.
  public static IpKey uniqueIpKey() {
    return SOME_IP_KEY_HASHER.keyOf(ClientAddress.parse(uniqueClientIp()));
  }
}
