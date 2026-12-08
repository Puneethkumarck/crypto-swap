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

  long countByCreationIpKey(IpKey ipKey);

  ExchangeSummaryPage search(ListExchangesQuery query, @Nullable Set<Exchange.Stage> stages);

  Exchange save(Exchange exchange);
}
