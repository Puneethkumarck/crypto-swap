package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.exceptions.DepositNotReturnableException;
import com.cryptoswap.exchange.domain.exceptions.InvalidAddressException;
import com.cryptoswap.exchange.domain.exceptions.UnassignedDepositNotFoundException;
import com.cryptoswap.exchange.domain.exchange.AddressValidator;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.ReturnOrder;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

// An operator's return of an unassigned deposit (#44). The calls to custody-service run before any transaction, so
// no lock is held while they wait: the deposit is read (404), a replay of the latest return is answered as it is,
// a deposit that cannot be returned now is refused (409), the address is checked for the deposit's Asset (400), and
// for BTC and ETH the network fee is estimated (503 when custody-service cannot answer). The change itself, under a
// lock, is UnassignedDepositCommandHandler's.
@Slf4j
@Service
@RequiredArgsConstructor
public class UnassignedDepositReturnService {

  private final UnassignedDepositRepository deposits;
  private final AddressValidator addressValidator;
  private final NetworkFeeProvider networkFees;
  private final UnassignedDepositCommandHandler commandHandler;

  public UnassignedDeposit requestReturn(UUID publicId, ReturnOrder order) {
    var deposit = deposits.findByPublicId(publicId).orElseThrow(() -> UnassignedDepositNotFoundException.of(publicId));
    if (deposit.isReplayOf(order)) {
      log.info("Return of an unassigned deposit replayed publicId={} status={}", publicId,
        deposit.getCurrentState());
      return deposit;
    }
    if (!deposit.isReturnable()) {
      throw new DepositNotReturnableException(deposit);
    }
    var asset = deposit.amount().asset();
    var verdict = addressValidator.validate(asset, order.destinationAddress());
    if (verdict != AddressVerdict.VALID) {
      throw InvalidAddressException.of(InvalidAddressException.Role.RETURN, asset, verdict);
    }
    var fee = UnassignedDeposit.paysItsOwnFee(asset) ? networkFees.estimate(asset) : null;
    return commandHandler.requestReturn(publicId, order, fee);
  }
}
