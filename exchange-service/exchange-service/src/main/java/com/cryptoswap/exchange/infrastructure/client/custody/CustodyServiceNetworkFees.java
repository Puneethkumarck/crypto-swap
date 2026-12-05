package com.cryptoswap.exchange.infrastructure.client.custody;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.client.CustodyServiceClient;
import com.cryptoswap.custody.client.CustodyServiceUnavailableException;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.infrastructure.client.BrokenOffAnswers;
import feign.FeignException;
import org.jspecify.annotations.Nullable;

// The read of custody-service's network fee estimate that the Ops Console's return (#44) and the Exchange's refund
// (#30) share. Each adapter decides what an unusable answer is and whether it is tried again.
final class CustodyServiceNetworkFees {

  static final String UNUSABLE = "a network fee that is missing, not positive, for another Asset or with too many "
    + "decimals";

  private static final int CLIENT_ERROR = 400;
  private static final int SERVER_ERROR = 500;

  private CustodyServiceNetworkFees() {
  }

  // Only a 4xx is a refusal. No answer, a 5xx, custody-service's vendor unavailable, or a 2xx whose body cannot be
  // read is custody-service being unavailable (ADR-0019; learnings, #36).
  static @Nullable NetworkFeeResponse call(CustodyServiceClient client, AssetCode code) {
    try {
      return client.estimateNetworkFee(code);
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

  // Whether the answer is a positive fee for the Asset, paid in the Asset, with no more decimals than it has.
  static boolean usable(@Nullable NetworkFeeResponse answer, AssetCode code, Asset asset) {
    return answer != null && answer.asset() == code && answer.feeAsset() == code && answer.fee() != null
      && answer.fee().signum() > 0 && answer.fee().stripTrailingZeros().scale() <= asset.decimals();
  }
}
