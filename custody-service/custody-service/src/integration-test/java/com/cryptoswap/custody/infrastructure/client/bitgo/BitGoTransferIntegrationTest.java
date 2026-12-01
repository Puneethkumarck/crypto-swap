package com.cryptoswap.custody.infrastructure.client.bitgo;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.THIRD_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.CONFIRMED;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.RECEIVE;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.SEND;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.UNCONFIRMED;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.USDC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.USDT_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.entry;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.transfer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.Credit;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import com.cryptoswap.custody.test.stubs.bitgo.GetTransferCall;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

class BitGoTransferIntegrationTest extends FullContextIntegrationTest {

  private static final TransferNotice ETH_NOTICE = new TransferNotice(Asset.ETH, SOME_TRANSFER_ID);
  private static final GetTransferCall ETH_CALL = new GetTransferCall(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID);
  private static final String SENDER = "0x0000000000000000000000000000000000000001";

  private final BitGoWalletAdapter adapter;
  private final BitGoStubs bitGo;

  @Autowired
  BitGoTransferIntegrationTest(ObjectMapper objectMapper, BitGoWalletAdapter adapter) {
    super(objectMapper);
    this.adapter = adapter;
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldReportTheCreditsToOurWalletInTheAssetsUnits() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, transfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 2, CONFIRMED,
      RECEIVE, List.of(entry(SENDER, null, "-500000000000000000"),
        entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "500000000000000000"))));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    var expected = new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 2, true, true,
      List.of(new Credit(SOME_ETH_ADDRESS, CryptoAmount.of("0.5", Asset.ETH))));
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldLeaveOutAddressesOfOtherWalletsAndEntriesThatDoNotGainValue() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, transfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 0, UNCONFIRMED,
      RECEIVE, List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "1000000000000000000"),
        entry(OTHER_ETH_ADDRESS, "0123456789abcdef0123456789abcdef", "1"),
        entry(THIRD_ETH_ADDRESS, ETH_WALLET_ID, "0"))));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual.credits()).containsExactly(new Credit(SOME_ETH_ADDRESS, CryptoAmount.of("1", Asset.ETH)));
  }

  @Test
  void shouldReportEveryAddressOfOurWalletATransferCredits() {
    // given
    var call = new GetTransferCall(BTC_COIN, BTC_WALLET_ID, SOME_TRANSFER_ID);
    bitGo.stubGetTransfer(call, transfer(BTC_COIN, BTC_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 1, CONFIRMED,
      RECEIVE, List.of(entry(SOME_BTC_BECH32_ADDRESS, BTC_WALLET_ID, "150000"),
        entry(SOME_BTC_LEGACY_ADDRESS, BTC_WALLET_ID, "2500000000"))));

    // when
    var actual = adapter.fetchTransfer(new TransferNotice(Asset.BTC, SOME_TRANSFER_ID));

    // then
    assertThat(actual.credits()).containsExactly(
      new Credit(SOME_BTC_BECH32_ADDRESS, CryptoAmount.of("0.0015", Asset.BTC)),
      new Credit(SOME_BTC_LEGACY_ADDRESS, CryptoAmount.of("25", Asset.BTC)));
  }

  @Test
  void shouldFetchATokenTransferUnderTheTokensCoin() {
    // given
    var call = new GetTransferCall(USDT_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID);
    bitGo.stubGetTransfer(call, transfer(USDT_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 0, UNCONFIRMED,
      RECEIVE, List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "250000000"))));

    // when
    var actual = adapter.fetchTransfer(new TransferNotice(Asset.USDT_ERC20, SOME_TRANSFER_ID));

    // then
    assertThat(actual.credits())
      .containsExactly(new Credit(SOME_ETH_ADDRESS, CryptoAmount.of("250", Asset.USDT_ERC20)));
  }

  @Test
  void shouldReportTheAssetTheVendorSaysArrived() {
    // given
    var call = new GetTransferCall(USDT_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID);
    bitGo.stubGetTransfer(call, transfer(USDC_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 0, UNCONFIRMED,
      RECEIVE, List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "12500000"))));

    // when
    var actual = adapter.fetchTransfer(new TransferNotice(Asset.USDT_ERC20, SOME_TRANSFER_ID));

    // then
    assertThat(actual.credits())
      .containsExactly(new Credit(SOME_ETH_ADDRESS, CryptoAmount.of("12.5", Asset.USDC_ERC20)));
  }

  @Test
  void shouldReportNoCreditForACoinNoAssetUses() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, transfer("dai", ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 3, CONFIRMED,
      RECEIVE, List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "1000000000000000000"))));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual.credits()).isEmpty();
    assertThat(actual.isDeposit()).isFalse();
  }

  @Test
  void shouldReportASendAsNotIncoming() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, transfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 3, CONFIRMED,
      SEND, List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "1"))));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual.incoming()).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"failed", "removed", "replaced", "rejected", "signed", "initialized", "pendingApproval"})
  void shouldReportATransferThatIsNotOnItsWayAsNotLive(String state) {
    // given
    bitGo.stubGetTransfer(ETH_CALL, transfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 0, state,
      RECEIVE, List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "1"))));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual.live()).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "{\"id\":\"59cd72485007a239fb00282ed480da1f\",\"coin\":\"eth\",\"confirmations\":1,"
      + "\"type\":\"receive\",\"state\":\"confirmed\"}",
    "{\"id\":\"59cd72485007a239fb00282ed480da1f\",\"coin\":\"eth\",\"txid\":\"0x1\","
      + "\"type\":\"receive\",\"state\":\"confirmed\"}",
    "{\"id\":\"6a1e2b3c4d5f60718293a4b5c6d7e8f9\",\"coin\":\"eth\",\"txid\":\"0x1\",\"confirmations\":1}",
    "{\"id\":\"59cd72485007a239fb00282ed480da1f\",\"coin\":\"eth\",\"txid\":\"0x1\",\"confirmations\":1,"
      + "\"type\":\"receive\",\"state\":\"confirmed\",\"entries\":[{\"address\":\"0xa\","
      + "\"wallet\":\"fedcba9876543210fedcba9876543210\",\"valueString\":\"1.5\"}]}",
    "{\"id\":\"59cd72485007a239fb00282ed480da1f\",\"coin\":\"eth\",\"txid\":\"0x1\",\"confirmations\":1,"
      + "\"type\":\"receive\",\"state\":\"confirmed\",\"entries\":[{\"address\":\"0xa\","
      + "\"wallet\":\"fedcba9876543210fedcba9876543210\"}]}",
    "{\"id\":\"59cd72485007a239fb00282ed480da1f\",\"coin\":\"eth\",\"txid\":\"0x1\",\"confirmations\":1,"
      + "\"type\":\"receive\",\"state\":\"confirmed\",\"entries\":[{"
      + "\"wallet\":\"fedcba9876543210fedcba9876543210\",\"valueString\":\"5\"}]}",
    "{\"id\":\"59cd72485007a239fb00282ed480da1f\",\"coin\":\"eth\",\"txid\":\"0x1\",\"confirmations\":1,"
      + "\"type\":\"receive\",\"state\":\"confirmed\",\"entries\":[{\"address\":\"0xa\","
      + "\"wallet\":\"fedcba9876543210fedcba9876543210\",\"valueString\":\"many\"}]}"})
  void shouldReportAnAnswerThatBreaksTheContractAsBroken(String body) {
    // given
    bitGo.stubGetTransferAnswering(ETH_CALL, HttpStatus.OK, body);

    // when / then
    assertThatThrownBy(() -> adapter.fetchTransfer(ETH_NOTICE))
      .isInstanceOf(WalletResponseException.class)
      .hasMessageStartingWith("The custody vendor sent an unexpected response: ");
  }

  @Test
  void shouldReportASendWithoutAHashAsNotADepositRatherThanBroken() {
    // given
    bitGo.stubGetTransferAnswering(ETH_CALL, HttpStatus.OK,
      "{\"id\":\"59cd72485007a239fb00282ed480da1f\",\"coin\":\"eth\",\"type\":\"send\",\"state\":\"failed\"}");

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new IncomingTransfer(SOME_TRANSFER_ID, "", 0, false, false, List.of()));
  }

  @Test
  void shouldAddUpEntriesForTheSameAddress() {
    // given
    var call = new GetTransferCall(BTC_COIN, BTC_WALLET_ID, SOME_TRANSFER_ID);
    bitGo.stubGetTransfer(call, transfer(BTC_COIN, BTC_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 1, CONFIRMED,
      RECEIVE, List.of(entry(SOME_BTC_BECH32_ADDRESS, BTC_WALLET_ID, "150000"),
        entry(SOME_BTC_BECH32_ADDRESS, BTC_WALLET_ID, "50000"))));

    // when
    var actual = adapter.fetchTransfer(new TransferNotice(Asset.BTC, SOME_TRANSFER_ID));

    // then
    assertThat(actual.credits())
      .containsExactly(new Credit(SOME_BTC_BECH32_ADDRESS, CryptoAmount.of("0.002", Asset.BTC)));
  }

  @Test
  void shouldAddUpEntriesForOneEthereumAddressInEitherCase() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, transfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 1, CONFIRMED,
      RECEIVE, List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "100000000000000000"),
        entry(SOME_ETH_ADDRESS.toLowerCase(Locale.ROOT), ETH_WALLET_ID, "400000000000000000"))));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual.credits()).containsExactly(new Credit(SOME_ETH_ADDRESS, CryptoAmount.of("0.5", Asset.ETH)));
  }

  @Test
  void shouldRefuseAVendorRefusalEvenWithRetryAfter() {
    // given
    bitGo.stubGetTransferRefusingWithRetryAfter(ETH_CALL, HttpStatus.UNAUTHORIZED);

    // when / then
    assertThatThrownBy(() -> adapter.fetchTransfer(ETH_NOTICE)).isInstanceOf(WalletClientException.class);
  }

  @Test
  void shouldReportAnUnreadableAnswerAsBroken() {
    // given
    bitGo.stubGetTransferAnswering(ETH_CALL, HttpStatus.OK, "not json");

    // when / then
    assertThatThrownBy(() -> adapter.fetchTransfer(ETH_NOTICE))
      .isInstanceOf(WalletResponseException.class)
      .hasMessage("The custody vendor sent an unexpected response: an unreadable answer to a transfer of ETH");
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"BAD_REQUEST", "UNAUTHORIZED", "NOT_FOUND"})
  void shouldReportARefusedFetchAsAClientFailure(HttpStatus status) {
    // given
    bitGo.stubGetTransfer(ETH_CALL, status);

    // when / then
    assertThatThrownBy(() -> adapter.fetchTransfer(ETH_NOTICE))
      .isInstanceOf(WalletClientException.class)
      .hasMessage("The custody vendor refused to report a transfer for ETH");
  }

  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"INTERNAL_SERVER_ERROR", "BAD_GATEWAY", "SERVICE_UNAVAILABLE",
    "TOO_MANY_REQUESTS", "I_AM_A_TEAPOT"})
  void shouldReportAFailedFetchAsAServerFailure(HttpStatus status) {
    // given
    bitGo.stubGetTransfer(ETH_CALL, status);

    // when / then
    assertThatThrownBy(() -> adapter.fetchTransfer(ETH_NOTICE))
      .isInstanceOf(WalletServerException.class)
      .hasMessage("The custody vendor could not report a transfer for ETH");
  }

  @Test
  void shouldReportAnUnreachableVendorAsAServerFailure() {
    // given
    bitGo.stubGetTransferConnectionReset(ETH_CALL);

    // when / then
    assertThatThrownBy(() -> adapter.fetchTransfer(ETH_NOTICE)).isInstanceOf(WalletServerException.class);
  }
}
