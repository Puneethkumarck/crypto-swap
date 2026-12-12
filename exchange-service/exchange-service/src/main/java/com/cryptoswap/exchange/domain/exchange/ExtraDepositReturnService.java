package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotActionableException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.ReturnDestinationRefusedException;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningReferences;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionCommandHandler;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.unassigneddeposit.NetworkFeeProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExtraDepositReturnService {

  private final ExchangeRepository exchanges;
  private final AddressValidator addressValidator;
  private final NetworkFeeProvider networkFees;
  private final AddressScreening addressScreening;
  private final ExchangeOperatorCommandHandler commandHandler;
  private final OperatorActionCommandHandler actionCommandHandler;
  private final Clock clock;

  public Exchange orderReturn(UUID exchangeId, UUID depositId, String idempotencyKey, String destinationAddress,
    String reason, UserDetails operator) {
    var exchange = exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
    var record = exchange.extraDepositById(depositId)
      .orElseThrow(() -> ExtraDepositNotFoundException.of(exchangeId, depositId));
    var unpriced = order(ExtraDepositOrderKind.RETURN, idempotencyKey, destinationAddress, reason, operator, null);
    if (record.isReplayOf(unpriced)) {
      log.info("Return of an extra deposit replayed exchangeId={} depositId={}", exchangeId, depositId);
      return exchange;
    }
    if (!record.isReturnable()) {
      throw ExtraDepositNotActionableException.of(record, ExtraDepositOrderKind.RETURN);
    }
    var asset = record.amount().asset();
    var verdict = addressValidator.validate(asset, destinationAddress);
    if (verdict != AddressVerdict.VALID) {
      throw InvalidAddressException.of(InvalidAddressException.Role.RETURN, asset, verdict);
    }
    var reference = ScreeningReferences.extraDepositReturn(exchangeId, depositId, idempotencyKey, destinationAddress);
    if (addressScreening.screen(reference, exchangeId, asset, destinationAddress) != ScreeningDecision.PROCEED) {
      log.info("Return destination of an extra deposit refused by screening exchangeId={} depositId={}", exchangeId,
        depositId);
      actionCommandHandler.recordReturnRefused(operator,
        new OperatorActionSubject(SubjectType.EXCHANGE, exchangeId.toString()), reason);
      throw ReturnDestinationRefusedException.byScreening();
    }
    var fee = asset.paysItsOwnNetworkFee() ? networkFees.estimate(asset) : null;
    return commandHandler.orderExtraDeposit(exchangeId, depositId,
      order(ExtraDepositOrderKind.RETURN, idempotencyKey, destinationAddress, reason, operator, fee), operator);
  }

  public Exchange orderClose(UUID exchangeId, UUID depositId, String idempotencyKey, String reason,
    UserDetails operator) {
    return commandHandler.orderExtraDeposit(exchangeId, depositId,
      order(ExtraDepositOrderKind.CLOSE, idempotencyKey, null, reason, operator, null), operator);
  }

  public Exchange orderRetry(UUID exchangeId, UUID depositId, String idempotencyKey, String reason,
    UserDetails operator) {
    return commandHandler.orderExtraDeposit(exchangeId, depositId,
      order(ExtraDepositOrderKind.RETRY, idempotencyKey, null, reason, operator, null), operator);
  }

  private ExtraDepositOrder order(ExtraDepositOrderKind kind, String idempotencyKey,
    @Nullable String destinationAddress, String reason, UserDetails operator,
    @Nullable CryptoAmount fee) {
    return new ExtraDepositOrder(kind, idempotencyKey, destinationAddress, reason, operator.name(), fee,
      clock.instant().truncatedTo(ChronoUnit.MICROS), false);
  }
}
