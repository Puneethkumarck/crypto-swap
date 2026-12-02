package com.cryptoswap.custody.infrastructure.client.bitgo;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.THIRD_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.OTHER_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.OTHER_TX_HASH;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.CONFIRMED;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.RECEIVE;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.UNCONFIRMED;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.USDC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.USDT_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.entry;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.replacedSend;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.replacementSend;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.sentTransfer;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.transfer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.Credit;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer;
import com.cryptoswap.custody.domain.deposit.model.core.IncomingTransfer.ReceiveState;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.transfer.model.core.OutgoingTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.SentTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;
import com.cryptoswap.custody.domain.wallet.model.core.VendorTransfer;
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

  private static final TransferNotice ETH_NOTICE = new TransferNotice(Asset.ETH, SOME_TRANSFER_ID,
    WalletSource.DEPOSITS);
  private static final GetTransferCall ETH_CALL = new GetTransferCall(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID);
  private static final String SENDER = "0x0000000000000000000000000000000000000001";
  private static final String SOME_SEQUENCE_ID = "0193a7a2-5f4e-7c3d-9b1a-2e8f6d4c0b9a";

  private final BitGoWalletAdapter adapter;
  private final BitGoStubs bitGo;

  // The transfer of a receive: deposits are received, never sent.
  private IncomingTransfer received(TransferNotice notice) {
    var fetched = adapter.fetchTransfer(notice);
    assertThat(fetched).isInstanceOf(VendorTransfer.Receive.class);
    return ((VendorTransfer.Receive) fetched).incoming();
  }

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
    var actual = received(ETH_NOTICE);

    // then
    var expected = new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 2, true, ReceiveState.LIVE,
      CONFIRMED, List.of(new Credit(SOME_ETH_ADDRESS, CryptoAmount.of("0.5", Asset.ETH))));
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
    var actual = received(ETH_NOTICE);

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
    var actual = received(new TransferNotice(Asset.BTC, SOME_TRANSFER_ID, WalletSource.DEPOSITS));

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
    var actual = received(new TransferNotice(Asset.USDT_ERC20, SOME_TRANSFER_ID, WalletSource.DEPOSITS));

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
    var actual = received(new TransferNotice(Asset.USDT_ERC20, SOME_TRANSFER_ID, WalletSource.DEPOSITS));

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
    var actual = received(ETH_NOTICE);

    // then
    assertThat(actual.credits()).isEmpty();
    assertThat(actual.isDeposit()).isFalse();
  }

  @Test
  void shouldReportASendWithWhatBitGoSaysOfIt() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, CONFIRMED,
      "21000000000000", SOME_SEQUENCE_ID));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, List.of(), new VendorSend.Sent(new SentTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, null,
        CryptoAmount.of("0.000021", Asset.ETH), true)))));
  }

  @Test
  void shouldReportASendNotYetConfirmed() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, UNCONFIRMED,
      "21000000000000", SOME_SEQUENCE_ID));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, List.of(), new VendorSend.Sent(new SentTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, null,
        CryptoAmount.of("0.000021", Asset.ETH), false)))));
  }

  @ParameterizedTest
  @ValueSource(strings = {"failed", "rejected", "removed"})
  void shouldReportASendThatMovedNoCoins(String state) {
    // given
    bitGo.stubGetTransfer(ETH_CALL, sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, state, null,
      SOME_SEQUENCE_ID));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, List.of(), new VendorSend.MovedNoCoins("The custody vendor reports the send as " + state))));
  }

  @Test
  void shouldReportASendWithoutAHashYetWithNoReport() {
    // given
    bitGo.stubGetTransferAnswering(ETH_CALL, HttpStatus.OK,
      "{\"id\":\"59cd72485007a239fb00282ed480da1f\",\"coin\":\"eth\",\"type\":\"send\",\"state\":\"signed\"}");

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, null, null, List.of(),
      null)));
  }

  @Test
  void shouldFollowAReplacedSendToTheTransferThatReplacedIt() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, OTHER_TRANSFER_ID, OTHER_TX_HASH));
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, OTHER_TRANSFER_ID), replacementSend(ETH_COIN,
      ETH_WALLET_ID, OTHER_TRANSFER_ID, OTHER_TX_HASH, CONFIRMED, "42000000000000", SOME_TRANSFER_ID, SOME_TX_HASH));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, List.of(), new VendorSend.Sent(new SentTransfer(OTHER_TRANSFER_ID, OTHER_TX_HASH, null,
        CryptoAmount.of("0.000042", Asset.ETH), true)))));
  }

  @Test
  void shouldFollowAReplacementByItsTransactionIdWhenNoTransferIdIsListed() {
    // given
    bitGo.stubGetTransferAnswering(ETH_CALL, HttpStatus.OK,
      "{\"id\":\"59cd72485007a239fb00282ed480da1f\",\"coin\":\"eth\",\"type\":\"send\",\"state\":\"replaced\","
        + "\"txid\":\"" + SOME_TX_HASH + "\",\"replacedBy\":[\"" + OTHER_TX_HASH + "\"]}");
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, OTHER_TX_HASH), replacementSend(ETH_COIN,
      ETH_WALLET_ID, OTHER_TRANSFER_ID, OTHER_TX_HASH, UNCONFIRMED, null, SOME_TRANSFER_ID, SOME_TX_HASH));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, null,
      List.of(), new VendorSend.Sent(new SentTransfer(OTHER_TRANSFER_ID, OTHER_TX_HASH, null, null, false)))));
  }

  @Test
  void shouldReportWhatAReplacementReplaces() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, replacementSend(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH,
      UNCONFIRMED, null, OTHER_TRANSFER_ID, OTHER_TX_HASH));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, null,
      List.of(OTHER_TRANSFER_ID, OTHER_TX_HASH), new VendorSend.Sent(new SentTransfer(SOME_TRANSFER_ID, SOME_TX_HASH,
        null, null, false)))));
  }

  // ADR-0019: a refused read answers 500, so BitGo delivers the webhook again.
  @ParameterizedTest
  @EnumSource(value = HttpStatus.class, names = {"NOT_FOUND", "FORBIDDEN", "UNAUTHORIZED"})
  void shouldReportBitGoRefusingToReadTheReplacement(HttpStatus status) {
    // given
    bitGo.stubGetTransfer(ETH_CALL, replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, OTHER_TRANSFER_ID, OTHER_TX_HASH));
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, OTHER_TRANSFER_ID), status);

    // when / then
    assertThatThrownBy(() -> adapter.fetchTransfer(ETH_NOTICE)).isInstanceOf(WalletClientException.class);
  }

  // ADR-0019: an answer we cannot use is unavailable, and answers 503.
  @ParameterizedTest
  @ValueSource(strings = {"not json", "", "null"})
  void shouldReportAnUnreadableReplacementAsAnUnexpectedResponse(String body) {
    // given
    bitGo.stubGetTransfer(ETH_CALL, replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, OTHER_TRANSFER_ID, OTHER_TX_HASH));
    bitGo.stubGetTransferAnswering(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, OTHER_TRANSFER_ID), HttpStatus.OK,
      body);

    // when / then
    assertThatThrownBy(() -> adapter.fetchTransfer(ETH_NOTICE)).isInstanceOf(WalletResponseException.class);
  }

  @Test
  void shouldReportAReplacedSendThatNamesNoReplacementAsUnresolved() {
    // given
    bitGo.stubGetTransferAnswering(ETH_CALL, HttpStatus.OK,
      "{\"id\":\"59cd72485007a239fb00282ed480da1f\",\"coin\":\"eth\",\"type\":\"send\",\"state\":\"replaced\","
        + "\"txid\":\"" + SOME_TX_HASH + "\"}");

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, null,
      List.of(), new VendorSend.ReplacedUnresolved(
        "BitGo reports the send replaced, and BitGo names no transfer that replaced it"))));
  }

  @Test
  void shouldReportAReplacementThatMovedNoCoinsAsUnresolved() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, OTHER_TRANSFER_ID, OTHER_TX_HASH));
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, OTHER_TRANSFER_ID), replacementSend(ETH_COIN,
      ETH_WALLET_ID, OTHER_TRANSFER_ID, OTHER_TX_HASH, "failed", null, SOME_TRANSFER_ID, SOME_TX_HASH));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, List.of(), new VendorSend.ReplacedUnresolved(
        "BitGo reports the send replaced, and the transfer that replaced it is failed"))));
  }

  // The webhook names the replacement itself: it replaced a send, so its dead state is no proof
  // that nothing moved.
  @ParameterizedTest
  @ValueSource(strings = {"failed", "rejected", "removed"})
  void shouldReportAReplacementNamedByItsOwnWebhookThatMovedNoCoinsAsUnresolved(String state) {
    // given
    bitGo.stubGetTransfer(ETH_CALL, replacementSend(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, state,
      null, OTHER_TRANSFER_ID, OTHER_TX_HASH));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, null,
      List.of(OTHER_TRANSFER_ID, OTHER_TX_HASH), new VendorSend.ReplacedUnresolved(
        "BitGo reports the send replaced, and the transfer that replaced it is " + state))));
  }

  @Test
  void shouldStopFollowingReplacementsAfterTheBound() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, OTHER_TRANSFER_ID, OTHER_TX_HASH));
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, OTHER_TRANSFER_ID), replacedSend(ETH_COIN,
      ETH_WALLET_ID, OTHER_TRANSFER_ID, OTHER_TX_HASH, null, OTHER_TRANSFER_ID, OTHER_TX_HASH));

    // when
    var actual = adapter.fetchTransfer(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, List.of(), new VendorSend.ReplacedUnresolved(
        "BitGo reports the send replaced, and it was replaced more than 3 times"))));
  }

  @Test
  void shouldReportBitGoUnavailableWhileTheReplacementIsRead() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, OTHER_TRANSFER_ID, OTHER_TX_HASH));
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, OTHER_TRANSFER_ID),
      HttpStatus.SERVICE_UNAVAILABLE);

    // when / then
    assertThatThrownBy(() -> adapter.fetchTransfer(ETH_NOTICE)).isInstanceOf(WalletServerException.class);
  }

  @Test
  void shouldFetchATransferOfAHoldingWalletFromThatWallet() {
    // given
    var holdingWallet = BitGoStubs.ETH_HOLDING.walletId();
    bitGo.stubGetTransfer(new GetTransferCall(USDT_COIN, holdingWallet, SOME_TRANSFER_ID), sentTransfer(USDT_COIN,
      holdingWallet, SOME_TRANSFER_ID, SOME_TX_HASH, CONFIRMED, "21000000000000", SOME_SEQUENCE_ID));

    // when
    var actual = adapter.fetchTransfer(new TransferNotice(Asset.USDT_ERC20, SOME_TRANSFER_ID, WalletSource.HOLDING));

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Send(new OutgoingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH,
      SOME_SEQUENCE_ID, List.of(), new VendorSend.Sent(new SentTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, null,
        CryptoAmount.of("0.000021", Asset.ETH), true)))));
  }

  @Test
  void shouldReportAReceiveIntoAHoldingWalletWithNoCredit() {
    // given
    var holdingWallet = BitGoStubs.ETH_HOLDING.walletId();
    bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, holdingWallet, SOME_TRANSFER_ID), transfer(ETH_COIN,
      holdingWallet, SOME_TRANSFER_ID, SOME_TX_HASH, 3, CONFIRMED, RECEIVE,
      List.of(entry(BitGoStubs.ETH_HOLDING.address(), holdingWallet, "500000000000000000"))));

    // when
    var actual = adapter.fetchTransfer(new TransferNotice(Asset.ETH, SOME_TRANSFER_ID, WalletSource.HOLDING));

    // then
    assertThat(actual).isEqualTo(new VendorTransfer.Receive(new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 3,
      true, ReceiveState.LIVE, CONFIRMED, List.of())));
  }

  @ParameterizedTest
  @ValueSource(strings = {"failed", "removed", "replaced"})
  void shouldReportAReceiveThatNoLongerBringsItsCoinsAsDroppedWithNoCredit(String state) {
    // given
    bitGo.stubGetTransfer(ETH_CALL, transfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 0, state,
      RECEIVE, List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "1"))));

    // when
    var actual = received(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 0, true, ReceiveState.DROPPED,
      state, List.of()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"rejected", "signed", "initialized", "pendingApproval"})
  void shouldReportATransferThatIsNeitherOnItsWayNorDroppedAsOther(String state) {
    // given
    bitGo.stubGetTransfer(ETH_CALL, transfer(ETH_COIN, ETH_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 0, state,
      RECEIVE, List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "1"))));

    // when
    var actual = received(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 0, true, ReceiveState.OTHER,
      state, List.of()));
  }

  @Test
  void shouldNeverTakeAReceiveWithNoStateForADrop() {
    // given
    bitGo.stubGetTransfer(ETH_CALL, new BitGoTransferResponse(SOME_TRANSFER_ID, ETH_COIN, ETH_WALLET_ID, SOME_TX_HASH,
      0, null, RECEIVE, null, List.of(entry(SOME_ETH_ADDRESS, ETH_WALLET_ID, "1")), null, null, null, null));

    // when
    var actual = received(ETH_NOTICE);

    // then
    assertThat(actual).isEqualTo(new IncomingTransfer(SOME_TRANSFER_ID, SOME_TX_HASH, 0, true, ReceiveState.OTHER,
      null, List.of()));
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
  void shouldAddUpEntriesForTheSameAddress() {
    // given
    var call = new GetTransferCall(BTC_COIN, BTC_WALLET_ID, SOME_TRANSFER_ID);
    bitGo.stubGetTransfer(call, transfer(BTC_COIN, BTC_WALLET_ID, SOME_TRANSFER_ID, SOME_TX_HASH, 1, CONFIRMED,
      RECEIVE, List.of(entry(SOME_BTC_BECH32_ADDRESS, BTC_WALLET_ID, "150000"),
        entry(SOME_BTC_BECH32_ADDRESS, BTC_WALLET_ID, "50000"))));

    // when
    var actual = received(new TransferNotice(Asset.BTC, SOME_TRANSFER_ID, WalletSource.DEPOSITS));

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
    var actual = received(ETH_NOTICE);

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
