package com.cryptoswap.ledger.api.model;

import lombok.Builder;
import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true)
public record PostingRequestedEvent(
  @Nullable UUID exchangeId,
  @Nullable @Size(max = 128) @Pattern(regexp = "\\S+") String depositAddress,
  @NotBlank @Size(max = 128) String reference,
  @NotBlank @Size(max = 255) String description,
  @NotNull @Size(min = 2, max = 100) List<@NotNull @Valid PostingEntry> entries) {
}
