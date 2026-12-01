package com.cryptoswap.custody.domain.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.transfer.model.core.NetworkFeeEstimate;
import com.cryptoswap.custody.domain.wallet.Wallet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NetworkFeeQueryHandlerTest {

  @Mock
  private Wallet wallet;

  @InjectMocks
  private NetworkFeeQueryHandler queryHandler;

  @Test
  void shouldEstimateTheFeeOfOneTransferInTheAssetItIsPaidIn() {
    // given
    given(wallet.estimateNetworkFee(Asset.USDT_ERC20)).willReturn(CryptoAmount.of("0.003", Asset.ETH));

    // when
    var actual = queryHandler.estimate(Asset.USDT_ERC20);

    // then
    assertThat(actual).isEqualTo(new NetworkFeeEstimate(Asset.USDT_ERC20, CryptoAmount.of("0.003", Asset.ETH)));
  }

  @Test
  void shouldRefuseAFeeInAnotherAsset() {
    // given
    var fee = CryptoAmount.of("3", Asset.USDT_ERC20);

    // when / then
    assertThatThrownBy(() -> new NetworkFeeEstimate(Asset.USDT_ERC20, fee))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A fee for USDT_ERC20 is paid in ETH, not USDT_ERC20");
  }
}
