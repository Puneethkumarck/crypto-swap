package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// An operator's return of an unassigned deposit to its sender: the address to send it to, checked for the deposit's
// Asset, and why, which goes into the audit trail. Both must be well-formed Unicode, or a retry could not be matched
// with what was stored.
@Builder(toBuilder = true)
public record ReturnUnassignedDepositRequest(
  @NotBlank @Size(max = 128) @Pattern(regexp = "\\S+", message = "must have no whitespace") @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String destinationAddress,
  @NotBlank @Size(max = 255) @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String reason) {
}
