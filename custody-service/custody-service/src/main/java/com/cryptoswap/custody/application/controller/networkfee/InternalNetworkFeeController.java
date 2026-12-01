package com.cryptoswap.custody.application.controller.networkfee;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.application.controller.networkfee.mapper.NetworkFeeApiMapper;
import com.cryptoswap.custody.domain.transfer.NetworkFeeQueryHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Internal route (ADR-0017): the network fee one transfer of an Asset would cost now, so a
// refund's cost is known before it is asked for.
@RestController
@RequestMapping("/internal/v1")
@RequiredArgsConstructor
public class InternalNetworkFeeController {

  private final NetworkFeeQueryHandler queryHandler;
  private final NetworkFeeApiMapper mapper;

  @GetMapping("/network-fees/{asset}")
  public NetworkFeeResponse estimate(@PathVariable("asset") AssetCode asset) {
    return mapper.toResponse(queryHandler.estimate(mapper.toAsset(asset)));
  }
}
