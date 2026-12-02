package com.cryptoswap.custody.infrastructure.client.bitgo;

import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.custody.test.fixtures.DepositFixtures.SOME_TX_HASH;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_WALLET_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.sign;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks.transferNotification;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.application.config.BitGoProperties;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.deposit.model.core.TransferNotice;
import com.cryptoswap.custody.domain.exceptions.InvalidWebhookException;
import com.cryptoswap.custody.domain.exceptions.WebhookSignatureException;
import com.cryptoswap.custody.domain.transfer.model.core.WalletSource;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoWebhooks;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BitGoWebhookReaderTest {

  private static final BitGoProperties PROPERTIES = new BitGoProperties("http://bitgo.invalid", "token",
    BitGoWebhooks.WEBHOOK_SECRET, "https://custody.crypto-swap.invalid", BitGoStubs.TEST_WALLETS);

  private final BitGoWebhookReader reader = new BitGoWebhookReader(PROPERTIES, JsonMapper.builder().build());

  @ParameterizedTest
  @CsvSource({"btc, BTC", "eth, ETH", "usdt, USDT_ERC20", "usdc, USDC_ERC20"})
  void shouldReadWhichTransferASignedWebhookNames(String coin, Asset asset) {
    // given
    var wallet = asset == Asset.BTC ? BTC_WALLET_ID : ETH_WALLET_ID;
    var body = transferNotification(wallet, coin, SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");

    // when
    var actual = reader.read(bytes(body), sign(body));

    // then
    assertThat(actual).contains(new TransferNotice(asset, SOME_TRANSFER_ID, WalletSource.DEPOSITS));
  }

  @ParameterizedTest
  @CsvSource({"btc, BTC", "eth, ETH", "usdt, USDT_ERC20", "usdc, USDC_ERC20"})
  void shouldReadWhichTransferOfAHoldingWalletASignedWebhookNames(String coin, Asset asset) {
    // given
    var wallet = asset == Asset.BTC ? BitGoStubs.BTC_HOLDING.walletId() : BitGoStubs.ETH_HOLDING.walletId();
    var body = transferNotification(wallet, coin, SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");

    // when
    var actual = reader.read(bytes(body), sign(body));

    // then
    assertThat(actual).contains(new TransferNotice(asset, SOME_TRANSFER_ID, WalletSource.HOLDING));
  }

  @Test
  void shouldAcceptASignatureInUpperCase() {
    // given
    var body = transferNotification(ETH_WALLET_ID, "eth", SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");

    // when
    var actual = reader.read(bytes(body), sign(body).toUpperCase(Locale.ROOT));

    // then
    assertThat(actual).contains(new TransferNotice(Asset.ETH, SOME_TRANSFER_ID, WalletSource.DEPOSITS));
  }

  @Test
  void shouldRefuseASignatureMadeWithAnotherSecret() {
    // given
    var body = transferNotification(ETH_WALLET_ID, "eth", SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");

    // when / then
    assertThatThrownBy(() -> reader.read(bytes(body), sign(body, "another-secret")))
      .isInstanceOf(WebhookSignatureException.class)
      .hasMessage("The webhook's signature does not match its body");
  }

  @Test
  void shouldRefuseASignatureOverAnotherBody() {
    // given
    var signed = transferNotification(ETH_WALLET_ID, "eth", SOME_TRANSFER_ID, SOME_TX_HASH, "unconfirmed");
    var sent = transferNotification(ETH_WALLET_ID, "eth", SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");

    // when / then
    assertThatThrownBy(() -> reader.read(bytes(sent), sign(signed)))
      .isInstanceOf(WebhookSignatureException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "  "})
  void shouldRefuseAWebhookWithoutASignature(String signature) {
    // given
    var body = transferNotification(ETH_WALLET_ID, "eth", SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");

    // when / then
    assertThatThrownBy(() -> reader.read(bytes(body), signature))
      .isInstanceOf(WebhookSignatureException.class)
      .hasMessage("The webhook carries no signature");
    assertThatThrownBy(() -> reader.read(bytes(body), null)).isInstanceOf(WebhookSignatureException.class);
  }

  @Test
  void shouldRefuseAnUnsignedBodyBeforeReadingIt() {
    // when / then
    assertThatThrownBy(() -> reader.read(bytes("not json"), sign("other")))
      .isInstanceOf(WebhookSignatureException.class);
  }

  @Test
  void shouldIgnoreASignedWebhookOfAnotherType() {
    // given
    var body = "{\"type\":\"block\",\"coin\":\"btc\"}";

    // when
    var actual = reader.read(bytes(body), sign(body));

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({"fedcba9876543210fedcba9876543210, btc", "0123456789abcdef0123456789abcdef, eth",
    "ffffffffffffffffffffffffffffffff, eth", "fedcba9876543210fedcba9876543210, dai"})
  void shouldIgnoreASignedWebhookForAWalletOrCoinNoAssetUses(String wallet, String coin) {
    // given
    var body = transferNotification(wallet, coin, SOME_TRANSFER_ID, SOME_TX_HASH, "confirmed");

    // when
    var actual = reader.read(bytes(body), sign(body));

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldIgnoreAWebhookForAnotherWalletWithoutACoin() {
    // given
    var body = "{\"type\":\"transfer\",\"wallet\":\"ffffffffffffffffffffffffffffffff\"}";

    // when
    var actual = reader.read(bytes(body), sign(body));

    // then
    assertThat(actual).isEmpty();
  }

  @Test
  void shouldIgnoreAWebhookForAnotherWalletWhateverItsTransferId() {
    // given
    var body = transferNotification("ffffffffffffffffffffffffffffffff", "eth", "not-an-id", SOME_TX_HASH, "confirmed");

    // when
    var actual = reader.read(bytes(body), sign(body));

    // then
    assertThat(actual).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"59CD72485007A239FB00282ED480DA1F", "59cd72485007a239fb00282ed480da1", "../../../etc",
    "59cd72485007a239fb00282ed480da1f?x=1"})
  void shouldRefuseAMalformedTransferId(String transferId) {
    // given
    var body = transferNotification(ETH_WALLET_ID, "eth", transferId, SOME_TX_HASH, "confirmed");

    // when / then
    assertThatThrownBy(() -> reader.read(bytes(body), sign(body)))
      .isInstanceOf(InvalidWebhookException.class)
      .hasMessage("The webhook names a transfer ID that is not 32 lowercase hex characters");
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
    "{\"type\":\"transfer\",\"coin\":\"eth\",\"transfer\":\"59cd72485007a239fb00282ed480da1f\"}|wallet",
    "{\"type\":\"transfer\",\"wallet\":\"fedcba9876543210fedcba9876543210\",\"transfer\":\"x\"}|coin",
    "{\"type\":\"transfer\",\"wallet\":\"fedcba9876543210fedcba9876543210\",\"coin\":\"eth\"}|transfer"})
  void shouldRefuseASignedTransferWebhookWithoutAField(String body, String field) {
    // when / then
    assertThatThrownBy(() -> reader.read(bytes(body), sign(body)))
      .isInstanceOf(InvalidWebhookException.class)
      .hasMessage("The webhook's body has no " + field);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "not json", "[1,2]", "null"})
  void shouldRefuseASignedBodyItCannotRead(String body) {
    // when / then
    assertThatThrownBy(() -> reader.read(bytes(body), sign(body)))
      .isInstanceOf(InvalidWebhookException.class);
  }

  private static byte[] bytes(String body) {
    return body.getBytes(StandardCharsets.UTF_8);
  }
}
