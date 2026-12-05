package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// An operator's Refund Address for a Guest who cannot give one (#42): the address, checked for the Asset the Exchange
// was sent, and why, which goes into the audit trail. Both must be well-formed Unicode, or a retry could not be matched
// with what was stored.
@Builder(toBuilder = true)
public record SetRefundAddressRequest(
  @NotBlank @Size(max = 128) @Pattern(regexp = "\\S+", message = "must have no whitespace") @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String refundAddress,
  @NotBlank @Size(max = 255) @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String reason) {
}
