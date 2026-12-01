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
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"BAD_REQUEST", "UNAUTHORIZED", "NOT_FOUND"})
  void shouldReportARefusedIssueAsAClientFailure(HttpStatus status) {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, status);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletClientException.class)
      .hasMessage("The custody vendor refused to issue an address for BTC");
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"SERVICE_UNAVAILABLE", "TOO_MANY_REQUESTS", "I_AM_A_TEAPOT"})
  void shouldReportAFailedIssueAsAServerFailure(HttpStatus status) {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, status);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not issue an address for BTC");
  }

  @Test
  void shouldReportABrokenConnectionAsAServerFailure() {
    // given
    bitGo.stubCreateAddressConnectionReset(BTC_ADDRESS_CALL);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC)).isInstanceOf(WalletServerException.class);
  }

  // The test profile's read timeout is 1 s.
  @Test
  void shouldReportATimeoutAsAServerFailure() {
    // given
    bitGo.stubCreateAddressAfter(BTC_ADDRESS_CALL, SOME_BTC_BECH32_ADDRESS, Duration.ofSeconds(3));

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not issue an address for BTC");
  }

  // ADR-0019: only a timeout, an unreachable vendor or a 5xx answers 503; a broken answer is a
  // sanitised 500.
  @ParameterizedTest
  @MethodSource("brokenAnswers")
  void shouldReportAnUnreadableIssueAnswerAsUnexpected(HttpStatus status, String body) {
    // given
    bitGo.stubCreateAddressAnswering(BTC_ADDRESS_CALL, status, body);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: an unreadable answer to an issue for BTC");
  }

  @ParameterizedTest
  @MethodSource("brokenAnswers")
  void shouldReportAnUnreadableCheckAnswerAsUnexpected(HttpStatus status, String body) {
    // given
    bitGo.stubVerifyAddressAnswering(BTC_COIN, SOME_BTC_BECH32_ADDRESS, status, body);

    // when / then
    assertThatThrownBy(() -> adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: an unreadable answer to a check for BTC");
  }

  @Test
  void shouldReportAnAnswerWithoutAnAddressAsUnexpected() {
    // given
    bitGo.stubCreateAddressWithoutAddress(BTC_ADDRESS_CALL);

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: no address for BTC");
  }

  // ADR-0019: a 4xx refuses our own configuration, so BitGo's answer is logged at ERROR.
  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void shouldLogARefusalWithBitGosAnswerAtError(CapturedOutput output) {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, HttpStatus.NOT_FOUND);

    // when
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.BTC)).isInstanceOf(WalletClientException.class);

    // then
    assertThat(output.getAll())
      .containsPattern(
        "ERROR .*BitGo refused to issue an address asset=BTC coin=btc status=404 answer=.*wallet not found")
      .doesNotContain(BitGoStubs.ACCESS_TOKEN);
  }

  @Test
  void shouldKeepTheTokenOutOfAFailure() {
    // given no stub, so WireMock answers 404

    // when / then
    assertThatThrownBy(() -> adapter.issueDepositAddress(Asset.ETH))
      .isInstanceOf(WalletClientException.class)
      .hasMessageNotContaining(BitGoStubs.ACCESS_TOKEN);
  }

  @ParameterizedTest
  @MethodSource("vendorAnswers")
  void shouldVerifyAnAddressWithTheVendor(Asset asset, String coin, String address, boolean vendorAnswer) {
    // given
    bitGo.stubVerifyAddress(coin, address, vendorAnswer);

    // when
    var valid = adapter.isValidAddress(asset, address);

    // then
    assertThat(valid).isEqualTo(vendorAnswer);
  }

  @Test
  void shouldReportARefusedCheckAsAClientFailure() {
    // given
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_BECH32_ADDRESS, HttpStatus.BAD_REQUEST);

    // when / then
    assertThatThrownBy(() -> adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(WalletClientException.class)
      .hasMessage("The custody vendor refused to verify an address for BTC");
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"INTERNAL_SERVER_ERROR", "TOO_MANY_REQUESTS", "I_AM_A_TEAPOT"})
  void shouldReportAFailedCheckAsAServerFailure(HttpStatus status) {
    // given
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_BECH32_ADDRESS, status);

    // when / then
    assertThatThrownBy(() -> adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not verify an address for BTC");
  }

  @Test
  void shouldReportACheckWithoutAnAnswerAsUnexpected() {
    // given
    bitGo.stubVerifyAddressWithoutAnswer(BTC_COIN, SOME_BTC_BECH32_ADDRESS);

    // when / then
    assertThatThrownBy(() -> adapter.isValidAddress(Asset.BTC, SOME_BTC_BECH32_ADDRESS))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: no isValid for BTC");
  }

  private static Stream<Arguments> brokenAnswers() {
    return Stream.of(
      Arguments.of(HttpStatus.OK, "<html>not json</html>"),
      Arguments.of(HttpStatus.OK, "{\"address\": "),
      Arguments.of(HttpStatus.NOT_MODIFIED, ""));
  }

  private static Stream<Arguments> vendorAnswers() {
    return Stream.of(
      Arguments.of(Asset.USDT_ERC20, ETH_COIN, SOME_ETH_ADDRESS, true),
      Arguments.of(Asset.BTC, BTC_COIN, SOME_BTC_BECH32_ADDRESS, false));
  }
}
