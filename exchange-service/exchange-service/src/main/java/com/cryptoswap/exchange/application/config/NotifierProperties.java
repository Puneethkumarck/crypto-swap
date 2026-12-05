package com.cryptoswap.exchange.application.config;

import java.net.URI;
import java.time.Duration;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// The Notifier's email notices (#41, ADR-0007). website-url: the website's public origin, where a notice's link opens
// the Exchange's status page (NoticeLinks refuses a URL that is not http or https, or has a path). from: the sender
// address, a sender signature confirmed with the email vendor (ADR-0028). Neither has a default. action-token-lifetime:
// how long an emailed action token lets the Guest act after it is issued (ADR-0009), seven days by default.
@Validated
@ConfigurationProperties("application.notifier")
public record NotifierProperties(@NotNull URI websiteUrl, @NotBlank @Email String from,
  @NotNull Duration actionTokenLifetime) {
}
