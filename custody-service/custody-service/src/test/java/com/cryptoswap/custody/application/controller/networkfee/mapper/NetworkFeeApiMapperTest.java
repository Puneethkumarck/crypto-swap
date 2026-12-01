package com.cryptoswap.custody.application.controller.networkfee.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.transfer.model.core.NetworkFeeEstimate;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class NetworkFeeApiMapperTest {

  private final NetworkFeeApiMapper mapper = new NetworkFeeApiMapperImpl();

  @Test
  void shouldNameTheAssetTheFeeIsPaidIn() {
    // given
    var estimate = new NetworkFeeEstimate(Asset.USDC_ERC20, CryptoAmount.of("0.003", Asset.ETH));

    // when
    var actual = mapper.toResponse(estimate);

    // then
    assertThat(actual).isEqualTo(new NetworkFeeResponse(AssetCode.USDC_ERC20, AssetCode.ETH,
      new BigDecimal("0.003")));
  }
}
