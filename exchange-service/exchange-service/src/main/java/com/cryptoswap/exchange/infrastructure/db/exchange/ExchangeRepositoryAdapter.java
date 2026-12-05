package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.exceptions.ExchangeAlreadyExistsException;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummaryPage;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import com.cryptoswap.exchange.infrastructure.db.exchange.mapper.ExchangeEntityMapper;
import lombok.RequiredArgsConstructor;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ExchangeRepositoryAdapter implements ExchangeRepository {

  static final String PUBLIC_ID_CONSTRAINT = "uq_exchange_public_id";
  static final String IDEMPOTENCY_KEY_CONSTRAINT = "uq_exchange_idempotency_key";

  // The search's order: newest first, then by storage key so a page boundary never splits two Exchanges created
  // in the same microsecond unpredictably.
  private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

  private final ExchangeJpaRepository exchanges;
  private final ExchangeSearchViewJpaRepository searchView;
  private final ExchangeEntityMapper mapper;

  @Override
  public Optional<Exchange> findByPublicId(UUID publicId) {
    return exchanges.findByPublicId(publicId).map(mapper::toDomain);
  }

  @Override
  public boolean existsByPublicId(UUID publicId) {
    return exchanges.existsByPublicId(publicId);
  }

  @Override
  public long countByCreationIpKey(IpKey ipKey) {
    return exchanges.countByCreationIpKey(ipKey.value());
  }

  @Override
  public ExchangeSummaryPage search(ListExchangesQuery query, @Nullable Set<Exchange.Stage> stages) {
    var page = searchView.findAll(ExchangeSearchSpecifications.of(query, stages),
      PageRequest.of(query.page(), query.size(), NEWEST_FIRST));
    return new ExchangeSummaryPage(page.getContent().stream().map(mapper::toSummary).toList(), query.page(),
      query.size(), page.getTotalElements());
  }

  // Only the Exchange ID's and the key's constraints are translated: a concurrent creation with the
  // same key recorded the Exchange first. A change to a version another change already replaced is refused as a
  // concurrent change (#31), which is retryable.
  @Override
  public Exchange save(Exchange exchange) {
    try {
      return mapper.toDomain(exchanges.saveAndFlush(mapper.toEntity(exchange)));
    } catch (OptimisticLockingFailureException e) {
      throw ConcurrentChangeException.ofExchange(exchange.publicId(), e);
    } catch (DataIntegrityViolationException e) {
      if (UniqueKeys.violates(e, PUBLIC_ID_CONSTRAINT) || UniqueKeys.violates(e, IDEMPOTENCY_KEY_CONSTRAINT)) {
        throw ExchangeAlreadyExistsException.of(exchange.publicId(), e);
      }
      throw e;
    }
  }
}
