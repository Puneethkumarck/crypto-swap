package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressRefusedException;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.HeldRefundAddressOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences.RefundAddressSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class HeldRefundAddressService {

  private final ExchangeRepository exchanges;
  private final AddressScreening addressScreening;
  private final ExchangeOperatorCommandHandler commandHandler;

  public Exchange decide(UUID exchangeId, HeldRefundAddressOrder order, UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.heldRefundAddressDecidedWith(order)) {
      log.info("Decision on a held Refund Address replayed exchangeId={} outcome={}", exchangeId, order.outcome());
      return exchange;
    }
    exchange.requireHeldRefundAddress(order.refundAddress());
    if (order.outcome() == HeldRefundAddressOutcome.RELEASE) {
      var reference = ScreeningReferences.refundAddress(exchangeId, RefundAddressSource.RELEASE,
        order.idempotencyKey(), order.refundAddress());
      if (addressScreening.screen(reference, exchangeId, exchange.pair().send(),
        order.refundAddress()) != ScreeningDecision.PROCEED) {
        log.info("Release of a held Refund Address refused by screening exchangeId={}", exchangeId);
        throw RefundAddressRefusedException.byScreening();
      }
    }
    return commandHandler.decideHeldRefundAddress(exchangeId, order, operator);
  }
}
