package com.cryptoswap.venue.infrastructure.client.binance;

import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.AccountTrade;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.CoinConfig;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.DepositAddress;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.DepositRecord;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.ExchangeInfo;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.Order;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.TickerPrice;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.TradeFee;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.WithdrawAnswer;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.WithdrawalRecord;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "binance", url = "${application.clients.binance.url}", configuration = BinanceFeignConfiguration.class)
interface BinanceClient {

  @GetMapping("/api/v3/ticker/price")
  @Nullable
  TickerPrice tickerPrice(@RequestParam("symbol") String symbol);

  @GetMapping("/api/v3/exchangeInfo")
  @Nullable
  ExchangeInfo exchangeInfo(@RequestParam("symbol") String symbol);

  @GetMapping(BinanceSigningInterceptor.SIGNED_PREFIX + "v1/asset/tradeFee")
  @Nullable
  List<@Nullable TradeFee> tradeFee(@RequestParam("symbol") String symbol);

  @GetMapping(BinanceSigningInterceptor.SIGNED_PREFIX + "v1/capital/config/getall")
  @Nullable
  List<@Nullable CoinConfig> capitalConfig();

  @GetMapping(BinanceSigningInterceptor.SIGNED_PREFIX + "v1/capital/deposit/address")
  @Nullable
  DepositAddress depositAddress(@RequestParam("coin") String coin, @RequestParam("network") String network);

  @GetMapping(BinanceSigningInterceptor.SIGNED_PREFIX + "v1/capital/deposit/hisrec")
  @Nullable
  List<@Nullable DepositRecord> depositHistory(@RequestParam("coin") String coin, @RequestParam("txId") String txId,
    @RequestParam("startTime") long startTime, @RequestParam("endTime") long endTime);

  @PostMapping(BinanceSigningInterceptor.SIGNED_PREFIX + "v1/capital/withdraw/apply")
  @Nullable
  WithdrawAnswer withdraw(@RequestParam("coin") String coin, @RequestParam("network") String network,
    @RequestParam("address") String address, @RequestParam("amount") String amount,
    @RequestParam("withdrawOrderId") String withdrawOrderId);

  @GetMapping(BinanceSigningInterceptor.SIGNED_PREFIX + "v1/capital/withdraw/history")
  @Nullable
  List<@Nullable WithdrawalRecord> withdrawHistory(@RequestParam("coin") String coin,
    @RequestParam("withdrawOrderId") String withdrawOrderId, @RequestParam("startTime") long startTime,
    @RequestParam("endTime") long endTime);

  @PostMapping(BinanceSigningInterceptor.ORDER_PATH)
  @Nullable
  Order newOrder(@RequestParam("symbol") String symbol, @RequestParam("side") String side,
    @RequestParam("type") String type, @RequestParam(value = "quantity", required = false) @Nullable String quantity,
    @RequestParam(value = "quoteOrderQty", required = false) @Nullable String quoteOrderQty,
    @RequestParam("newClientOrderId") String newClientOrderId,
    @RequestParam("newOrderRespType") String newOrderRespType);

  @GetMapping(BinanceSigningInterceptor.ORDER_PATH)
  @Nullable
  Order queryOrder(@RequestParam("symbol") String symbol, @RequestParam("origClientOrderId") String origClientOrderId);

  @GetMapping(BinanceSigningInterceptor.TRADES_PATH)
  @Nullable
  List<@Nullable AccountTrade> myTrades(@RequestParam("symbol") String symbol, @RequestParam("orderId") long orderId);
}
