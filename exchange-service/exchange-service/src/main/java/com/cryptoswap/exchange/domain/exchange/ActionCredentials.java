package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionSecretHash;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// Whether what a Guest presents lets them act on an Exchange (ADR-0009, #41): its action secret, or any action token
// made for it, which neither expires nor is used up. Every hash on file is compared, each in constant time, with no
// stop at the first match, so the time an answer takes says nothing of which one matched or how close a guess came.
// Neither the presented value nor a hash is ever logged.
@Component
@RequiredArgsConstructor
public class ActionCredentials {

  private final ActionTokenRepository tokens;

  public boolean admits(Exchange exchange, String presented) {
    var admitted = exchange.actionSecretHash().matches(presented);
    for (ActionSecretHash token : tokens.hashesFor(exchange.id())) {
      admitted |= token.matches(presented);
    }
    return admitted;
  }
}
