package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.DepositScreeningRequest.TRIMMED;
import static com.cryptoswap.compliance.api.model.DepositScreeningRequest.TRIMMED_MESSAGE;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// An operator's review decision for an Exchange, sent by exchange-service's Ops Console under an Idempotency-Key.
// The operator is the identity the Ops Console gives; compliance-service records it as given. Text fields must be
// well-formed Unicode: a lone UTF-16 surrogate cannot be stored as sent, so a retry would no longer match the record.
@Builder(toBuilder = true)
public record ReviewDecisionRequest(
  @NotNull ReviewOutcome outcome,
  @NotBlank @Size(max = 128) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) @Pattern(regexp = WELL_FORMED, message = WELL_FORMED_MESSAGE) String operator) {

  static final String WELL_FORMED = "\\P{Cs}*";
  static final String WELL_FORMED_MESSAGE = "must be well-formed Unicode";
}
