package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Requests the move of an unclaimed deposit to the holding wallet once the Workflow's holding-move timer fires (#34,
// ADR-0004). It decides from the record: a Refund Address on file is answered so the Workflow requests the refund
// instead. Otherwise, for BTC and ETH, the network fee estimate is read from custody-service first, outside any
// transaction (ADR-0024), and the command handler records the move and its request in one, or moves the Exchange to
// Failed when the deposit is too small to move. Once the move is decided nothing is read and nothing changes, so the
// Activity can run again. A custody-service failure is thrown before anything changes.
@Slf4j
@Service
@RequiredArgsConstructor
public class HoldingMoveRequester {

  private final ExchangeRepository exchanges;
  private final RefundFeeProvider refundFees;
  private final ExchangeCommandHandler commandHandler;

  // Throws ExchangeNotFoundException when no Exchange has the ID.
  public HoldingMoveStart requestMove(UUID exchangeId) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.getCurrentState() != Exchange.Stage.REFUND_ADDRESS_MISSING) {
      log.info("Move to the holding wallet already decided exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      return commandHandler.holdingMoveStart(exchange);
    }
    if (exchange.refundAddress() != null) {
      log.info("Refund Address on file when the move was due, the refund is requested instead exchangeId={}",
        exchangeId);
      return HoldingMoveStart.addressOnFile();
    }
    var asset = exchange.pair().send();
    var fee = asset.paysItsOwnNetworkFee() ? refundFees.refundFeeOf(asset) : null;
    return commandHandler.requestHoldingMove(exchangeId, fee);
  }
}
