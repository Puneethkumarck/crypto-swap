package com.cryptoswap.exchange.api.model;

import com.cryptoswap.exchange.api.model.validator.OnePairOrAll;
import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true)
@OnePairOrAll
public record CreationPauseRequest(
  @Nullable Asset send,
  @Nullable Asset receive,
  @NotBlank @Size(max = 255) @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String reason) {
}
