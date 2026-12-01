package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.transfer.model.core.NetworkFeeEstimate;
import com.cryptoswap.custody.domain.wallet.Wallet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// What one transfer of an Asset would cost in network fees now, so a refund's cost is known
// before it is sent. Reads only the custody vendor.
@Service
@RequiredArgsConstructor
public class NetworkFeeQueryHandler {

  private final Wallet wallet;

  public NetworkFeeEstimate estimate(Asset asset) {
    return new NetworkFeeEstimate(asset, wallet.estimateNetworkFee(asset));
  }
}
