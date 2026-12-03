package com.cryptoswap.exchange.infrastructure.client.custody;

import com.cryptoswap.custody.client.CustodyServiceClient;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.unassigneddeposit.NetworkFeeProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

// custody-service's network fee estimate for the return of a BTC or ETH unassigned deposit (#44), through
// custody-service-client. It is tried three times while custody-service is unavailable, then the operator gets a
// 503 and may retry. An answer that cannot be used (no fee, a fee that is not positive, one for another Asset or paid
// in another, or with more decimals than its Asset has) is custody-service being unavailable; any other refusal is
// our fault, a sanitised 500 (ADR-0019).
@Component
@RequiredArgsConstructor
class CustodyServiceNetworkFeeAdapter implements NetworkFeeProvider {

  private final CustodyServiceClient custodyServiceClient;

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public CryptoAmount estimate(Asset asset) {
    var code = CustodyServiceAddressAdapter.codeOf(asset);
    var answer = CustodyServiceAddressAdapter.call(() -> custodyServiceClient.estimateNetworkFee(code));
    if (answer == null || answer.asset() != code || answer.feeAsset() != code || answer.fee() == null
      || answer.fee().signum() <= 0 || answer.fee().stripTrailingZeros().scale() > asset.decimals()) {
      throw DependencyUnavailableException.unusableAnswer(CustodyServiceAddressAdapter.SERVICE,
        "a network fee that is missing, not positive, for another Asset or with too many decimals", null);
    }
    return new CryptoAmount(answer.fee(), asset);
  }
}
