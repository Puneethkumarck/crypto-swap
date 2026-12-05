package com.cryptoswap.exchange.application.config;

import java.time.Duration;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// deposit-window: how long a Guest has to send the deposit after creating an Exchange (24 hours by
// default; #3, story 77). late-deposit-window: how long after that deadline an Expired Exchange still takes a
// first deposit (7 days by default; #3, story 49). creation-timeout: the budget one creation answers within, a 503
// past it; it stays below exchange-service-client's read timeout, so a caller gets the 503 rather than its own
// timeout. posting-timeout and screening-timeout: how long the Exchange Workflow waits for ledger-service's result
// for the deposit's Posting, and for a deposit screening decision, before the Exchange stops for an operator
// (ADR-0024); PostingTimeout and ScreeningTimeout refuse one that is not positive. venue-order-timeout: how long it
// waits for venue-service's result for a Venue Order, and max-venue-orders: the most Venue Orders one Exchange
// places before it stops for an operator (#26); VenueOrderTimeout and VenueOrderCap refuse a value out of range.
// payout-timeout: how long it waits for venue-service's result for the payout's withdrawal (#28); PayoutTimeout
// refuses one that is not positive. refund-timeout: how long it waits for custody-service's result for the refund
// (#30); RefundTimeout refuses one that is not positive.
@Validated
@ConfigurationProperties("application.exchange")
public record ExchangeProperties(
  @NotNull Duration depositWindow,
  @NotNull Duration lateDepositWindow,
  @NotNull Duration creationTimeout,
  @NotNull Duration postingTimeout,
  @NotNull Duration screeningTimeout,
  @NotNull Duration sweepTimeout,
  @NotNull Duration venueCreditTimeout,
  @NotNull Duration venueOrderTimeout,
  @NotNull Integer maxVenueOrders,
  @NotNull Duration payoutTimeout,
  @NotNull Duration refundTimeout) {
}
