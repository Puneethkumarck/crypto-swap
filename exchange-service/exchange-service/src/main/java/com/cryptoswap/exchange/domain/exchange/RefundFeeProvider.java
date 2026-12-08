package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;

public interface RefundFeeProvider {

  CryptoAmount refundFeeOf(Asset asset);
}
