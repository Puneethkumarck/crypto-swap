package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;

public interface FundingAddressProvider {

  String fundingAddressOf(Asset asset);
}
