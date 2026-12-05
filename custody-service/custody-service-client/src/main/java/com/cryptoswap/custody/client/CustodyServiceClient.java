package com.cryptoswap.custody.client;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import java.util.UUID;

// What consumers inject. An unavailable custody vendor surfaces as CustodyServiceUnavailableException
// (ADR-0019), an empty Deposit Address pool (409 CSW-CUS-0002) on an assignment as
// DepositAddressPoolEmptyException; any other refused call as a feign.FeignException carrying the
// ApiError body, for the consumer's adapter to translate.
public interface CustodyServiceClient {

  // Idempotent on the Exchange ID: asking again returns the same address.
  DepositAddressResponse assignDepositAddress(UUID exchangeId, AssignDepositAddressRequest request);

  DepositAddressPoolResponse depositAddressPool(AssetCode asset);

  AddressValidationResponse validateAddress(ValidateAddressRequest request);

  // The custody vendor's current network fee for one transfer of the Asset, in the Asset the fee
  // is paid in (ETH for the ERC-20 Assets).
  NetworkFeeResponse estimateNetworkFee(AssetCode asset);
}
