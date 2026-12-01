package com.cryptoswap.custody.application.config;

import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.TEST_WALLETS;
import static com.cryptoswap.custody.test.fixtures.WebhookFixtures.bitGoProperties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import java.util.EnumMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BitGoPropertiesTest {

  @ParameterizedTest
  @ValueSource(strings = {"https://custody.example.invalid", "https://custody.example.invalid/",
    "https://custody.example.invalid//"})
  void shouldJoinTheBaseUrlAndTheRouteWithOneSlash(String webhookBaseUrl) {
    // given
    var properties = bitGoProperties(webhookBaseUrl);

    // when
    var url = properties.transferWebhookUrl();

    // then
    assertThat(url).isEqualTo("https://custody.example.invalid/webhooks/bitgo/transfers");
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://example.invalid/custody", "https://example.invalid/custody/"})
  void shouldKeepABasePath(String webhookBaseUrl) {
    // given
    var properties = bitGoProperties(webhookBaseUrl);

    // when
    var url = properties.transferWebhookUrl();

    // then
    assertThat(url).isEqualTo("https://example.invalid/custody/webhooks/bitgo/transfers");
  }

  @Test
  void shouldRefuseWalletsThatLeaveAnAssetOut() {
    // given
    var wallets = new EnumMap<>(TEST_WALLETS);
    wallets.remove(Asset.USDC_ERC20);
    wallets.remove(Asset.ETH);

    // when
    var thrown = catchThrowable(() -> bitGoProperties("https://custody.example.invalid", wallets));

    // then
    assertThat(thrown).isInstanceOf(IllegalArgumentException.class)
      .hasMessage("No BitGo wallet is configured for [ETH, USDC_ERC20]");
  }

  @Test
  void shouldPrintNoCredential() {
    // given
    var properties = bitGoProperties("https://custody.example.invalid");

    // when
    var printed = properties.toString();

    // then
    assertThat(printed).doesNotContain(BitGoStubs.ACCESS_TOKEN, "test-bitgo-webhook-secret",
      BitGoStubs.BTC_PASSPHRASE, BitGoStubs.ETH_PASSPHRASE, BitGoStubs.BTC_HOLDING.walletPassphrase(),
      BitGoStubs.ETH_HOLDING.walletPassphrase()).contains(BitGoStubs.BTC_HOLDING.address());
  }

  @Test
  void shouldSendATokenUnderItsTransferCoin() {
    // when
    var coin = TEST_WALLETS.get(Asset.USDT_ERC20).transferCoinOrCoin();

    // then
    assertThat(coin).isEqualTo(BitGoStubs.USDT_COIN);
  }
}
