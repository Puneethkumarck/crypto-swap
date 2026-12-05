package com.cryptoswap.exchange.infrastructure.client.custody;

import com.cryptoswap.custody.client.CustodyServiceClient;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exchange.RefundFeeProvider;
import lombok.RequiredArgsConstructor;
import java.util.Objects;
import org.springframework.stereotype.Component;

// custody-service's network fee estimate for the refund of a BTC or ETH deposit (#30), through
// custody-service-client. Called once: the Exchange Workflow bounds the retries of the Activity that reads it
// (ADR-0024). A 4xx and an answer that cannot be used are refusals, which the Workflow does not retry; no answer, a
// 5xx, custody-service's vendor unavailable or a body broken off is custody-service being unavailable, which it does.
@Component
@RequiredArgsConstructor
class CustodyServiceRefundFeeAdapter implements RefundFeeProvider {

  private final CustodyServiceClient custodyServiceClient;

  @Override
  public CryptoAmount refundFeeOf(Asset asset) {
    var code = CustodyServiceAddressAdapter.codeOf(asset);
    var answer = CustodyServiceNetworkFees.call(custodyServiceClient, code);
    if (!CustodyServiceNetworkFees.usable(answer, code, asset)) {
      throw DependencyRefusedException.unusableAnswer(CustodyServiceAddressAdapter.SERVICE,
        CustodyServiceNetworkFees.UNUSABLE, null);
    }
    return new CryptoAmount(Objects.requireNonNull(answer).fee(), asset);
  }
}
