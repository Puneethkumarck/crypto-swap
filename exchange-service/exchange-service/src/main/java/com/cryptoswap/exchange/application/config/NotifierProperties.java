package com.cryptoswap.exchange.application.config;

import java.net.URI;
import java.time.Duration;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("application.notifier")
public record NotifierProperties(@NotNull URI websiteUrl, @NotBlank @Email String from,
  @NotNull Duration actionTokenLifetime) {
}
