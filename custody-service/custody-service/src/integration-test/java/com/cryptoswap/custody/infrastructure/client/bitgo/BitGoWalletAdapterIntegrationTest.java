package com.cryptoswap.custody.infrastructure.client.bitgo;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_ADDRESS_CALL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_ADDRESS_CALL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.exceptions.WalletUnavailableException;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

class BitGoWalletAdapterIntegrationTest extends FullContextIntegrationTest {

  private final BitGoWalletAdapter adapter;
  private final BitGoStubs bitGo;

  @Autowired
  BitGoWalletAdapterIntegrationTest(ObjectMapper objectMapper, BitGoWalletAdapter adapter) {
    super(objectMapper);
    this.adapter = adapter;
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldIssueABitcoinAddressFromTheBitcoinWallet() {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, SOME_BTC_BECH32_ADDRESS);

    // when
    var address = adapter.issueDepositAddress(Asset.BTC);

    // then
    assertThat(address).isEqualTo(SOME_BTC_BECH32_ADDRESS);
  }

  @ParameterizedTest
  @EnumSource(value = Asset.class, names = {"ETH", "USDT_ERC20", "USDC_ERC20"})
  void shouldIssueEthereumNetworkAddressesFromTheEthereumWallet(Asset asset) {
    // given
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS);

    // when
    var address = adapter.issueDepositAddress(asset);

    // then
    assertThat(address).isEqualTo(SOME_ETH_ADDRESS);
  }

  @Test
  void shouldReportAnErrorAnswerAsUnavailable() {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, HttpStatus.BAD_REQUEST);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletUnavailableException.class)
      .hasMessage("The custody vendor could not issue an address for BTC");
  }

  @Test
  void shouldReportABrokenConnectionAsUnavailable() {
    // given
    bitGo.stubCreateAddressConnectionReset(BTC_ADDRESS_CALL);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC)).isInstanceOf(WalletUnavailableException.class);
  }

  @Test
  void shouldReportAnAnswerWithoutAnAddressAsUnavailable() {
    // given
    bitGo.stubCreateAddressWithoutAddress(BTC_ADDRESS_CALL);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC)).isInstanceOf(WalletUnavailableException.class);
  }

  @Test
  void shouldKeepTheTokenOutOfAFailure() {
    // given no stub, so WireMock answers 404

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.ETH))
      .isInstanceOf(WalletUnavailableException.class)
      .hasMessageNotContaining(BitGoStubs.ACCESS_TOKEN);
  }

  @Test
  void shouldVerifyAnAddressWithTheVendor() {
    // given
    bitGo.stubVerifyAddress(ETH_COIN, SOME_ETH_ADDRESS, true);
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_BECH32_ADDRESS, false);

    // when
    var ethValid = adapter.isValidAddress(Asset.USDT_ERC20, SOME_ETH_ADDRESS);
    var btcValid = adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS);

    // then
    assertThat(ethValid).isTrue();
    assertThat(btcValid).isFalse();
  }

  @Test
  void shouldReportAFailedCheckAsUnavailable() {
    // given
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_BECH32_ADDRESS, HttpStatus.INTERNAL_SERVER_ERROR);

    // when / then
    assertThatThrownBy(() -> adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(WalletUnavailableException.class)
      .hasMessage("The custody vendor could not verify an address for BTC");
  }

  @Test
  void shouldReportACheckWithoutAnAnswerAsUnavailable() {
    // given
    bitGo.stubVerifyAddressWithoutAnswer(BTC_COIN, SOME_BTC_BECH32_ADDRESS);

    // when / then
    assertThatThrownBy(() -> adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(WalletUnavailableException.class);
  }
}
