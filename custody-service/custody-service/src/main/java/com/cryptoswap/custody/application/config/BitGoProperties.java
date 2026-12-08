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

@Validated
@ConfigurationProperties("application.clients.bitgo")
public record BitGoProperties(
  @NotBlank String url,
  @NotBlank String accessToken,
  @NotBlank String webhookSecret,
  @NotBlank String webhookBaseUrl,
  @NotEmpty Map<Asset, @Valid BitGoWallet> wallets) {

  public BitGoProperties {
    if (wallets != null) {
      var missing = Arrays.stream(Asset.values()).filter(asset -> !wallets.containsKey(asset)).toList();
      if (!missing.isEmpty()) {
        throw new IllegalArgumentException("No BitGo wallet is configured for " + missing);
      }
    }
  }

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

    @Override
    public String toString() {
      return "BitGoWallet[coin=%s, transferCoin=%s, walletId=%s, holding=%s, feeEstimateSize=%d]".formatted(coin,
        transferCoin, walletId, holding, feeEstimateSize);
    }
  }

  public record HoldingWallet(@NotBlank String walletId, @NotBlank String address,
    @NotBlank String walletPassphrase) {

    @Override
    public String toString() {
      return "HoldingWallet[walletId=%s, address=%s]".formatted(walletId, address);
    }
  }

  public static final String TRANSFER_WEBHOOK_PATH = "/webhooks/bitgo/transfers";

  public String transferWebhookUrl() {
    return webhookBaseUrl.replaceAll("/+$", "") + TRANSFER_WEBHOOK_PATH;
  }

  @Override
  public String toString() {
    return "BitGoProperties[url=%s, webhookBaseUrl=%s, wallets=%s]".formatted(url, webhookBaseUrl, wallets);
  }
}
