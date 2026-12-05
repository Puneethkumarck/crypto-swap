package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.ApprovalRequest;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.AssetResponse;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.EstimateResponse;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.GuestRoutes;
import com.cryptoswap.exchange.api.model.LimitsResponse;
import com.cryptoswap.exchange.api.model.PairResponse;
import com.cryptoswap.exchange.api.model.RefundAddressRequest;
import com.cryptoswap.exchange.api.model.Side;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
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

  @PostMapping(path = GuestRoutes.EXCHANGES, consumes = "application/json")
  ExchangeResponse createExchange(@RequestHeader(GuestRoutes.IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
    @RequestHeader(GuestRoutes.CLIENT_IP_HEADER) String clientIp, @RequestBody CreateExchangeRequest request);

  @GetMapping(GuestRoutes.EXCHANGE)
  ExchangeResponse exchange(@PathVariable("exchangeId") UUID exchangeId);

  @PostMapping(path = GuestRoutes.REFUND_ADDRESS, consumes = "application/json")
  ExchangeResponse giveRefundAddress(@PathVariable("exchangeId") UUID exchangeId,
    @RequestHeader(GuestRoutes.IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
    @RequestBody RefundAddressRequest request);

  @PostMapping(path = GuestRoutes.APPROVAL, consumes = "application/json")
  ExchangeResponse answerApproval(@PathVariable("exchangeId") UUID exchangeId,
    @RequestHeader(GuestRoutes.IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
    @RequestBody ApprovalRequest request);
}
