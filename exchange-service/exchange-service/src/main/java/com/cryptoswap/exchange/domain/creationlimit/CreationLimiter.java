package com.cryptoswap.exchange.domain.creationlimit;

import com.cryptoswap.exchange.domain.creationlimit.model.core.ClientAddress;
import com.cryptoswap.exchange.domain.creationlimit.model.core.CreationLimits;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKeyHasher;
import com.cryptoswap.exchange.domain.exceptions.CreationRateLimitedException;
import com.cryptoswap.exchange.domain.exceptions.TooManyOpenExchangesException;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import org.springframework.stereotype.Service;

// The limits on creating Exchanges per IP key (#46, ADR-0027), checked in exchange-service's database so they hold
// across instances. The attempt is recorded and committed before it is counted: of N attempts that race, the one
// that commits last counts all N, so no more than the maximum is ever let through, though two racing attempts may
// both be refused. Not transactional for that reason. Refused attempts count too. Exchanges still being created are
// not counted against the cap; the rate limit bounds them. Neither the address nor the key is ever logged.
@Slf4j
@Service
@RequiredArgsConstructor
public class CreationLimiter {

  private final CreationAttemptRepository attempts;
  private final ExchangeRepository exchanges;
  private final IpKeyHasher hasher;
  private final CreationLimits limits;
  private final Clock clock;

  // The IP key of an admitted creation, for the Exchange to carry.
  public IpKey admit(ClientAddress address) {
    var ipKey = hasher.keyOf(address);
    var now = clock.instant();
    attempts.record(ipKey, now);
    if (attempts.countAfter(ipKey, now.minus(limits.window())) > limits.maxAttempts()) {
      throw CreationRateLimitedException.tooManyAttempts();
    }
    if (exchanges.countByCreationIpKey(ipKey) >= limits.maxOpen()) {
      throw TooManyOpenExchangesException.waitingForDeposit();
    }
    return ipKey;
  }

  // Deletes the attempts no rate limit counts any more, and says how many.
  public long deleteAttemptsPastTheWindow() {
    var deleted = attempts.deleteBefore(clock.instant().minus(limits.window()));
    log.info("Creation attempts past the window deleted count={}", deleted);
    return deleted;
  }
}
