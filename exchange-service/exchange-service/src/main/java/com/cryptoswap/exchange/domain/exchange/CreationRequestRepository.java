package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;

public interface CreationRequestRepository {

  CreationRequest bind(CreationRequest candidate);
}
