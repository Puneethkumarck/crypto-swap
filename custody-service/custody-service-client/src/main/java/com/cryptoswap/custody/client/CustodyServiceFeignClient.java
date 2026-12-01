package com.cryptoswap.custody.client;

import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

// custody-service's internal routes. They are admitted by the private network, so no
// Authorization header is sent (ADR-0017).
@FeignClient(name = "custody-service", url = "${application.clients.custody-service.url}")
public interface CustodyServiceFeignClient {

  @PutMapping("/internal/v1/exchanges/{exchangeId}/deposit-address")
  DepositAddressResponse assignDepositAddress(@PathVariable("exchangeId") UUID exchangeId,
    @RequestBody AssignDepositAddressRequest request);

  @GetMapping("/internal/v1/deposit-address-pools/{asset}")
  DepositAddressPoolResponse depositAddressPool(@PathVariable("asset") AssetCode asset);

  @PostMapping("/internal/v1/address-validations")
  AddressValidationResponse validateAddress(@RequestBody ValidateAddressRequest request);

  @GetMapping("/internal/v1/network-fees/{asset}")
  NetworkFeeResponse estimateNetworkFee(@PathVariable("asset") AssetCode asset);
}
