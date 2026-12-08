package com.cryptoswap.venue.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("application.schedule.withdrawal-confirmation-poll")
public record WithdrawalConfirmationProperties(int maxAttempts, int withdrawalsPerPoll) {
}
