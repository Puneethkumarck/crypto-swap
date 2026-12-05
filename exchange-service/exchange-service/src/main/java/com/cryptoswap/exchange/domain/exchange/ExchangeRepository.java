package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKey;
import com.cryptoswap.exchange.domain.exchange.model.ExchangeSummaryPage;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface ExchangeRepository {

  Optional<Exchange> findByPublicId(UUID publicId);

  boolean existsByPublicId(UUID publicId);

  // How many Exchanges carry the IP key: those its address created that are neither funded nor expired (ADR-0027).
  long countByCreationIpKey(IpKey ipKey);

  // The page of Exchanges the query matches, newest first, read from the search view. stages narrows the search
  // to Exchanges in one of them; null searches every Stage. The query's status is not read here: the caller turns
  // it into stages.
  ExchangeSummaryPage search(ListExchangesQuery query, @Nullable Set<Exchange.Stage> stages);

  // Throws ExchangeAlreadyExistsException when an Exchange with the same Exchange ID or idempotency key
  // is already recorded.
  Exchange save(Exchange exchange);
}
