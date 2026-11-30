package com.cryptoswap.custody.client;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import java.util.UUID;

// What consumers inject. A refused call surfaces as a feign.FeignException carrying the
// ApiError body, for the consumer's adapter to translate.
public interface CustodyServiceClient {

  // Idempotent on the Exchange ID: asking again returns the same address.
  DepositAddressResponse assignDepositAddress(UUID exchangeId, AssignDepositAddressRequest request);

  DepositAddressPoolResponse depositAddressPool(AssetCode asset);

  AddressValidationResponse validateAddress(ValidateAddressRequest request);
}
