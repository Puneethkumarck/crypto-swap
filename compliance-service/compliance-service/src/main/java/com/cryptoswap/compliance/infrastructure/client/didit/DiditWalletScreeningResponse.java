package com.cryptoswap.compliance.infrastructure.client.didit;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

// Only the fields the adapter maps; Didit's scores, counterparties and raw provider payload are ignored.
@JsonIgnoreProperties(ignoreUnknown = true)
record DiditWalletScreeningResponse(
  @Nullable String status,
  @JsonProperty("sanctions_hit") @Nullable Boolean sanctionsHit,
  @Nullable String severity) {
}
