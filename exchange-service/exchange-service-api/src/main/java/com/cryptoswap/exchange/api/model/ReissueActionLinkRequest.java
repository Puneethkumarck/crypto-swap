package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// An operator's order to email a Guest a new action link (#43): the address to send it to, one plain address by the
// rule creation uses, and why, which goes into the audit trail. The reason must not hold the Guest's contact details,
// since every operator reads it back. The address is never printed.
@Builder(toBuilder = true)
public record ReissueActionLinkRequest(
  @NotNull @Pattern(regexp = CreateExchangeRequest.EMAIL_PATTERN, message = CreateExchangeRequest.NOT_AN_EMAIL) @Size(max = 254) String email,
  @NotBlank @Size(max = 255) @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String reason) {

  @Override
  public String toString() {
    return "ReissueActionLinkRequest[reason=%s]".formatted(reason);
  }
}
