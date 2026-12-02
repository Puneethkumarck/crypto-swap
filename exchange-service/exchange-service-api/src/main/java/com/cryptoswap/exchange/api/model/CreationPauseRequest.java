package com.cryptoswap.exchange.api.model;

import com.cryptoswap.exchange.api.model.validator.OnePairOrAll;
import lombok.Builder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

// An operator's pause or resume of the creation of new Exchanges: for the ordered pair send to receive
// when both are given, for all pairs when neither is. The reason goes into the audit trail; it must be
// well-formed Unicode, or it could not be stored as sent.
@Builder(toBuilder = true)
@OnePairOrAll
public record CreationPauseRequest(
  @Nullable Asset send,
  @Nullable Asset receive,
  @NotBlank @Size(max = 255) @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String reason) {
}
