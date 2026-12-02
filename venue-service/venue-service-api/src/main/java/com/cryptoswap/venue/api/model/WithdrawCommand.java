package com.cryptoswap.venue.api.model;

import java.math.BigDecimal;
import java.util.UUID;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// Asks venue-service to withdraw the amount of the Asset from the Venue to the address, for an
// Exchange (ADR-0002). Published by exchange-service on VenueTopics.WITHDRAW_COMMANDS, keyed by the
// Exchange ID (ADR-0014). The idempotent reference names this request: a redelivery is sent at most
// once, and the same reference with another withdrawal is refused. The address is 1 to 128 printable
// ASCII characters with no space; custody-service checked it for the Asset when the Exchange was
// created. venue-service also dead-letters a request whose amount has more decimal places than the
// Asset.
public record WithdrawCommand(
  @NotNull UUID exchangeId,
  @NotBlank @Size(max = 64) String idempotencyReference,
  @NotNull Asset asset,
  @NotNull @Positive @Digits(integer = 20, fraction = 18) @DecimalMax("100000000000000000000") BigDecimal amount,
  @NotNull @Pattern(regexp = WithdrawCommand.ADDRESS) String address) {

  // Printable ASCII without the space, 1 to 128 characters: every address of our Assets, and no
  // control character, whitespace or lone surrogate.
  public static final String ADDRESS = "[\\x21-\\x7E]{1,128}";
}
