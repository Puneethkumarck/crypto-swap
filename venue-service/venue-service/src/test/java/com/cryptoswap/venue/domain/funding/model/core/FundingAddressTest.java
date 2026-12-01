package com.cryptoswap.venue.domain.funding.model.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import org.junit.jupiter.api.Test;

class FundingAddressTest {

  @Test
  void shouldHoldTheAssetAndItsAddress() {
    // when
    var address = new FundingAddress(Asset.BTC, "1HPn8Rx2y6nNSfagQBKy27GB99Vbzg89wv");

    // then
    assertThat(address.asset()).isEqualTo(Asset.BTC);
    assertThat(address.address()).isEqualTo("1HPn8Rx2y6nNSfagQBKy27GB99Vbzg89wv");
  }

  @Test
  void shouldRefuseABlankAddress() {
    // when / then
    assertThatThrownBy(() -> new FundingAddress(Asset.BTC, " "))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A funding address of BTC cannot be blank");
  }
}
