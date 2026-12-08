package com.cryptoswap.compliance.api.model;

import lombok.Builder;
import java.math.BigDecimal;
import java.util.UUID;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Builder(toBuilder = true)
public record DepositScreeningRequest(
  @NotNull UUID exchangeId,
  @NotBlank @Size(max = 128) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) String reference,
  @NotNull Asset asset,
  @NotBlank @Size(max = 128) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) String depositAddress,
  @NotBlank @Size(max = 128) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) String transactionHash,
  @NotNull @Positive @DecimalMax(MAX_AMOUNT) @Digits(integer = 20, fraction = 18) BigDecimal amount) {

  static final String TRIMMED = "\\S(?:.*\\S)?";
  static final String TRIMMED_MESSAGE = "must not start or end with a space";
  static final String MAX_AMOUNT = "99999999999999999999.999999999999999999";
}
