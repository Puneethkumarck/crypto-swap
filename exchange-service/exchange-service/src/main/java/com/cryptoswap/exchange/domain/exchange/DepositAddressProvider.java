package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.util.UUID;

public interface DepositAddressProvider {

  String assign(UUID exchangeId, Asset asset);
}
