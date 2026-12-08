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
