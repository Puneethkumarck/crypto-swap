package com.cryptoswap.venue.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("application.binance")
public record BinanceProperties(String apiKey, String secretKey) {

  @Override
  public String toString() {
    return "BinanceProperties[apiKey=***, secretKey=***]";
  }
}
