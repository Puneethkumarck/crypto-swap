package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.estimate.Estimator;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheck;
import com.cryptoswap.exchange.domain.exchange.model.core.AmountCheckResult;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalThreshold;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Checks the amount received before the sweep, from one fresh read of the pair's terms from venue-service, as the
// Estimate API reads them (ADR-0024: a fresh Estimate before the sweep): against the pair's minimum and maximum, both
// included (#30), and within them, the fresh Estimate for the amount received against the original Estimate (#32). A
// drift beyond the threshold moves the Exchange to Awaiting Approval through the command handler; nothing else is
// written. Once the sweep is requested, Awaiting Approval entered, or a refund for the amount due, it answers from the
// record without a read, so the Activity can run again. A venue-service failure is thrown; the Workflow decides
// whether the Activity is tried again.
@Slf4j
@Service
@RequiredArgsConstructor
public class AmountReceivedChecker {

  private final ExchangeRepository exchanges;
  private final Estimator estimator;
  private final ApprovalThreshold approvalThreshold;
  private final ExchangeCommandHandler commandHandler;

  // Throws ExchangeNotFoundException when no Exchange has the ID.
  public AmountCheckResult check(UUID exchangeId) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.hasBeen(Exchange.Stage.SWEEP_TRIGGERED)) {
      return AmountCheckResult.of(AmountCheck.WITHIN_LIMITS);
    }
    if (exchange.hasBeen(Exchange.Stage.AWAITING_APPROVAL)) {
      return AmountCheckResult.drifted(Objects.requireNonNull(exchange.approval()).deadline());
    }
    if (exchange.refundReason() != null) {
      return AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS);
    }
    var received = exchange.amountReceived();
    var quote = estimator.quote(exchange.pair(), received);
    var limits = quote.limits();
    var estimate = quote.estimate();
    if (estimate == null) {
      log.info("Amount received checked exchangeId={} received={} minimum={} maximum={} check={}", exchangeId,
        received, limits.minimum(), limits.maximum(), AmountCheck.OUTSIDE_LIMITS);
      return AmountCheckResult.of(AmountCheck.OUTSIDE_LIMITS);
    }
    if (!exchange.hasDrifted(estimate.receive(), approvalThreshold)) {
      log.info("Amount received checked exchangeId={} received={} minimum={} maximum={} original={} fresh={} check={}",
        exchangeId, received, limits.minimum(), limits.maximum(), exchange.receiveAmount(), estimate.receive(),
        AmountCheck.WITHIN_LIMITS);
      return AmountCheckResult.of(AmountCheck.WITHIN_LIMITS);
    }
    return AmountCheckResult.drifted(commandHandler.awaitApproval(exchangeId, estimate.receive()));
  }
}
