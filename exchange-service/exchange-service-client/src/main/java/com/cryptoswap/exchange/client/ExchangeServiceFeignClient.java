package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.api.model.Side;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

interface ExchangeServiceFeignClient {

  @GetMapping(GuestRoutes.ASSETS)
  List<AssetResponse> assets();

  @GetMapping(GuestRoutes.PAIRS)
  List<PairResponse> pairs();

  @GetMapping(GuestRoutes.LIMITS)
  LimitsResponse limits(@RequestParam("send") Asset send, @RequestParam("receive") Asset receive);

  @GetMapping(GuestRoutes.ESTIMATES)
  EstimateResponse estimate(@RequestParam("send") Asset send, @RequestParam("receive") Asset receive,
    @RequestParam("side") Side side, @RequestParam("amount") String amount);
}
