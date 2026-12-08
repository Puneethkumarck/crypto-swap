package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.ReviewNotOpenException;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOrder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewDecisionService {

  private final ExchangeRepository exchanges;
  private final ComplianceReviewRecorder complianceReviews;
  private final ExchangeOperatorCommandHandler commandHandler;

  public Exchange decide(UUID exchangeId, ReviewOrder order, UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.reviewDecidedWith(order)) {
      log.info("Review decision replayed exchangeId={} outcome={}", exchangeId, order.outcome());
      return exchange;
    }
    if (!exchange.awaitsReview()) {
      log.info("Review decision refused, the Exchange is not held exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      throw ReviewNotOpenException.of(exchangeId);
    }
    complianceReviews.recordReviewDecision(exchangeId, order.idempotencyKey(), order.outcome(), operator);
    return commandHandler.decideReview(exchangeId, order, operator);
  }
}
