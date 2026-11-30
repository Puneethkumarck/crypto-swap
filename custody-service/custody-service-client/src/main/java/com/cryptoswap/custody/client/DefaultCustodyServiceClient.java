package com.cryptoswap.custody.client;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import java.util.UUID;

public class DefaultCustodyServiceClient implements CustodyServiceClient {

  private final CustodyServiceFeignClient feignClient;

  public DefaultCustodyServiceClient(CustodyServiceFeignClient feignClient) {
    this.feignClient = feignClient;
  }

  @Override
  public DepositAddressResponse assignDepositAddress(UUID exchangeId, AssignDepositAddressRequest request) {
    return feignClient.assignDepositAddress(exchangeId, request);
  }

  @Override
  public DepositAddressPoolResponse depositAddressPool(AssetCode asset) {
    return feignClient.depositAddressPool(asset);
  }

  @Override
  public AddressValidationResponse validateAddress(ValidateAddressRequest request) {
    return feignClient.validateAddress(request);
  }
}
