package com.cryptoswap.exchange.test.stubs.custody;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import java.util.UUID;

// One Deposit Address assignment as custody-service's route names it: the Exchange ID in the path and
// the Asset in the body.
public record DepositAddressAssignment(UUID exchangeId, AssignDepositAddressRequest request) {

  public static DepositAddressAssignment of(UUID exchangeId, AssetCode asset) {
    return new DepositAddressAssignment(exchangeId, new AssignDepositAddressRequest(asset));
  }
}
