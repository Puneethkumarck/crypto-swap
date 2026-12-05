package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotSettableException;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundAddressOrder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

// An operator's Refund Address for a Guest who cannot give one (#42). Not transactional: before any transaction the
// Exchange is read (404), a retry of an order already applied is answered as it is, an Exchange that takes no address
// now is refused (409) and the address is checked with custody-service for the Asset sent (400, or its failure when it
// cannot answer), so a refused request asks custody-service nothing and no lock waits on it. The change is
// ExchangeOperatorCommandHandler's.
@Slf4j
@Service
@RequiredArgsConstructor
public class OperatorRefundAddressService {

  private final ExchangeRepository exchanges;
  private final AddressValidator addressValidator;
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
    return commandHandler.setRefundAddress(exchangeId, order, operator);
  }
}
