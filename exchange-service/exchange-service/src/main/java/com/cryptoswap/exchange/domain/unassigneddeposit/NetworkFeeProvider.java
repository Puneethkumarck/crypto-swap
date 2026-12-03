package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;

// custody-service's current estimate of the network fee for one transfer of a BTC or ETH deposit, in the Asset
// itself. A token's fee is paid in ETH, and its return withholds nothing, so it is never asked for.
public interface NetworkFeeProvider {

  CryptoAmount estimate(Asset asset);
}
