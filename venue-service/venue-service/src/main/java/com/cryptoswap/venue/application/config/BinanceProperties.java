package com.cryptoswap.venue.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

// The Venue's credentials, read from the environment by venue-service only (ADR-0008, ADR-0015).
// The client's timeouts are under spring.cloud.openfeign.client.config.binance.
@ConfigurationProperties("application.binance")
public record BinanceProperties(String baseUrl, String apiKey, String secretKey) {

  // The credentials never reach a log line through this record.
  @Override
  public String toString() {
    return "BinanceProperties[baseUrl=%s, apiKey=***, secretKey=***]".formatted(baseUrl);
  }
}
