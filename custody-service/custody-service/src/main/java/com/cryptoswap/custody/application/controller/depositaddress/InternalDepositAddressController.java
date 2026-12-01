package com.cryptoswap.custody.application.controller.depositaddress;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.application.controller.depositaddress.mapper.DepositAddressApiMapper;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressPoolQueryHandler;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressService;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Internal routes (ADR-0017). Assignment is idempotent on the Exchange ID in the path (ADR-0010).
@RestController
@RequestMapping("/internal/v1")
@RequiredArgsConstructor
public class InternalDepositAddressController {

  private final DepositAddressService depositAddressService;
  private final DepositAddressPoolQueryHandler poolQueryHandler;
  private final DepositAddressApiMapper mapper;

  @PutMapping("/exchanges/{exchangeId}/deposit-address")
  public DepositAddressResponse assign(@PathVariable("exchangeId") UUID exchangeId,
    @Valid @RequestBody AssignDepositAddressRequest request) {
    return mapper.toResponse(depositAddressService.assign(exchangeId, mapper.toAsset(request.asset())));
  }

  @GetMapping("/deposit-address-pools/{asset}")
  public DepositAddressPoolResponse pool(@PathVariable("asset") AssetCode asset) {
    return mapper.toResponse(poolQueryHandler.poolOf(mapper.toAsset(asset)));
  }
}
