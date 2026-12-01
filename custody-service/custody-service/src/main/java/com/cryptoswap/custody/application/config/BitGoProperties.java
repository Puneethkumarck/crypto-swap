package com.cryptoswap.custody.application.config;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Arrays;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// BitGo Express and the BitGo wallet that holds each Asset's Deposit Addresses. The access
// token and the webhook secret come from the environment and are used only by the BitGo adapter
// (ADR-0004, ADR-0012). webhookBaseUrl: our public base URL, where BitGo calls the transfer
// webhook route.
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

  // coin: the wallet's coin, which issues its addresses. transferCoin: the name BitGo gives the
  // Asset's transfers and webhooks; an ERC-20 token's (usdt) differs from its wallet's (eth).
  public record BitGoWallet(@NotBlank String coin, @Nullable String transferCoin, @NotBlank String walletId) {

    public String transferCoinOrCoin() {
      return transferCoin == null || transferCoin.isBlank() ? coin : transferCoin;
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
