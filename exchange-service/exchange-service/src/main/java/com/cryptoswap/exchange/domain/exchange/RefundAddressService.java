package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exceptions.ActionSecretRefusedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotWantedException;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Takes the Refund Address a Guest gives an Exchange in Refund Pending (#31). Not transactional: it asks
// custody-service to check the address first, as creation does, and the command handler then records it in one
// transaction. The action secret, or an action token made for the Exchange (ActionCredentials, #41), is checked before
// anything else, so a caller without it learns nothing of the Exchange's Stage and reaches no other service (ADR-0009).
// A retry with the Idempotency-Key and address already recorded is answered with the Exchange as it is (Architecture
// standard, Idempotency keys); the Stage comes next, so a request that cannot be taken asks custody-service nothing.
// The secret, its hash and the address are never logged.
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundAddressService {

  private final ExchangeRepository exchanges;
  private final ActionCredentials credentials;
  private final AddressValidator addressValidator;
  private final ExchangeCommandHandler commandHandler;

  // Returns the Exchange with the address recorded. Throws ExchangeNotFoundException when no Exchange has the ID,
  // ActionSecretRefusedException when it is neither the Exchange's secret nor one of its tokens, IdempotencyException
  // when the key came with another address, RefundAddressNotWantedException when it waits for no Refund Address,
  // InvalidAddressException when custody-service judges the address not valid for the Asset sent, and custody-service's
  // failure when it cannot answer.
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
    return commandHandler.giveRefundAddress(exchangeId, refundAddress, key);
  }
}
