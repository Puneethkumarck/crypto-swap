package com.cryptoswap.venue.infrastructure.client.binance;

import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.CoinConfig;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.DepositAddress;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.DepositRecord;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.ExchangeInfo;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.TickerPrice;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.TradeFee;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

// Binance's spot and wallet APIs. The /sapi/ calls are SIGNED: BinanceSigningInterceptor adds
// the API key header, the timestamp and the signature.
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
}
