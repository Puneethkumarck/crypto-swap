package com.cryptoswap.exchange.application.config;

import java.net.URI;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("application.clients.postmark")
public record PostmarkProperties(@NotNull URI url, @NotBlank String serverToken, @NotBlank String messageStream) {

  @Override
  public String toString() {
    return "PostmarkProperties[url=%s, serverToken=hidden, messageStream=%s]".formatted(url, messageStream);
  }
}
