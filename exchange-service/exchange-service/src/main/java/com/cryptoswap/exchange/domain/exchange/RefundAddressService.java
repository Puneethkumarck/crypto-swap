package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ActionSecretRefusedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressRefusedException;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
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
public class RefundAddressService {

  private final ExchangeRepository exchanges;
  private final ActionCredentials credentials;
  private final AddressValidator addressValidator;
  private final AddressScreening addressScreening;
  private final ExchangeCommandHandler commandHandler;

  public Exchange give(UUID exchangeId, String refundAddress, String actionSecret, IdempotencyKey key) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    if (!credentials.admits(exchange, actionSecret)) {
      log.info("Refund Address refused, the action secret is not the Exchange's exchangeId={}", exchangeId);
      throw ActionSecretRefusedException.of(exchangeId);
    }
    if (exchange.refundAddressGivenWith(refundAddress, key)) {
      log.info("Refund Address already given with this key exchangeId={}", exchangeId);
      return exchange;
    }
    if (!exchange.awaitsRefundAddress()) {
      log.info("Refund Address refused, none is wanted exchangeId={} stage={}", exchangeId,
        exchange.getCurrentState());
      throw RefundAddressNotWantedException.of(exchangeId);
    }
    var asset = exchange.pair().send();
    var verdict = addressValidator.validate(asset, refundAddress);
    if (verdict != AddressVerdict.VALID) {
      log.info("Refund Address refused by custody-service exchangeId={} verdict={}", exchangeId, verdict);
      throw InvalidAddressException.of(InvalidAddressException.Role.REFUND, asset, verdict);
    }
    var reference = ScreeningReferences.refundAddress(exchangeId, RefundAddressSource.GUEST, key.value().toString(),
      refundAddress);
    if (addressScreening.screen(reference, exchangeId, asset, refundAddress) != ScreeningDecision.PROCEED) {
      log.info("Refund Address refused by screening exchangeId={}", exchangeId);
      throw RefundAddressRefusedException.byScreening();
    }
    return commandHandler.giveRefundAddress(exchangeId, refundAddress, key);
  }
}
