package com.cryptoswap.exchange.infrastructure.client.custody;

import com.cryptoswap.custody.client.CustodyServiceClient;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.unassigneddeposit.NetworkFeeProvider;
import lombok.RequiredArgsConstructor;
import java.util.Objects;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class CustodyServiceNetworkFeeAdapter implements NetworkFeeProvider {

  private final CustodyServiceClient custodyServiceClient;

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public CryptoAmount estimate(Asset asset) {
    var code = CustodyServiceAddressAdapter.codeOf(asset);
    var answer = CustodyServiceNetworkFees.call(custodyServiceClient, code);
    if (!CustodyServiceNetworkFees.usable(answer, code, asset)) {
      throw DependencyUnavailableException.unusableAnswer(CustodyServiceAddressAdapter.SERVICE,
        CustodyServiceNetworkFees.UNUSABLE, null);
    }
    return new CryptoAmount(Objects.requireNonNull(answer).fee(), asset);
  }
}
