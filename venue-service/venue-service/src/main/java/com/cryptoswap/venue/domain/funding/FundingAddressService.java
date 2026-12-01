package com.cryptoswap.venue.domain.funding;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.funding.model.core.FundingAddress;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// Where on the Venue to sweep an Asset (ADR-0002), asked of the Venue each time: a stale address
// would lose a sweep.
@Service
@RequiredArgsConstructor
public class FundingAddressService {

  private final FundingAddressProvider venue;

  public FundingAddress fundingAddress(Asset asset) {
    return venue.fundingAddress(asset);
  }
}
