package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotSettableException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressRefusedException;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundAddressOrder;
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
public class OperatorRefundAddressService {

  private final ExchangeRepository exchanges;
  private final AddressValidator addressValidator;
  private final AddressScreening addressScreening;
  private final ExchangeOperatorCommandHandler commandHandler;

  public Exchange set(UUID exchangeId, RefundAddressOrder order, UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (exchange.refundAddressSetWith(order)) {
      log.info("Operator's Refund Address replayed exchangeId={}", exchangeId);
      return exchange;
    }
    if (!exchange.refundAddressSettable()) {
      log.info("Operator's Refund Address refused, too late exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      throw RefundAddressNotSettableException.of(exchangeId);
    }
    var asset = exchange.pair().send();
    var verdict = addressValidator.validate(asset, order.refundAddress());
    if (verdict != AddressVerdict.VALID) {
      log.info("Operator's Refund Address refused by custody-service exchangeId={} verdict={}", exchangeId, verdict);
      throw InvalidAddressException.of(InvalidAddressException.Role.REFUND, asset, verdict);
    }
    var reference = ScreeningReferences.refundAddress(exchangeId, RefundAddressSource.OPERATOR,
      order.idempotencyKey(), order.refundAddress());
    if (addressScreening.screen(reference, exchangeId, asset, order.refundAddress()) != ScreeningDecision.PROCEED) {
      log.info("Operator's Refund Address refused by screening exchangeId={}", exchangeId);
      throw RefundAddressRefusedException.byScreening();
    }
    return commandHandler.setRefundAddress(exchangeId, order, operator);
  }
}
