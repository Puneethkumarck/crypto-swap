package com.cryptoswap.exchange.domain.creationlimit;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY_HASHER;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueIpKey;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXPIRY_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueExchangeCreatedFrom;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.creationlimit.model.core.ClientAddress;
import com.cryptoswap.exchange.domain.exceptions.CreationRateLimitedException;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

// The limits against MySQL (ADR-0027), with the test profiles' 3 attempts an hour and 2 Exchanges waiting for a
// deposit.
class CreationLimiterIntegrationTest extends FullContextIntegrationTest {

  private static final int RACERS = 10;

  private final CreationLimiter limiter;
  private final ExchangeRepository exchanges;

  @Autowired
  CreationLimiterIntegrationTest(ObjectMapper objectMapper, CreationLimiter limiter, ExchangeRepository exchanges) {
    super(objectMapper);
    this.limiter = limiter;
    this.exchanges = exchanges;
  }

  @Test
  void shouldNeverAdmitMoreThanTheMaximumOfAttemptsThatRace() throws Exception {
    // given
    var address = ClientAddress.parse(uniqueClientIp());
    var barrier = new CyclicBarrier(RACERS);
    Callable<Boolean> attempt = () -> {
      barrier.await();
      try {
        limiter.admit(address);
        return true;
      } catch (CreationRateLimitedException e) {
        return false;
      }
    };

    // when
    var admitted = 0;
    try (var executor = Executors.newFixedThreadPool(RACERS)) {
      var results = new ArrayList<Future<Boolean>>();
      for (var racer = 0; racer < RACERS; racer++) {
        results.add(executor.submit(attempt));
      }
      for (var result : results) {
        admitted += admittedOf(result);
      }
    }

    // then
    assertThat(admitted).isBetween(0, 3);
  }

  @Test
  void shouldCountOnlyTheExchangesThatStillCarryTheKey() {
    // given
    var key = uniqueIpKey();
    exchanges.save(uniqueExchangeCreatedFrom(key));
    exchanges.save(uniqueExchangeCreatedFrom(key).expire(SOME_EXPIRY_CLOCK).exchange());
    exchanges.save(uniqueExchangeCreatedFrom(uniqueIpKey()));

    // when
    var actual = exchanges.countByCreationIpKey(key);

    // then
    assertThat(actual).isEqualTo(1);
  }

  @Test
  void shouldGiveTheKeyTheHasherGives() {
    // given
    var address = ClientAddress.parse(uniqueClientIp());

    // when
    var actual = limiter.admit(address);

    // then
    assertThat(actual).isEqualTo(SOME_IP_KEY_HASHER.keyOf(address));
  }

  private static int admittedOf(Future<Boolean> result) throws InterruptedException, ExecutionException {
    return Boolean.TRUE.equals(result.get()) ? 1 : 0;
  }
}
