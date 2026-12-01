package com.cryptoswap.venue.api.model;

import java.util.UUID;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Asks venue-service to report when the Venue has credited a deposit swept to it (ADR-0002). Published
// by exchange-service on VenueTopics.WATCH_DEPOSIT_COMMANDS, keyed by the Exchange ID (ADR-0014). The
// idempotent reference names this request: a redelivery with the same reference and deposit starts
// no second watch; the same reference with another deposit is refused. A transaction hash is 64
// hexadecimal digits, after 0x on Ethereum.
public record WatchDepositCommand(
  @NotNull UUID exchangeId,
  @NotBlank @Size(max = 64) String idempotencyReference,
  @NotNull Asset asset,
  @NotNull @Pattern(regexp = "(0x)?[0-9a-fA-F]{64}") String transactionHash) {
}
