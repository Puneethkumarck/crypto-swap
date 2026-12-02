package com.cryptoswap.venue.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

// The withdrawal confirmation poll: max-attempts is how many failures specific to a withdrawal it
// counts before it parks it; withdrawals-per-poll bounds the Venue calls one poll makes. The poll's
// delays are read by the job's @Scheduled.
@ConfigurationProperties("application.schedule.withdrawal-confirmation-poll")
public record WithdrawalConfirmationProperties(int maxAttempts, int withdrawalsPerPoll) {
}
