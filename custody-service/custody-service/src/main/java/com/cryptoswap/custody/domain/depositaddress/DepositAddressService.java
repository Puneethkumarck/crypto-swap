package com.cryptoswap.custody.domain.depositaddress;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddress;
import com.cryptoswap.custody.domain.exceptions.ExchangeHoldsDepositAddressException;
import com.cryptoswap.custody.domain.wallet.Wallet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Assigns a Deposit Address to an Exchange, the one synchronous state change between services
// (ADR-0010). Not transactional: the custody vendor is called with no transaction open and no
// lock held, between the handler's two transactional steps.
@Slf4j
@Service
@RequiredArgsConstructor
public class DepositAddressService {

  private final AssignDepositAddressHandler handler;
  private final Wallet wallet;

  public DepositAddress assign(UUID exchangeId, Asset asset) {
    try {
      var fromPool = handler.assignFromPool(exchangeId, asset);
      if (fromPool.isPresent()) {
        return fromPool.get();
      }
      var issuedAddress = wallet.issueDepositAddress(asset);
      return handler.addToPoolAndAssign(exchangeId, asset, issuedAddress);
    } catch (ExchangeHoldsDepositAddressException e) {
      log.info("Deposit Address assigned by a concurrent request exchangeId={} asset={}", exchangeId, asset);
      return handler.heldBy(exchangeId, asset);
    }
  }
}
