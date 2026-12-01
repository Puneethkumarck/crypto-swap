package com.cryptoswap.custody.api.model;

import java.math.BigDecimal;
import java.util.UUID;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

// Asks custody-service to move coins out of custody (ADR-0004). Published by exchange-service on
// CustodyTopics.TRANSFER_REQUESTS, keyed by the Exchange ID, or by the Deposit Address for the
// return of a deposit no Exchange holds (ADR-0014). The idempotent reference names this request:
// a redelivery is sent once, and the same reference with another transfer is refused. The amount
// is what the destination receives; the network fee is paid on top of it. Which other fields a
// request carries depends on its purpose (TransferPurpose); custody-service dead-letters a request
// that lacks a field its purpose needs or carries one it forbids.
public record RequestTransferCommand(
  @NotBlank @Size(max = 64) String idempotencyReference,
  @NotNull TransferPurpose purpose,
  @Nullable UUID exchangeId,
  @NotNull AssetCode asset,
  @NotNull @Positive @Digits(integer = 20, fraction = 18) @DecimalMax("100000000000000000000") BigDecimal amount,
  @Nullable @Size(min = 1, max = 128) String destinationAddress,
  @Nullable @Size(min = 1, max = 128) String depositTransferId,
  @Nullable @Size(min = 1, max = 128) String depositAddress) {
}
