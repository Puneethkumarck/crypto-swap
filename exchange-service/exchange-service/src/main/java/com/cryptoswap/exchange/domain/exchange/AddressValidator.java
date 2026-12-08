package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;

public interface AddressValidator {

  AddressVerdict validate(Asset asset, String address);
}
