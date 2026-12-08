package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.DepositScreeningRequest.TRIMMED;
import static com.cryptoswap.compliance.api.model.DepositScreeningRequest.TRIMMED_MESSAGE;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Builder(toBuilder = true)
public record ReviewDecisionRequest(
  @NotNull ReviewOutcome outcome,
  @NotBlank @Size(max = 128) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) @Pattern(regexp = WELL_FORMED, message = WELL_FORMED_MESSAGE) String operator) {

  static final String WELL_FORMED = "\\P{Cs}*";
  static final String WELL_FORMED_MESSAGE = "must be well-formed Unicode";
}
