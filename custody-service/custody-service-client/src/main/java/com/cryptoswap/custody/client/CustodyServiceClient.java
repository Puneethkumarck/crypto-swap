package com.cryptoswap.custody.client;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import java.util.UUID;

public interface CustodyServiceClient {

  DepositAddressResponse assignDepositAddress(UUID exchangeId, AssignDepositAddressRequest request);

  DepositAddressPoolResponse depositAddressPool(AssetCode asset);

  AddressValidationResponse validateAddress(ValidateAddressRequest request);

  NetworkFeeResponse estimateNetworkFee(AssetCode asset);
}
