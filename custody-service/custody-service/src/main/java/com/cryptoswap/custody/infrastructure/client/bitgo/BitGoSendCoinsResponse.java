package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

// The fields of BitGo Express's sendcoins answer (SendManyResponse in BitGoJS sendmany.ts) a sent
// transfer is built from. A send waiting for approval has pendingApproval and no txid.
@JsonIgnoreProperties(ignoreUnknown = true)
public record BitGoSendCoinsResponse(
  @Nullable String status,
  @Nullable String txid,
  @Nullable BitGoTransferResponse transfer,
  @Nullable PendingApproval pendingApproval) {

  // The approval BitGo holds the send for; id names it.
  @JsonIgnoreProperties(ignoreUnknown = true)
  public record PendingApproval(@Nullable String id) {
  }
}
