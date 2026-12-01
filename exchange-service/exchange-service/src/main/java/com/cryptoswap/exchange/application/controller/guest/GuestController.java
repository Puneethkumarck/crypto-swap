package com.cryptoswap.exchange.application.controller.guest;

import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.api.model.Side;
import com.cryptoswap.exchange.application.controller.guest.mapper.GuestMapper;
import com.cryptoswap.exchange.domain.estimate.Estimator;
import com.cryptoswap.exchange.domain.estimate.model.core.EnteredAmount;
import com.cryptoswap.exchange.domain.estimate.model.core.Pair;
import lombok.RequiredArgsConstructor;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Public routes for Guests (ADR-0012): what they need before creating an Exchange, with no account.
// The amount arrives as text and is checked against its Asset before venue-service is asked.
@RestController
@RequiredArgsConstructor
class GuestController {

  private final Estimator estimator;
  private final GuestMapper mapper;

  @GetMapping(path = GuestRoutes.ASSETS, produces = MediaType.APPLICATION_JSON_VALUE)
  List<AssetResponse> assets() {
    return Arrays.stream(com.cryptoswap.exchange.domain.common.model.Asset.values()).map(mapper::toAssetResponse)
      .toList();
  }

  @GetMapping(path = GuestRoutes.PAIRS, produces = MediaType.APPLICATION_JSON_VALUE)
  List<PairResponse> pairs() {
    return Pair.all().stream().map(mapper::toResponse).toList();
  }

  @GetMapping(path = GuestRoutes.LIMITS, produces = MediaType.APPLICATION_JSON_VALUE)
  LimitsResponse limits(@RequestParam Asset send, @RequestParam Asset receive) {
    var pair = new Pair(mapper.toDomain(send), mapper.toDomain(receive));
    return mapper.toResponse(pair, estimator.limits(pair));
  }

  @GetMapping(path = GuestRoutes.ESTIMATES, produces = MediaType.APPLICATION_JSON_VALUE)
  EstimateResponse estimate(@RequestParam Asset send, @RequestParam Asset receive, @RequestParam Side side,
    @RequestParam String amount) {
    var pair = new Pair(mapper.toDomain(send), mapper.toDomain(receive));
    var entered = EnteredAmount.parse(amount, mapper.toDomain(side), pair);
    return mapper.toResponse(estimator.estimate(pair, entered));
  }
}
