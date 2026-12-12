package com.cryptoswap.compliance.api.model;

import lombok.Builder;
import java.util.UUID;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true)
@RecipientAddressFormat
@OneScreeningSubject
public record RecipientAddressScreeningRequest(
  @Nullable UUID exchangeId,
  @NotNull Asset asset,
  @NotBlank String address,
  @NotBlank @Size(max = 128) String reference,
  @Nullable UUID unassignedDepositId) {

  public RecipientAddressScreeningRequest(UUID exchangeId, Asset asset, String address, String reference) {
    this(exchangeId, asset, address, reference, null);
  }

  public static RecipientAddressScreeningRequest forUnassignedDeposit(UUID unassignedDepositId, Asset asset,
    String address, String reference) {
    return new RecipientAddressScreeningRequest(null, asset, address, reference, unassignedDepositId);
  }
}
