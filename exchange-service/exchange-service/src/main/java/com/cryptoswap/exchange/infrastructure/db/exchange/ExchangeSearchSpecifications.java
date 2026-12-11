package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exchange.StatusFilter;
import com.cryptoswap.exchange.domain.exchange.model.query.ListExchangesQuery;
import java.util.ArrayList;
import java.util.List;
import jakarta.persistence.criteria.Predicate;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.domain.Specification;

final class ExchangeSearchSpecifications {

  private static final List<String> TRANSACTION_HASH_FIELDS = List.of("depositTransactionHash",
    "sweepTransactionHash", "payoutTransactionHash", "refundTransactionHash", "holdingMoveTransactionHash",
    "venueReturnTransactionHash");

  private ExchangeSearchSpecifications() {
  }

  static Specification<ExchangeSearchViewEntity> of(ListExchangesQuery query, @Nullable StatusFilter status) {
    return (root, criteriaQuery, builder) -> {
      var predicates = new ArrayList<Predicate>();
      if (query.exchangeId() != null) {
        predicates.add(builder.equal(root.get("publicId"), query.exchangeId()));
      }
      if (status != null) {
        var inStages = root.get("stage").in(status.stages());
        var overlaid = builder.greaterThan(root.<Integer>get("openExtraDeposits"), 0);
        var pending = builder.greaterThan(root.<Integer>get("refundPendingExtraDeposits"), 0);
        if (status.verifying()) {
          predicates.add(builder.or(inStages, overlaid));
        } else if (status.refundPending()) {
          predicates.add(builder.and(builder.not(overlaid), builder.or(inStages, pending)));
        } else {
          predicates.add(builder.and(inStages, builder.not(overlaid), builder.not(pending)));
        }
      }
      var address = query.address();
      if (address != null) {
        predicates.add(builder.or(
          builder.equal(root.get("depositAddress"), address),
          builder.equal(root.get("recipientAddress"), address),
          builder.equal(root.get("refundAddress"), address)));
      }
      var transactionHash = query.transactionHash();
      if (transactionHash != null) {
        predicates.add(builder.or(TRANSACTION_HASH_FIELDS.stream()
          .map(field -> builder.equal(root.get(field), transactionHash))
          .toArray(Predicate[]::new)));
      }
      return builder.and(predicates.toArray(Predicate[]::new));
    };
  }
}
