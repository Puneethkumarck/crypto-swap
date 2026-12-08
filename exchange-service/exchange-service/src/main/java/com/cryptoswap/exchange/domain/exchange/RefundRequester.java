package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RefundRequester {

  private final ExchangeRepository exchanges;
  private final RefundFeeProvider refundFees;
  private final ExchangeCommandHandler commandHandler;

  public Optional<ResultWait> requestRefund(UUID exchangeId, RefundReason reason) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.isRefundDecided()) {
      log.info("Refund already decided exchangeId={} stage={}", exchangeId, exchange.getCurrentState());
      return commandHandler.refundWait(exchange);
    }
    if (exchange.refundAddress() == null) {
      return commandHandler.stopWithoutRefundAddress(exchangeId, reason);
    }
    var asset = exchange.pair().send();
    var fee = asset.paysItsOwnNetworkFee() ? refundFees.refundFeeOf(asset) : null;
    return commandHandler.requestRefund(exchangeId, reason, fee);
  }
}
