package com.cryptoswap.custody.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.wallet.TransferWebhook;
import com.cryptoswap.custody.domain.wallet.WalletAccount;
import com.cryptoswap.custody.domain.webhook.model.core.ConfirmationThresholds;
import lombok.NoArgsConstructor;
import java.util.Map;

// The wallets and confirmation counts of the test profiles (application-test.yml).
@NoArgsConstructor(access = PRIVATE)
public final class WebhookFixtures {

  public static final String BTC_WALLET_ID = "0123456789abcdef0123456789abcdef";
  public static final String ETH_WALLET_ID = "fedcba9876543210fedcba9876543210";
  public static final WalletAccount BTC_ACCOUNT = new WalletAccount("btc", BTC_WALLET_ID);
  public static final WalletAccount ETH_ACCOUNT = new WalletAccount("eth", ETH_WALLET_ID);
  public static final int BTC_CONFIRMATIONS = 2;
  public static final int ETH_CONFIRMATIONS = 12;
  public static final ConfirmationThresholds TEST_THRESHOLDS = new ConfirmationThresholds(Map.of(Asset.BTC,
    BTC_CONFIRMATIONS, Asset.ETH, ETH_CONFIRMATIONS, Asset.USDT_ERC20, ETH_CONFIRMATIONS, Asset.USDC_ERC20,
    ETH_CONFIRMATIONS));
  public static final String OUR_WEBHOOK_URL = "https://custody.crypto-swap.invalid/webhooks/bitgo/transfers";

  public static TransferWebhook usableWebhook(int confirmations) {
    return new TransferWebhook(confirmations, true);
  }

  public static TransferWebhook unusableWebhook(int confirmations) {
    return new TransferWebhook(confirmations, false);
  }
}
