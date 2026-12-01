package com.cryptoswap.custody.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.application.config.BitGoProperties;
import com.cryptoswap.custody.application.config.BitGoProperties.BitGoWallet;
import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.wallet.model.core.TransferWebhook;
import com.cryptoswap.custody.domain.wallet.model.core.TransferWebhook.Condition;
import com.cryptoswap.custody.domain.wallet.model.core.WalletAccount;
import com.cryptoswap.custody.domain.webhook.model.core.ConfirmationThresholds;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import lombok.NoArgsConstructor;
import java.util.Map;

// The wallets of the test profiles (application-test.yml) and the default confirmation counts of
// application.yml, which the test profiles keep.
@NoArgsConstructor(access = PRIVATE)
public final class WebhookFixtures {

  public static final WalletAccount BTC_ACCOUNT = new WalletAccount(BitGoStubs.BTC_COIN, BitGoStubs.BTC_WALLET_ID);
  public static final WalletAccount ETH_ACCOUNT = new WalletAccount(BitGoStubs.ETH_COIN, BitGoStubs.ETH_WALLET_ID);
  public static final int BTC_CONFIRMATIONS = 2;
  public static final int ETH_CONFIRMATIONS = 12;
  public static final ConfirmationThresholds TEST_THRESHOLDS = new ConfirmationThresholds(Map.of(Asset.BTC,
    BTC_CONFIRMATIONS, Asset.ETH, ETH_CONFIRMATIONS, Asset.USDT_ERC20, ETH_CONFIRMATIONS, Asset.USDC_ERC20,
    ETH_CONFIRMATIONS));

  // The BitGo wallets of the test profiles: Bitcoin, and one Ethereum wallet for ETH and its tokens.
  public static final Map<Asset, BitGoWallet> TEST_WALLETS = Map.of(
    Asset.BTC, new BitGoWallet(BitGoStubs.BTC_COIN, null, BitGoStubs.BTC_WALLET_ID),
    Asset.ETH, new BitGoWallet(BitGoStubs.ETH_COIN, null, BitGoStubs.ETH_WALLET_ID),
    Asset.USDT_ERC20, new BitGoWallet(BitGoStubs.ETH_COIN, BitGoStubs.USDT_COIN, BitGoStubs.ETH_WALLET_ID),
    Asset.USDC_ERC20, new BitGoWallet(BitGoStubs.ETH_COIN, BitGoStubs.USDC_COIN, BitGoStubs.ETH_WALLET_ID));

  public static BitGoProperties bitGoProperties(String webhookBaseUrl) {
    return bitGoProperties(webhookBaseUrl, TEST_WALLETS);
  }

  public static BitGoProperties bitGoProperties(String webhookBaseUrl, Map<Asset, BitGoWallet> wallets) {
    return new BitGoProperties("https://bitgo-express.example.invalid", BitGoStubs.ACCESS_TOKEN,
      "test-bitgo-webhook-secret", webhookBaseUrl, wallets);
  }

  // Our webhook at the confirmations, as BitGoStubs.ourWebhook lists it.
  public static TransferWebhook usableWebhook(int confirmations) {
    return webhookIn(confirmations, Condition.USABLE);
  }

  public static TransferWebhook suspendedWebhook(int confirmations) {
    return webhookIn(confirmations, Condition.SUSPENDED);
  }

  public static TransferWebhook webhookMissingTokens(int confirmations) {
    return webhookIn(confirmations, Condition.MISSING_TOKENS);
  }

  public static TransferWebhook webhookIn(int confirmations, Condition condition) {
    return new TransferWebhook(BitGoStubs.webhookId(confirmations), BitGoStubs.OUR_WEBHOOK_URL, confirmations,
      condition);
  }
}
