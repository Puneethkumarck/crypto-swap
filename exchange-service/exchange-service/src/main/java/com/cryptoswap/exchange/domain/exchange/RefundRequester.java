package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundReason;
import com.cryptoswap.exchange.domain.exchange.model.core.ResultWait;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Requests the refund of an Exchange's deposit to its Refund Address (#30). An Exchange with no Refund Address moves
// to Refund Pending with no fee read, and once the Guest gives one its refund is requested as any other's (#31). For
// BTC and ETH the network fee estimate is read from custody-service first, outside any transaction (ADR-0024), and
// then the command handler records the refund and its request in one, or stops the Exchange when the deposit is no
// larger than the fee. Once the refund is decided nothing is read and nothing changes, so the Activity can run again.
// A custody-service failure is thrown before anything changes; the Workflow decides whether the Activity is tried
// again.
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundRequester {

  private final ExchangeRepository exchanges;
  private final RefundFeeProvider refundFees;
  private final ExchangeCommandHandler commandHandler;

  // Returns what the Workflow waits for, or none when no refund transfer was requested. Throws
  // ExchangeNotFoundException when no Exchange has the ID.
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
