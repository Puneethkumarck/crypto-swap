package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exceptions.ExchangeAlreadyExistsException;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.infrastructure.db.exchange.mapper.ExchangeEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ExchangeRepositoryAdapter implements ExchangeRepository {

  static final String PUBLIC_ID_CONSTRAINT = "uq_exchange_public_id";
  static final String IDEMPOTENCY_KEY_CONSTRAINT = "uq_exchange_idempotency_key";

  private final ExchangeJpaRepository exchanges;
  private final ExchangeEntityMapper mapper;

  @Override
  public Optional<Exchange> findByPublicId(UUID publicId) {
    return exchanges.findByPublicId(publicId).map(mapper::toDomain);
  }

  // Only the Exchange ID's and the key's constraints are translated: a concurrent creation with the
  // same key recorded the Exchange first.
  @Override
  public Exchange save(Exchange exchange) {
    try {
      return mapper.toDomain(exchanges.saveAndFlush(mapper.toEntity(exchange)));
    } catch (DataIntegrityViolationException e) {
      if (UniqueKeys.violates(e, PUBLIC_ID_CONSTRAINT) || UniqueKeys.violates(e, IDEMPOTENCY_KEY_CONSTRAINT)) {
        throw ExchangeAlreadyExistsException.of(exchange.publicId(), e);
      }
      throw e;
    }
  }
}
