package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Reads Exchanges; changes nothing.
@Service
@RequiredArgsConstructor
public class ExchangeQueryHandler {

  private final ExchangeRepository exchanges;

  @Transactional(readOnly = true)
  public Exchange get(UUID exchangeId) {
    return exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
  }
}
