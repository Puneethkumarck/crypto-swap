package com.cryptoswap.custody.application.config;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// BitGo Express and the BitGo wallet that holds each Asset's Deposit Addresses. The access
// token comes from the environment and is used only by the BitGo client (ADR-0004).
@Validated
@ConfigurationProperties("application.clients.bitgo")
public record BitGoProperties(
  @NotBlank String url,
  @NotBlank String accessToken,
  @NotEmpty Map<Asset, @Valid BitGoWallet> wallets) {

  public record BitGoWallet(@NotBlank String coin, @NotBlank String walletId) {
  }

  // The token is a credential: it never appears in a log or an error message.
  @Override
  public String toString() {
    return "BitGoProperties[url=%s, wallets=%s]".formatted(url, wallets);
  }
}
