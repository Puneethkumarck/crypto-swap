package com.cryptoswap.compliance.api.model;

import lombok.Builder;
import java.util.UUID;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Builder(toBuilder = true)
public record AddressScreeningRequest(
  @NotNull UUID exchangeId,
  @NotBlank @Size(max = 128) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) String reference,
  @NotNull Asset asset,
  @NotBlank @Size(max = 128) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) String address) {

  static final String TRIMMED = "\\S(?:.*\\S)?";
  static final String TRIMMED_MESSAGE = "must not start or end with a space";
}
