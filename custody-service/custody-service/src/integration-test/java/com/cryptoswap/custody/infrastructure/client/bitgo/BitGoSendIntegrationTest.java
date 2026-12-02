package com.cryptoswap.custody.infrastructure.client.bitgo;

import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_SEND_HASH;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.SOME_VENDOR_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.TransferFixtures.VENUE_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_HOLDING;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_PASSPHRASE;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_HOLDING;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_PASSPHRASE;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.USDC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.USDT_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.replacedSend;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.replacementSend;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.sent;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.sentTransfer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.application.config.BitGoProperties;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.exceptions.SendNotTakenException;
import com.cryptoswap.custody.domain.exceptions.TransferUnconfirmedException;
import com.cryptoswap.custody.domain.exceptions.WalletClientException;
import com.cryptoswap.custody.domain.exceptions.WalletResponseException;
import com.cryptoswap.custody.domain.exceptions.WalletServerException;
import com.cryptoswap.custody.domain.transfer.model.core.SentTransfer;
import com.cryptoswap.custody.domain.transfer.model.core.TransferOrder;
import com.cryptoswap.custody.domain.transfer.model.core.VendorSend;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;
import com.cryptoswap.custody.test.FullContextIntegrationTest;
import com.cryptoswap.custody.test.StalledBodyServer;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import com.cryptoswap.custody.test.stubs.bitgo.GetTransferCall;
import com.cryptoswap.custody.test.stubs.bitgo.SendCoinsCall;
import com.cryptoswap.custody.test.stubs.bitgo.SequenceIdCall;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigInteger;
import java.net.ServerSocket;
import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.openfeign.FeignClientBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;

// The BitGo adapter's sends, look-ups by sequenceId and fee estimates against BitGo Express as
// WireMock: what it sends, and how it reads each answer (ADR-0019).
class BitGoSendIntegrationTest extends FullContextIntegrationTest {

  private static final String KEY = "0195a1c2-7d3e-7f00-8a1b-2c3d4e5f6a7b";
  private static final String REPLACEMENT_ID = "7c3a0e2f1d9b8c7e6f5a4b3c2d1e0f9a";
  private static final String REPLACEMENT_HASH = "0x9f8e7d6c5b4a39281706f5e4d3c2b1a09f8e7d6c5b4a39281706f5e4d3c2b1a0";
  private static final TransferOrder ETH_SWEEP = new TransferOrder(KEY, CryptoAmount.of("0.5", Asset.ETH),
    WalletSource.DEPOSITS, VENUE_ADDRESS);
  private static final SendCoinsCall ETH_SWEEP_CALL = new SendCoinsCall(ETH_COIN, ETH_WALLET_ID, VENUE_ADDRESS,
    "500000000000000000", ETH_PASSPHRASE, KEY);
  private static final SequenceIdCall ETH_LOOKUP = new SequenceIdCall(ETH_COIN, ETH_WALLET_ID, KEY);

  private final BitGoWalletAdapter adapter;
  private final BitGoStubs bitGo;
  private final ApplicationContext context;
  private final BitGoProperties properties;
  private final BitGoWebhookReader webhookReader;

  @Autowired
  BitGoSendIntegrationTest(ObjectMapper objectMapper, BitGoWalletAdapter adapter, ApplicationContext context,
    BitGoProperties properties, BitGoWebhookReader webhookReader) {
    super(objectMapper);
    this.adapter = adapter;
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
    this.context = context;
    this.properties = properties;
    this.webhookReader = webhookReader;
  }

  // The BitGo client as the service configures it (its HTTP client, decoders and timeouts), at
  // another URL.
  private BitGoFeignClient bitGoClientAt(String url) {
    return new FeignClientBuilder(context).forType(BitGoFeignClient.class, "bitgo").url(url).build();
  }

  // A local port nothing listens on: taken from the system, then released.
  private static String closedPortUrl() throws IOException {
    try (var socket = new ServerSocket(0)) {
      return "http://localhost:" + socket.getLocalPort();
    }
  }

  @Nested
  class SendTests {

    @Test
    void shouldSendFromTheAssetsWalletAndReadTheTransfer() {
      // given
      bitGo.stubSendCoins(ETH_SWEEP_CALL, sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        "420000000000000"));

      // when
      var actual = adapter.send(ETH_SWEEP);

