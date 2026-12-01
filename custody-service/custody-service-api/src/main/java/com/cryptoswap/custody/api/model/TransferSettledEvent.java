package com.cryptoswap.custody.api.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// The one result of a RequestTransferCommand, published by custody-service on
// CustodyTopics.TRANSFER_RESULTS through its outbox, keyed as the request was: by the Exchange ID,
// or by the Deposit Address of a returned deposit no Exchange holds (ADR-0014). transferId is
// custody-service's public ID of the transfer. COMPLETED: the custody vendor accepted the send,
// and vendorTransferId and transactionHash are set; networkFee, in networkFeeAsset (ETH for the
// ERC-20 Assets), is set when the vendor reported it. FAILED: nothing was sent, and failureReason
// says why. destinationAddress is where the coins were sent: for a completed move to the holding
// wallet, the holding wallet's own address; for a failed move to it, null.
public record TransferSettledEvent(
  UUID transferId,
  String idempotencyReference,
  TransferPurpose purpose,
  @Nullable UUID exchangeId,
  AssetCode asset,
  BigDecimal amount,
  @Nullable String destinationAddress,
  @Nullable String depositTransferId,
  @Nullable String depositAddress,
  TransferOutcome outcome,
  @Nullable String vendorTransferId,
  @Nullable String transactionHash,
  @Nullable BigDecimal networkFee,
  @Nullable AssetCode networkFeeAsset,
  @Nullable String failureReason,
  Instant settledAt) {
}
