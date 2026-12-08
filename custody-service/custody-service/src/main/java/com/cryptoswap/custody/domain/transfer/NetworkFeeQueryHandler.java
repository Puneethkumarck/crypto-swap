package com.cryptoswap.custody.domain.transfer;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.transfer.model.core.NetworkFeeEstimate;
import com.cryptoswap.custody.domain.wallet.Wallet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class NetworkFeeQueryHandler {

  private final Wallet wallet;

  public NetworkFeeEstimate estimate(Asset asset) {
    return new NetworkFeeEstimate(asset, wallet.estimateNetworkFee(asset));
  }
}
