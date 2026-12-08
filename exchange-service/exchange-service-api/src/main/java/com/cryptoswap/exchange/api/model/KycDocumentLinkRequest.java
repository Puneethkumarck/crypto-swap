package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Builder(toBuilder = true)
public record KycDocumentLinkRequest(
  @NotBlank @Size(max = 256) @Pattern(regexp = "\\S(?:.*\\S)?", message = "must not start or end with a space") @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String documentReference,
  @NotBlank @Size(max = 255) @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String reason) {
}
