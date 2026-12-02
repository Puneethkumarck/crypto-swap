package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exchange.CreationRequestRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.CreationRequest;
import com.cryptoswap.exchange.infrastructure.db.exchange.mapper.ExchangeEntityMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

// The binding commits in a transaction of its own, before creation asks any other service; the key's
// unique constraint settles two creations racing with the same key.
@Component
@RequiredArgsConstructor
public class CreationRequestRepositoryAdapter implements CreationRequestRepository {

  static final String KEY_CONSTRAINT = "uq_exchange_creation_request_key";

  private final CreationRequestJpaRepository requests;
  private final ExchangeEntityMapper mapper;

  @Override
  public CreationRequest bind(CreationRequest candidate) {
    var key = candidate.idempotencyKey().value();
    var recorded = requests.findByChannelAndIdempotencyKey(candidate.channel(), key);
    if (recorded.isPresent()) {
      return mapper.toDomain(recorded.get());
    }
    try {
      return mapper.toDomain(requests.saveAndFlush(mapper.toEntity(candidate)));
    } catch (DataIntegrityViolationException e) {
      if (!UniqueKeys.violates(e, KEY_CONSTRAINT)) {
        throw e;
      }
      return requests.findByChannelAndIdempotencyKey(candidate.channel(), key).map(mapper::toDomain)
        .orElseThrow(() -> e);
    }
  }
}
