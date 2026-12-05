package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenLifetime;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import lombok.RequiredArgsConstructor;
import java.time.Clock;
import org.springframework.stereotype.Component;

// Whether what a Guest presents lets them act on an Exchange (ADR-0009, #41): its action secret, which does not expire
// (ADR-0004), or an action token made for it within the token lifetime, which use does not spend. Every hash on file is compared, each in constant time, with no
// stop at the first match, so the time an answer takes says nothing of which one matched or how close a guess came.
// Neither the presented value nor a hash is ever logged.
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
