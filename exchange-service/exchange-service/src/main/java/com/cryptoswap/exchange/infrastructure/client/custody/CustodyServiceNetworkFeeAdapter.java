package com.cryptoswap.exchange.infrastructure.client.custody;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.client.CustodyServiceClient;
import com.cryptoswap.custody.client.CustodyServiceUnavailableException;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.unassigneddeposit.NetworkFeeProvider;
import com.cryptoswap.exchange.infrastructure.client.BrokenOffAnswers;
import feign.FeignException;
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

  private static final int CLIENT_ERROR = 400;
  private static final int SERVER_ERROR = 500;

  private final CustodyServiceClient custodyServiceClient;

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public CryptoAmount estimate(Asset asset) {
    var code = CustodyServiceAddressAdapter.codeOf(asset);
    var answer = call(code);
    if (answer == null || answer.asset() != code || answer.feeAsset() != code || answer.fee() == null
      || answer.fee().signum() <= 0 || answer.fee().stripTrailingZeros().scale() > asset.decimals()) {
      throw DependencyUnavailableException.unusableAnswer(CustodyServiceAddressAdapter.SERVICE,
        "a network fee that is missing, not positive, for another Asset or with too many decimals", null);
    }
    return new CryptoAmount(answer.fee(), asset);
  }

  // Only a 4xx is a refusal. No answer, a 5xx, custody-service's vendor unavailable, or a 2xx whose body cannot be
  // read is custody-service being unavailable (ADR-0019; learnings, #36).
  private NetworkFeeResponse call(AssetCode code) {
    try {
      return custodyServiceClient.estimateNetworkFee(code);
    } catch (CustodyServiceUnavailableException e) {
      throw DependencyUnavailableException.vendorUnavailable(CustodyServiceAddressAdapter.SERVICE, e);
    } catch (FeignException e) {
      var status = e.status();
      if (!BrokenOffAnswers.brokenOff(e) && status >= CLIENT_ERROR && status < SERVER_ERROR) {
        throw DependencyRefusedException.refused(CustodyServiceAddressAdapter.SERVICE, status, null, e);
      }
      throw DependencyUnavailableException.of(CustodyServiceAddressAdapter.SERVICE, Math.max(status, 0), e);
    }
  }
}
