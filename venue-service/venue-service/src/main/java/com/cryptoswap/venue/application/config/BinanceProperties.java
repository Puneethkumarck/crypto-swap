package com.cryptoswap.venue.application.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

// The Venue's credentials, read from the environment by venue-service only (ADR-0008, ADR-0015).
@ConfigurationProperties("application.binance")
public record BinanceProperties(
  String baseUrl,
  String apiKey,
  String secretKey,
  @DefaultValue("2s") Duration connectTimeout,
  @DefaultValue("5s") Duration readTimeout) {

  // The credentials never reach a log line through this record.
  @Override
  public String toString() {
    return "BinanceProperties[baseUrl=%s, apiKey=***, secretKey=***, connectTimeout=%s, readTimeout=%s]"
      .formatted(baseUrl, connectTimeout, readTimeout);
  }
}
