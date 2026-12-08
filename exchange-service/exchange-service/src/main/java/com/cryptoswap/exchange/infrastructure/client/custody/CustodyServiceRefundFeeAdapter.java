package com.cryptoswap.exchange.infrastructure.client.custody;

import com.cryptoswap.custody.client.CustodyServiceClient;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exchange.RefundFeeProvider;
import lombok.RequiredArgsConstructor;
import java.util.Objects;
import org.springframework.stereotype.Component;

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