      // then
      assertThat(actual).isEqualTo(new VendorSend.Sent(new SentTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        VENUE_ADDRESS, CryptoAmount.of("0.00042", Asset.ETH), false)));
    }

    @Test
    void shouldSendATokenUnderItsOwnCoinAndReadItsFeeInEth() {
      // given
      var order = new TransferOrder(KEY, CryptoAmount.of("100", Asset.USDT_ERC20), WalletSource.DEPOSITS,
        VENUE_ADDRESS);
      bitGo.stubSendCoins(new SendCoinsCall(USDT_COIN, ETH_WALLET_ID, VENUE_ADDRESS, "100000000", ETH_PASSPHRASE,
        KEY), sent(USDT_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "1500000000000000"));

      // when
      var actual = adapter.send(order);

      // then
      assertThat(actual).isEqualTo(new VendorSend.Sent(new SentTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        VENUE_ADDRESS, CryptoAmount.of("0.0015", Asset.ETH), false)));
    }

    @Test
    void shouldSendToTheHoldingWalletsAddressWhenTheOrderNamesNone() {
      // given
      var order = new TransferOrder(KEY, CryptoAmount.of("0.01", Asset.BTC), WalletSource.DEPOSITS, null);
      bitGo.stubSendCoins(new SendCoinsCall(BTC_COIN, BTC_WALLET_ID, BTC_HOLDING.address(), "1000000",
        BTC_PASSPHRASE, KEY), sent(BTC_COIN, BTC_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, "5000"));

      // when
      var actual = adapter.send(order);

      // then
      assertThat(actual).isEqualTo(new VendorSend.Sent(new SentTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        BTC_HOLDING.address(), CryptoAmount.of("0.00005", Asset.BTC), false)));
    }

    @Test
    void shouldSendFromTheHoldingWalletWithItsPassphrase() {
      // given
      var order = new TransferOrder(KEY, CryptoAmount.of("100", Asset.USDC_ERC20), WalletSource.HOLDING,
        VENUE_ADDRESS);
      bitGo.stubSendCoins(new SendCoinsCall(USDC_COIN, ETH_HOLDING.walletId(), VENUE_ADDRESS, "100000000",
        ETH_HOLDING.walletPassphrase(), KEY),
        sent(USDC_COIN, ETH_HOLDING.walletId(), SOME_VENDOR_TRANSFER_ID,
          SOME_SEND_HASH, null));

      // when
      var actual = adapter.send(order);

      // then
      assertThat(actual).isEqualTo(new VendorSend.Sent(new SentTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        VENUE_ADDRESS, null, false)));
    }

    @Test
    void shouldReadAFeeThatIsNotAWholeNumberAsNone() {
      // given
      bitGo.stubSendCoins(ETH_SWEEP_CALL, sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        "0.1"));

      // when
      var actual = adapter.send(ETH_SWEEP);

      // then
      assertThat(actual).isEqualTo(new VendorSend.Sent(new SentTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        VENUE_ADDRESS, null, false)));
    }

    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"BAD_REQUEST", "UNPROCESSABLE_CONTENT"})
    void shouldReportARefusalOfTheRequestAsRefusedWithBitGosErrorCode(HttpStatus status) {
      // given
      bitGo.stubSendCoinsRefusing(ETH_SWEEP_CALL, status, "InsufficientBalance");

      // when
      var actual = adapter.send(ETH_SWEEP);

      // then
      assertThat(actual).isEqualTo(new VendorSend.Refused(
        "The custody vendor refused the send with status %d (InsufficientBalance)".formatted(status.value())));
    }

    // Without a code it can read, the refusal may be BitGo refusing a second send under the sequenceId.
    @ParameterizedTest
    @ValueSource(strings = {"{\"error\": \"insufficient balance\"}", "{\"name\": \"Not a code: see https://x\"}",
      "not json", ""})
    void shouldReportARefusalWithoutAnErrorCodeItCanPassOnAsUnderItsKey(String body) {
      // given
      bitGo.stubSendCoinsAnswering(ETH_SWEEP_CALL, HttpStatus.BAD_REQUEST, body);

      // when
      var actual = adapter.send(ETH_SWEEP);

      // then
      assertThat(actual).isEqualTo(
        new VendorSend.RefusedUnderItsKey("The custody vendor refused the send with status 400"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DuplicateSequenceIdError", "SequenceIdInUse"})
    void shouldReportARefusalNamingTheSequenceIdAsUnderItsKey(String name) {
      // given
      bitGo.stubSendCoinsRefusing(ETH_SWEEP_CALL, HttpStatus.BAD_REQUEST, name);

      // when
      var actual = adapter.send(ETH_SWEEP);

      // then
      assertThat(actual).isEqualTo(new VendorSend.RefusedUnderItsKey(
        "The custody vendor refused the send with status 400 (%s)".formatted(name)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"pendingApproval\": {\"id\": \"655686880765e37f\"}}",
      "{\"status\": \"pendingApproval\", \"pendingApproval\": {\"id\": \"655686880765e37f\", \"state\": \"pending\"}}"})
    void shouldReportASendHeldForAnApprovalWithItsId(String body) {
      // given
      bitGo.stubSendCoinsAnswering(ETH_SWEEP_CALL, HttpStatus.OK, body);

      // when
      var actual = adapter.send(ETH_SWEEP);

      // then
      assertThat(actual).isEqualTo(new VendorSend.AwaitingApproval("655686880765e37f"));
    }

    @Test
    void shouldNameAnApprovalBitGoGivesNoIdForAsUnnamed() {
      // given
      bitGo.stubSendCoinsAnswering(ETH_SWEEP_CALL, HttpStatus.OK, "{\"pendingApproval\": {}}");

      // when
      var actual = adapter.send(ETH_SWEEP);

      // then
      assertThat(actual).isEqualTo(new VendorSend.AwaitingApproval("unnamed"));
    }

    // Our configuration's fault (ADR-0019), or an answer that does not say whether the send went out.
    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"UNAUTHORIZED", "FORBIDDEN", "NOT_FOUND", "REQUEST_TIMEOUT",
      "CONFLICT"})
    void shouldReportAnyOtherRefusalAsUnconfirmed(HttpStatus status) {
      // given
      bitGo.stubSendCoins(ETH_SWEEP_CALL, status);

      // when / then
      assertThatThrownBy(() -> adapter.send(ETH_SWEEP))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: the send was answered with status %d"
          .formatted(KEY, status.value()));
    }

    @Test
    void shouldReportASendBitGoAnswersAsFailedAsRefused() {
      // given
      bitGo.stubSendCoinsAnswering(ETH_SWEEP_CALL, HttpStatus.OK,
        "{\"transfer\": {\"id\": \"t1\", \"state\": \"failed\"}}");

      // when
      var actual = adapter.send(ETH_SWEEP);

      // then
      assertThat(actual).isEqualTo(new VendorSend.MovedNoCoins("The custody vendor reports the send as failed"));
    }

    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"SERVICE_UNAVAILABLE", "BAD_GATEWAY"})
    void shouldReportAnUnavailableVendor(HttpStatus status) {
      // given
      bitGo.stubSendCoins(ETH_SWEEP_CALL, status);

      // when / then
      assertThatThrownBy(() -> adapter.send(ETH_SWEEP))
        .isInstanceOf(WalletServerException.class)
        .hasMessage("The custody vendor could not send ETH");
    }

    // BitGo limited or banned us before it read the send.
    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"TOO_MANY_REQUESTS", "I_AM_A_TEAPOT"})
    void shouldReportASendBitGoDidNotTake(HttpStatus status) {
      // given
      bitGo.stubSendCoins(ETH_SWEEP_CALL, status);

      // when / then
      assertThatThrownBy(() -> adapter.send(ETH_SWEEP))
        .isInstanceOf(SendNotTakenException.class)
        .hasMessage("The custody vendor did not take the send of ETH");
    }

    @Test
    void shouldReportAConnectionResetAsUnavailable() {
      // given
      bitGo.stubSendCoinsConnectionReset(ETH_SWEEP_CALL);

      // when / then
      assertThatThrownBy(() -> adapter.send(ETH_SWEEP))
        .isInstanceOf(WalletServerException.class)
        .hasMessage("The custody vendor could not send ETH");
    }

    // The send reached BitGo, so whether coins left is unknown: it is never resent by the client,
    // and never reported as a send BitGo did not take.
    @Test
    void shouldSendOnceAndReportAConnectionClosedWithoutAnAnswerAsUnavailable() {
      // given
      bitGo.stubSendCoinsEmptyResponse(ETH_SWEEP_CALL);

      // when / then
      assertThatThrownBy(() -> adapter.send(ETH_SWEEP))
        .isExactlyInstanceOf(WalletServerException.class)
        .hasMessage("The custody vendor could not send ETH");
      assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(KEY);
    }

    // The client sends nothing on a connection it could not make, so the send may be made again.
    @Test
    void shouldReportARefusedConnectionAsASendBitGoDidNotTake() throws IOException {
      // given
      var unreachable = new BitGoWalletAdapter(bitGoClientAt(closedPortUrl()), properties, webhookReader,
        objectMapper);

      // when / then
      assertThatThrownBy(() -> unreachable.send(ETH_SWEEP))
        .isExactlyInstanceOf(SendNotTakenException.class)
        .hasMessage("The custody vendor did not take the send of ETH");
    }

    // BitGo answered, so it read the send; a body that stalls after the headers ends within the
    // client's timeouts and is never reported as a send BitGo did not take.
    @Test
    void shouldSendOnceAndReportAnAnswerWhoseBodyStallsAsUnavailable() throws IOException {
      try (var server = StalledBodyServer.start()) {
        // given
        var stalled = new BitGoWalletAdapter(bitGoClientAt(server.url()), properties, webhookReader, objectMapper);

        // when / then
        assertThatThrownBy(() -> stalled.send(ETH_SWEEP))
          .isExactlyInstanceOf(WalletServerException.class)
          .hasMessage("The custody vendor could not send ETH");
        assertThat(server.requests()).isOne();
      }
    }

    // A redirect is never followed: a 307 or 308 would send the send again to its Location, and a
    // 301, 302 or 303 would read another request's answer as the send's. The send reached BitGo, so
    // the answer leaves it unconfirmed.
    @ParameterizedTest
    @EnumSource(value = HttpStatus.class, names = {"MOVED_PERMANENTLY", "FOUND", "SEE_OTHER", "TEMPORARY_REDIRECT",
      "PERMANENT_REDIRECT"})
    void shouldSendOnceAndNeverFollowARedirect(HttpStatus status) {
      // given
      bitGo.stubSendCoinsRedirecting(ETH_SWEEP_CALL, status,
        sent(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH, null));

      // when / then
      assertThatThrownBy(() -> adapter.send(ETH_SWEEP))
        .isExactlyInstanceOf(TransferUnconfirmedException.class)
        .hasMessage(
          "The custody vendor has not confirmed transfer %s: an unreadable answer to the send".formatted(KEY));
      assertThat(bitGo.sequenceIdsSent(ETH_COIN, ETH_WALLET_ID)).containsExactly(KEY);
      assertThat(bitGo.redirectTargetRequests()).isZero();
    }

    // A gzipped answer that stalls before its gzip header ends within the client's timeouts too.
    @Test
    void shouldSendOnceAndReportAGzippedAnswerThatStallsAsUnavailable() throws IOException {
      try (var server = StalledBodyServer.startGzipped()) {
        // given
        var stalled = new BitGoWalletAdapter(bitGoClientAt(server.url()), properties, webhookReader, objectMapper);

        // when / then
        assertThatThrownBy(() -> stalled.send(ETH_SWEEP))
          .isExactlyInstanceOf(WalletServerException.class)
          .hasMessage("The custody vendor could not send ETH");
        assertThat(server.requests()).isOne();
      }
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"txid\": \"0xabc\"}",
      "{\"transfer\": {\"id\": \"t1\"}}", "{\"transfer\": {\"txid\": \"0xabc\"}}"})
    void shouldReportASendWithoutItsTransferOrHashAsUnconfirmed(String body) {
      // given
      bitGo.stubSendCoinsAnswering(ETH_SWEEP_CALL, HttpStatus.OK, body);

      // when / then
      assertThatThrownBy(() -> adapter.send(ETH_SWEEP))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessageStartingWith("The custody vendor has not confirmed transfer " + KEY);
    }

    @Test
    void shouldReportAnUnreadableAnswerAsUnconfirmed() {
      // given
      bitGo.stubSendCoinsAnswering(ETH_SWEEP_CALL, HttpStatus.OK, "not json");

      // when / then
      assertThatThrownBy(() -> adapter.send(ETH_SWEEP))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: an unreadable answer to the send"
          .formatted(KEY));
    }
  }

  @Nested
  class FindSentTests {

    @Test
    void shouldFindTheSendUnderItsSequenceId() {
      // given
      bitGo.stubTransferBySequenceId(ETH_LOOKUP, sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID,
        SOME_SEND_HASH, "confirmed", "420000000000000"));

      // when
      var actual = adapter.findSent(ETH_SWEEP);

      // then
      assertThat(actual).contains(new VendorSend.Sent(new SentTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        VENUE_ADDRESS, CryptoAmount.of("0.00042", Asset.ETH), true)));
    }

    @Test
    void shouldFindNothingWhenBitGoHasNoSendUnderTheSequenceId() {
      // given
      bitGo.stubTransferBySequenceId(ETH_LOOKUP, HttpStatus.NOT_FOUND);

      // when
      var actual = adapter.findSent(ETH_SWEEP);

      // then
      assertThat(actual).isEqualTo(Optional.empty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"rejected", "failed", "removed"})
    void shouldReportASendThatMovedNoCoinsAsRefused(String state) {
      // given
      bitGo.stubTransferBySequenceId(ETH_LOOKUP, sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID,
        SOME_SEND_HASH, state, null));

      // when
      var actual = adapter.findSent(ETH_SWEEP);

      // then
      assertThat(actual).contains(new VendorSend.MovedNoCoins("The custody vendor reports the send as " + state));
    }

    @Test
    void shouldReportAReplacedSendAsTheTransferThatReplacedIt() {
      // given
      bitGo.stubTransferBySequenceId(ETH_LOOKUP, replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID,
        SOME_SEND_HASH, KEY, REPLACEMENT_ID, REPLACEMENT_HASH));
      bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID), replacementSend(ETH_COIN,
        ETH_WALLET_ID, REPLACEMENT_ID, REPLACEMENT_HASH, "confirmed", "840000000000000", SOME_VENDOR_TRANSFER_ID,
        SOME_SEND_HASH));

      // when
      var actual = adapter.findSent(ETH_SWEEP);

      // then
      assertThat(actual).contains(new VendorSend.Sent(new SentTransfer(REPLACEMENT_ID, REPLACEMENT_HASH,
        VENUE_ADDRESS, CryptoAmount.of("0.00084", Asset.ETH), true)));
    }

    // The send stays in flight: the consumer tries the request again, then dead-letters it.
    @Test
    void shouldReportBitGoRefusingToReadTheReplacementOfTheSendItHolds() {
      // given
      bitGo.stubTransferBySequenceId(ETH_LOOKUP, replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID,
        SOME_SEND_HASH, KEY, REPLACEMENT_ID, REPLACEMENT_HASH));
      bitGo.stubGetTransfer(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID), HttpStatus.NOT_FOUND);

      // when / then
      assertThatThrownBy(() -> adapter.findSent(ETH_SWEEP)).isInstanceOf(WalletClientException.class);
    }

    @Test
    void shouldReportAnUnreadableReplacementOfTheSendItHoldsAsAnUnexpectedResponse() {
      // given
      bitGo.stubTransferBySequenceId(ETH_LOOKUP, replacedSend(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID,
        SOME_SEND_HASH, KEY, REPLACEMENT_ID, REPLACEMENT_HASH));
      bitGo.stubGetTransferAnswering(new GetTransferCall(ETH_COIN, ETH_WALLET_ID, REPLACEMENT_ID), HttpStatus.OK,
        "not json");

      // when / then
      assertThatThrownBy(() -> adapter.findSent(ETH_SWEEP)).isInstanceOf(WalletResponseException.class);
    }

    @Test
    void shouldReportTheHoldingWalletsAddressForAMoveFoundUnderItsSequenceId() {
      // given
      var move = new TransferOrder(KEY, CryptoAmount.of("0.5", Asset.ETH), WalletSource.DEPOSITS, null);
      bitGo.stubTransferBySequenceId(ETH_LOOKUP, sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID,
        SOME_SEND_HASH, "signed", "420000000000000"));

      // when
      var actual = adapter.findSent(move);

      // then
      assertThat(actual).contains(new VendorSend.Sent(new SentTransfer(SOME_VENDOR_TRANSFER_ID, SOME_SEND_HASH,
        ETH_HOLDING.address(), CryptoAmount.of("0.00042", Asset.ETH), false)));
    }

    @Test
    void shouldReportASendStillBeingSignedAsUnconfirmed() {
      // given
      bitGo.stubTransferBySequenceId(ETH_LOOKUP, sentTransfer(ETH_COIN, ETH_WALLET_ID, SOME_VENDOR_TRANSFER_ID,
        null, "signed", null));

      // when / then
      assertThatThrownBy(() -> adapter.findSent(ETH_SWEEP))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: no transfer ID or transaction hash yet"
          .formatted(KEY));
    }

    @Test
    void shouldReportAnUnavailableVendor() {
      // given
      bitGo.stubTransferBySequenceId(ETH_LOOKUP, HttpStatus.BAD_GATEWAY);

      // when / then
      assertThatThrownBy(() -> adapter.findSent(ETH_SWEEP))
        .isInstanceOf(WalletServerException.class)
        .hasMessage("The custody vendor could not report a transfer for ETH");
    }

    @Test
    void shouldReportARefusedLookUpAsUnconfirmed() {
      // given
      bitGo.stubTransferBySequenceId(ETH_LOOKUP, HttpStatus.UNAUTHORIZED);

      // when / then
      assertThatThrownBy(() -> adapter.findSent(ETH_SWEEP))
        .isInstanceOf(TransferUnconfirmedException.class)
        .hasMessage("The custody vendor has not confirmed transfer %s: the send could not be looked up"
          .formatted(KEY));
    }
  }

  @Nested
  class EstimateNetworkFeeTests {

    @Test
    void shouldPriceABitcoinTransferFromTheRatePerKb() {
      // given
      bitGo.stubFeeEstimate(BTC_COIN, new BitGoFeeEstimateResponse(BigInteger.valueOf(20_000), null, null));

      // when
      var actual = adapter.estimateNetworkFee(Asset.BTC);

      // then
      assertThat(actual).isEqualTo(CryptoAmount.of("0.00005", Asset.BTC));
    }

    @Test
    void shouldRoundABitcoinFeeUpToASatoshi() {
      // given
      bitGo.stubFeeEstimate(BTC_COIN, new BitGoFeeEstimateResponse(BigInteger.valueOf(1_001), null, null));

      // when
      var actual = adapter.estimateNetworkFee(Asset.BTC);

      // then
      assertThat(actual).isEqualTo(CryptoAmount.of("0.00000251", Asset.BTC));
    }

    @Test
    void shouldPriceAnErc20TransferInEthFromTheGasPrice() {
      // given
      bitGo.stubFeeEstimate(ETH_COIN, new BitGoFeeEstimateResponse(null, new BigInteger("420000000000000"),
        BigInteger.valueOf(21_000)));

      // when
      var actual = adapter.estimateNetworkFee(Asset.USDC_ERC20);

      // then
      assertThat(actual).isEqualTo(CryptoAmount.of("0.003", Asset.ETH));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"feeEstimate\": 1000}", "{\"feeEstimate\": 1000, \"gasLimitEstimate\": 0}"})
    void shouldReportAnEthereumEstimateWithoutItsGasPriceAsBroken(String body) {
      // given
      bitGo.stubFeeEstimateAnswering(ETH_COIN, body);

      // when / then
      assertThatThrownBy(() -> adapter.estimateNetworkFee(Asset.ETH))
        .isInstanceOf(WalletResponseException.class)
        .hasMessage("The custody vendor sent an unexpected response: no feeEstimate and gasLimitEstimate in the fee "
          + "estimate for ETH");
    }

    @Test
    void shouldReportABitcoinEstimateWithoutItsRateAsBroken() {
      // given
      bitGo.stubFeeEstimate(BTC_COIN, new BitGoFeeEstimateResponse(null, null, null));

      // when / then
      assertThatThrownBy(() -> adapter.estimateNetworkFee(Asset.BTC))
        .isInstanceOf(WalletResponseException.class)
        .hasMessage("The custody vendor sent an unexpected response: no feePerKb in the fee estimate for BTC");
    }

    @Test
    void shouldReportAnUnavailableVendor() {
      // given
      bitGo.stubFeeEstimateConnectionReset(BTC_COIN);

      // when / then
      assertThatThrownBy(() -> adapter.estimateNetworkFee(Asset.BTC))
        .isInstanceOf(WalletServerException.class)
        .hasMessage("The custody vendor could not estimate the fee for BTC");
    }

    @Test
    void shouldReportARefusal() {
      // given
      bitGo.stubFeeEstimate(BTC_COIN, HttpStatus.BAD_REQUEST);

      // when / then
      assertThatThrownBy(() -> adapter.estimateNetworkFee(Asset.BTC))
        .isInstanceOf(WalletClientException.class)
        .hasMessage("The custody vendor refused to estimate the fee for BTC");
    }
  }
}
