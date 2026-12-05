package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;

// custody-service's current estimate of the network fee for the refund of a BTC or ETH deposit (#30), in the Asset
// itself, read fresh by the Activity that requests the refund (ADR-0024). A token's fee is paid in ETH and its refund
// withholds nothing, so it is never asked for. Throws DependencyRefusedException when custody-service refuses the call
// or gives an answer that cannot be used, which is not retried, and DependencyUnavailableException when it cannot
// answer.
public interface RefundFeeProvider {

  CryptoAmount refundFeeOf(Asset asset);
}
