package com.cryptoswap.custody.application.config;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Arrays;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// BitGo Express and the BitGo wallets of each Asset: the one that holds its Deposit Addresses and
// the holding wallet for unclaimed funds (ADR-0004). The access token, the webhook secret and the
// wallet passphrases come from the environment and are used only by the BitGo adapter (ADR-0004,
// ADR-0012). webhookBaseUrl: our public base URL, where BitGo calls the transfer webhook route.
@Validated
@ConfigurationProperties("application.clients.bitgo")
public record BitGoProperties(
  @NotBlank String url,
  @NotBlank String accessToken,
  @NotBlank String webhookSecret,
  @NotBlank String webhookBaseUrl,
  @NotEmpty Map<Asset, @Valid BitGoWallet> wallets) {

  // Every Asset needs its wallet, so the service does not start without one rather than fail
  // each time it reaches the missing Asset.
  public BitGoProperties {
    if (wallets != null) {
      var missing = Arrays.stream(Asset.values()).filter(asset -> !wallets.containsKey(asset)).toList();
      if (!missing.isEmpty()) {
        throw new IllegalArgumentException("No BitGo wallet is configured for " + missing);
      }
    }
  }

  // coin: the wallet's coin, which issues its addresses and quotes its fees. transferCoin: the name
  // BitGo gives the Asset's transfers and webhooks, and sends it under; an ERC-20 token's (usdt)
  // differs from its wallet's (eth). walletPassphrase: decrypts the wallet's key for a send.
  // feeEstimateSize: the size of one transfer the fee estimate is for, in bytes on Bitcoin and in
  // gas on Ethereum.
  public record BitGoWallet(
    @NotBlank String coin,
    @Nullable String transferCoin,
    @NotBlank String walletId,
    @NotBlank String walletPassphrase,
    @NotNull @Valid HoldingWallet holding,
    @Positive long feeEstimateSize) {

    public String transferCoinOrCoin() {
      return transferCoin == null || transferCoin.isBlank() ? coin : transferCoin;
    }

    // The passphrase is a credential: it never appears in a log or an error message.
    @Override
    public String toString() {
      return "BitGoWallet[coin=%s, transferCoin=%s, walletId=%s, holding=%s, feeEstimateSize=%d]".formatted(coin,
        transferCoin, walletId, holding, feeEstimateSize);
    }
  }

  // The wallet unclaimed funds are moved to, and the address of it they are sent to.
  public record HoldingWallet(@NotBlank String walletId, @NotBlank String address,
    @NotBlank String walletPassphrase) {

    @Override
    public String toString() {
      return "HoldingWallet[walletId=%s, address=%s]".formatted(walletId, address);
    }
  }

  // The route BitGo calls with a transfer webhook; the controller maps it.
  public static final String TRANSFER_WEBHOOK_PATH = "/webhooks/bitgo/transfers";

  public String transferWebhookUrl() {
    return webhookBaseUrl.replaceAll("/+$", "") + TRANSFER_WEBHOOK_PATH;
  }

  // The token and the secret are credentials: they never appear in a log or an error message.
  @Override
  public String toString() {
    return "BitGoProperties[url=%s, webhookBaseUrl=%s, wallets=%s]".formatted(url, webhookBaseUrl, wallets);
  }
}
