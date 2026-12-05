package com.cryptoswap.exchange.application.config;

import java.net.URI;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// Postmark, which sends the email notices (ADR-0028). url: its API, https://api.postmarkapp.com by default.
// server-token: the server's API token, with no default. message-stream: the transactional stream, outbound by default.
@Validated
@ConfigurationProperties("application.clients.postmark")
public record PostmarkProperties(@NotNull URI url, @NotBlank String serverToken, @NotBlank String messageStream) {

  // Never the token.
  @Override
  public String toString() {
    return "PostmarkProperties[url=%s, serverToken=hidden, messageStream=%s]".formatted(url, messageStream);
  }
}
