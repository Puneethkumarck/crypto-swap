package com.cryptoswap.custody.test.fixtures;

import static lombok.AccessLevel.PRIVATE;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.wallet.TransferWebhook;
import com.cryptoswap.custody.domain.wallet.WalletAccount;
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

  public static TransferWebhook usableWebhook(int confirmations) {
    return new TransferWebhook(confirmations, true);
  }

  public static TransferWebhook unusableWebhook(int confirmations) {
    return new TransferWebhook(confirmations, false);
  }
}
