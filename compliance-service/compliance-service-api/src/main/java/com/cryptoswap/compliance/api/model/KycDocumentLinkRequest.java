package com.cryptoswap.compliance.api.model;

import static com.cryptoswap.compliance.api.model.DepositScreeningRequest.TRIMMED;
import static com.cryptoswap.compliance.api.model.DepositScreeningRequest.TRIMMED_MESSAGE;
import static com.cryptoswap.compliance.api.model.ReviewDecisionRequest.WELL_FORMED;
import static com.cryptoswap.compliance.api.model.ReviewDecisionRequest.WELL_FORMED_MESSAGE;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Builder(toBuilder = true)
public record KycDocumentLinkRequest(
  @NotBlank @Size(max = 256) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) @Pattern(regexp = WELL_FORMED, message = WELL_FORMED_MESSAGE) String documentReference,
  @NotBlank @Size(max = 128) @Pattern(regexp = TRIMMED, message = TRIMMED_MESSAGE) @Pattern(regexp = WELL_FORMED, message = WELL_FORMED_MESSAGE) String operator) {
}
