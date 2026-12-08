package com.cryptoswap.venue.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("application.schedule.deposit-credit-poll")
public record DepositWatchProperties(int maxAttempts, int watchesPerPoll) {
}
