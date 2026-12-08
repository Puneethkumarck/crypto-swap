package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BitGoSendCoinsResponse(
  @Nullable String status,
  @Nullable String txid,
  @Nullable BitGoTransferResponse transfer,
  @Nullable PendingApproval pendingApproval) {

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record PendingApproval(@Nullable String id) {
  }
}
