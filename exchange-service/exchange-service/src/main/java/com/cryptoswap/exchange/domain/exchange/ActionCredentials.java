package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenLifetime;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import lombok.RequiredArgsConstructor;
import java.time.Clock;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ActionCredentials {

  private final ActionTokenRepository tokens;
  private final ActionTokenLifetime lifetime;
  private final Clock clock;

  public boolean admits(Exchange exchange, String presented) {
    var admitted = exchange.actionSecretHash().matches(presented);
    var issuedAfter = clock.instant().minus(lifetime.duration());
    for (ActionSecretHash token : tokens.hashesIssuedAfter(exchange.id(), issuedAfter)) {
      admitted |= token.matches(presented);
    }
    return admitted;
  }
}
