package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.HoldingMoveStart;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class HoldingMoveRequester {

  private final ExchangeRepository exchanges;
  private final RefundFeeProvider refundFees;
  private final ExchangeCommandHandler commandHandler;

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
