package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Builder(toBuilder = true)
public record HeldRefundAddressDecisionRequest(
  @NotNull HeldRefundAddressOutcome outcome,
  @NotBlank @Size(max = 128) @Pattern(regexp = "\\S+", message = "must have no whitespace") @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String refundAddress,
  @NotBlank @Size(max = 255) @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String reason) {
}
