package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundFeeQuote;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExtraDepositStepper {

  private static final int MOST_STEPS = 3;

  private final ExchangeRepository exchanges;
  private final RefundFeeProvider refundFees;
  private final ExchangeCommandHandler commandHandler;

  public ExtraDepositStep next(UUID exchangeId, String transferId) {
    var exchange = find(exchangeId);
    for (var steps = 1;; steps++) {
      var status = exchange.requireExtraDeposit(transferId).getCurrentState();
      var step = commandHandler.nextExtraDepositStep(exchangeId, transferId);
      if (!ExtraDepositStep.WAITING_FOR_A_CHANGE.equals(step) || steps == MOST_STEPS) {
        return step;
      }
      exchange = find(exchangeId);
      if (exchange.requireExtraDeposit(transferId).getCurrentState() == status) {
        return step;
      }
    }
  }

  private Exchange find(UUID exchangeId) {
    return exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
  }

  public void applyScreening(UUID exchangeId, String transferId, String reference, ScreeningDecision decision) {
    var exchange = find(exchangeId);
    var record = exchange.requireExtraDeposit(transferId);
    var fee = RefundFeeQuote.NOT_READ;
    if (record.needsRefundFeeOn(reference, decision, exchange.refundAddress())) {
      fee = quoteOf(exchangeId, transferId, record.amount().asset());
    }
    commandHandler.applyExtraDepositScreening(exchangeId, transferId, reference, decision, fee);
  }

  public void wakeUp(UUID exchangeId, String transferId, Instant wakeAt) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    var record = exchange.requireExtraDeposit(transferId);
    if (record.getCurrentState() != ExtraDeposit.Status.REFUND_ADDRESS_MISSING) {
      commandHandler.releaseAddressAfterCooldown(exchangeId, transferId, wakeAt);
      return;
    }
    var fee = RefundFeeQuote.NOT_READ;
    if (exchange.refundAddress() == null && record.needsMoveFee()) {
      fee = quoteOf(exchangeId, transferId, record.amount().asset());
    }
    commandHandler.moveExtraDepositToHolding(exchangeId, transferId, fee);
  }

  private RefundFeeQuote quoteOf(UUID exchangeId, String transferId, Asset asset) {
    try {
      return RefundFeeQuote.of(refundFees.refundFeeOf(asset));
    } catch (DependencyRefusedException | DependencyUnavailableException e) {
      log.warn("No network-fee estimate for the cooldown deposit exchangeId={} transferId={}",
        exchangeId, transferId, e);
      return RefundFeeQuote.REFUSED;
    }
  }
}
