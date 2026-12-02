package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import java.util.ArrayList;
import java.util.Set;
import jakarta.persistence.criteria.Predicate;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.domain.Specification;

// The search's filters as one Specification over the view: each filter given is one predicate, all AND-ed. An
// address matches any of the three address columns. Equality follows the columns' collation, which ignores letter
// case (V4__36_exchange_search.sql).
final class ExchangeSearchSpecifications {

  private ExchangeSearchSpecifications() {
  }

  static Specification<ExchangeSearchViewEntity> of(ListExchangesQuery query,
    @Nullable Set<Exchange.Stage> stages) {
    return (root, criteriaQuery, builder) -> {
      var predicates = new ArrayList<Predicate>();
      if (query.exchangeId() != null) {
        predicates.add(builder.equal(root.get("publicId"), query.exchangeId()));
      }
      if (stages != null) {
        predicates.add(root.get("stage").in(stages));
      }
      var address = query.address();
      if (address != null) {
        predicates.add(builder.or(
          builder.equal(root.get("depositAddress"), address),
          builder.equal(root.get("recipientAddress"), address),
          builder.equal(root.get("refundAddress"), address)));
      }
      if (query.transactionHash() != null) {
        predicates.add(builder.equal(root.get("depositTransactionHash"), query.transactionHash()));
      }
      return builder.and(predicates.toArray(Predicate[]::new));
    };
  }
}
