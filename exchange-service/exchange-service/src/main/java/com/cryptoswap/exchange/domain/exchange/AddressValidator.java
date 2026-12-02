package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.AddressVerdict;

// Judges whether an address can receive an Asset on its network (custody-service).
public interface AddressValidator {

  AddressVerdict validate(Asset asset, String address);
}
