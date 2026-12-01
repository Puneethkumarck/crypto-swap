package com.cryptoswap.custody.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import org.junit.jupiter.api.Test;

class BitGoPropertiesTest {

  @Test
  void shouldPrintNoCredential() {
    // given
    var properties = new BitGoProperties("http://bitgo.invalid", "the-token", "the-secret", BitGoStubs.TEST_WALLETS);

    // when
    var printed = properties.toString();

    // then
    assertThat(printed).doesNotContain("the-token", "the-secret", BitGoStubs.BTC_PASSPHRASE,
      BitGoStubs.ETH_PASSPHRASE, BitGoStubs.BTC_HOLDING.walletPassphrase(),
      BitGoStubs.ETH_HOLDING.walletPassphrase()).contains(BitGoStubs.BTC_HOLDING.address());
  }

  @Test
  void shouldSendATokenUnderItsTransferCoin() {
    // when
    var coins = BitGoStubs.TEST_WALLETS.get(Asset.USDT_ERC20)
      .transferCoinOrCoin();

    // then
    assertThat(coins).isEqualTo(BitGoStubs.USDT_COIN);
  }
}
