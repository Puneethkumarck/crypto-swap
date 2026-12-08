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

@Slf4j
@Service
@RequiredArgsConstructor
public class CreationLimiter {

  private final CreationAttemptRepository attempts;
  private final ExchangeRepository exchanges;
  private final IpKeyHasher hasher;
  private final CreationLimits limits;
  private final Clock clock;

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

  public long deleteAttemptsPastTheWindow() {
    var deleted = attempts.deleteBefore(clock.instant().minus(limits.window()));
    log.info("Creation attempts past the window deleted count={}", deleted);
    return deleted;
  }
}
