package com.cryptoswap.venue.domain.funding;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.funding.model.core.FundingAddress;

public interface FundingAddressProvider {

  FundingAddress fundingAddress(Asset asset);
}
