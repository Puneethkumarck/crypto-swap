package com.cryptoswap.compliance.infrastructure.client.didit;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
record DiditWalletScreeningResponse(
  @Nullable String status,
  @JsonProperty("sanctions_hit") @Nullable Boolean sanctionsHit,
  @Nullable String severity) {
}
