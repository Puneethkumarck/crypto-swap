package com.cryptoswap.exchange.api.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Builder;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

// An operator's pause or resume of the creation of new Exchanges: for the ordered pair send to receive
// when both are given, for all pairs when neither is. The reason goes into the audit trail; it must be
// well-formed Unicode, or it could not be stored as sent.
@Builder(toBuilder = true)
public record CreationPauseRequest(
  @Nullable Asset send,
  @Nullable Asset receive,
  @NotBlank @Size(max = 255) @Pattern(regexp = "\\P{Cs}*", message = "must be well-formed Unicode") String reason) {

  @JsonIgnore
  @AssertTrue(message = "send and receive must both be given, for one pair, or both left out, for all pairs")
  public boolean isOnePairOrAll() {
    return (send == null) == (receive == null);
  }
}
