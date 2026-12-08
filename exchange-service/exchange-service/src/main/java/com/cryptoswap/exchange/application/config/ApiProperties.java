package com.cryptoswap.exchange.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("application.api")
public record ApiProperties(String errorDocsUrl) {
}
