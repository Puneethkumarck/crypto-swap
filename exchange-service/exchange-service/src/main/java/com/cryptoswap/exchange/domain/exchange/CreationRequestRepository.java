package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;

public interface CreationRequestRepository {

  // Records the binding and commits it at once, or, when its channel and key are already bound,
  // returns the binding on record unchanged.
  CreationRequest bind(CreationRequest candidate);
}
