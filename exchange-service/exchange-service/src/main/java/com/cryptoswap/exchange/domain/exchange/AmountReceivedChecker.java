package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.estimate.Estimator;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheck;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Checks the amount received against the pair's minimum and maximum, both included, before the sweep (#30). The
// limits are read fresh from venue-service, as the Estimate API reads them (ADR-0024: a fresh Estimate before the
// sweep). It writes nothing. Once the sweep is requested, or a refund is due, it answers from the record without a
// read, so the Activity can run again. A venue-service failure is thrown; the Workflow decides whether the Activity
// is tried again.
@Slf4j
@Service
@RequiredArgsConstructor
public class AmountReceivedChecker {

  private final ExchangeRepository exchanges;
  private final Estimator estimator;

  // Throws ExchangeNotFoundException when no Exchange has the ID.
  public AmountCheck check(UUID exchangeId) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.hasBeen(Exchange.Stage.SWEEP_TRIGGERED)) {
      return AmountCheck.WITHIN_LIMITS;
    }
    if (exchange.refundReason() != null) {
      return AmountCheck.OUTSIDE_LIMITS;
    }
    var received = exchange.amountReceived();
    var limits = estimator.limits(exchange.pair());
    var within = !received.isLessThan(limits.minimum()) && !received.isGreaterThan(limits.maximum());
    var check = within ? AmountCheck.WITHIN_LIMITS : AmountCheck.OUTSIDE_LIMITS;
    log.info("Amount received checked exchangeId={} received={} minimum={} maximum={} check={}", exchangeId, received,
      limits.minimum(), limits.maximum(), check);
    return check;
  }
}
