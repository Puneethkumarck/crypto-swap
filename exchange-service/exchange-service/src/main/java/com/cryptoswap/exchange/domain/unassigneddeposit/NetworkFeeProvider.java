package com.cryptoswap.exchange.domain.unassigneddeposit;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;

public interface NetworkFeeProvider {

  CryptoAmount estimate(Asset asset);
}
