package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.util.Optional;
import java.util.UUID;

public interface ExchangeRepository {

  Optional<Exchange> findByPublicId(UUID publicId);

  // Throws ExchangeAlreadyExistsException when an Exchange with the same Exchange ID or idempotency key
  // is already recorded.
  Exchange save(Exchange exchange);
}
