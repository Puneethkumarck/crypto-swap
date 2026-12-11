package com.cryptoswap.exchange.api.model;

import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Builder(toBuilder = true)
public record CooldownDepositRescreenRequest(
  @NotBlank @Size(max = 200) @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String reason) {
}
