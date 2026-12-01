package com.cryptoswap.venue.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

// The deposit-credit poll: max-attempts is how many failures specific to a watch it may have before
// it is marked failed; watches-per-poll bounds the Venue calls one poll makes. The poll's delays are
// read by the job's @Scheduled.
@ConfigurationProperties("application.schedule.deposit-credit-poll")
public record DepositWatchProperties(int maxAttempts, int watchesPerPoll) {
}
