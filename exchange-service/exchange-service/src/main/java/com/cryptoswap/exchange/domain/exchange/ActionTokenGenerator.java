package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionToken;

public interface ActionTokenGenerator {

  ActionToken next();
}
