package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;

// Makes a new action token from a cryptographically secure random source (ADR-0009, #41).
public interface ActionTokenGenerator {

  ActionToken next();
}
