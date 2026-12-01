package com.cryptoswap.compliance.infrastructure.client.didit;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.jspecify.annotations.Nullable;

// Only the fields the adapter maps: the transaction's status and its provider results. Scores, rule runs, parties
// and the providers' raw payloads are ignored.
@JsonIgnoreProperties(ignoreUnknown = true)
record DiditTransactionResponse(
  @Nullable String status,
  @JsonProperty("provider_results") @Nullable List<ProviderResult> providerResults) {

  @JsonIgnoreProperties(ignoreUnknown = true)
  record ProviderResult(
    @JsonProperty("result_type") @Nullable String resultType,
    @Nullable String status,
    @Nullable String severity) {
  }
}
