package com.cryptoswap.venue.infrastructure.client.binance;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.quote.Venue;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.quote.model.core.VenueMarket;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.ExchangeInfo;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.Filter;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.NetworkConfig;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.SymbolInfo;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.TickerPrice;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.TradeFee;
import feign.FeignException;
import feign.RetryableException;
import lombok.RequiredArgsConstructor;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

// Translates between the Venue port and Binance's spot and wallet APIs; what the answers mean for
// a quote is the domain's. Every call is a read, so a server error or a timeout is tried up to three
// times in all.
@Component
@RequiredArgsConstructor
class BinanceVenueAdapter implements Venue {

  private static final String VENUE = "Binance";
  private static final String TRADING = "TRADING";
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int RATE_LIMIT_BAN = 418;

  // The six Binance markets that cover the 12 pairs, base Asset first.
  private static final List<List<Asset>> MARKETS = List.of(
    List.of(Asset.BTC, Asset.USDT), List.of(Asset.ETH, Asset.USDT), List.of(Asset.ETH, Asset.BTC),
    List.of(Asset.BTC, Asset.USDC), List.of(Asset.ETH, Asset.USDC), List.of(Asset.USDC, Asset.USDT));

  private final BinanceFeignClient binance;

  @Override
  @Retryable(includes = VenueServerException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public VenueMarket market(Pair pair) {
    var assets = MARKETS.stream()
      .filter(market -> market.contains(pair.send()) && market.contains(pair.receive()))
      .findFirst()
      .orElseThrow(() -> new IllegalArgumentException("No Binance market for " + pair));
    var base = assets.getFirst();
    var quote = assets.getLast();
    var symbol = base.name() + quote.name();

    var lastPrice = Optional.ofNullable(call(() -> binance.tickerPrice(symbol))).map(TickerPrice::price)
      .orElseThrow(() -> VenueUnavailableException.unexpectedAnswer("Binance gave no price for " + symbol));
    var info = symbolInfo(symbol, base, quote);
    var lotSize = filter(info, "LOT_SIZE");
    var notional = filter(info, "NOTIONAL");
    if (lotSize == null || notional == null || lotSize.minQty() == null || lotSize.maxQty() == null
      || notional.minNotional() == null || notional.maxNotional() == null) {
      throw VenueUnavailableException.unexpectedAnswer("Binance gave no LOT_SIZE and NOTIONAL limits for " + symbol);
    }
    return new VenueMarket(base, quote, TRADING.equals(info.status()), lastPrice, lotSize.minQty(),
      lotSize.maxQty(), notional.minNotional(), notional.maxNotional(), takerFeeRate(symbol));
  }

  @Override
  @Retryable(includes = VenueServerException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public BigDecimal withdrawalFee(Asset asset) {
    var network = networkOf(asset);
    var coins = call(binance::capitalConfig);
    return Optional.ofNullable(coins).orElse(List.of()).stream()
      .filter(coin -> asset.name().equals(coin.coin()))
      .flatMap(coin -> Optional.ofNullable(coin.networkList()).orElse(List.of()).stream())
      .filter(config -> network.equals(config.network()))
      .map(NetworkConfig::withdrawFee)
      .filter(Objects::nonNull)
      .findFirst()
      .orElseThrow(() -> VenueUnavailableException.unexpectedAnswer(
        "Binance reports no withdrawal fee for %s on %s".formatted(asset, network)));
  }

  // Binance's network codes, unverified until the vendor sandbox check (#47).
  private static String networkOf(Asset asset) {
    return switch (asset.network()) {
      case BITCOIN -> "BTC";
      case ETHEREUM -> "ETH";
    };
  }

  private SymbolInfo symbolInfo(String symbol, Asset base, Asset quote) {
    var exchangeInfo = call(() -> binance.exchangeInfo(symbol));
    var info = Optional.ofNullable(exchangeInfo).map(ExchangeInfo::symbols).orElse(List.of()).stream()
      .filter(candidate -> symbol.equals(candidate.symbol()))
      .findFirst()
      .orElseThrow(
        () -> VenueUnavailableException.unexpectedAnswer("Binance gave no exchange information for " + symbol));
    if (!base.name().equals(info.baseAsset()) || !quote.name().equals(info.quoteAsset())) {
      throw VenueUnavailableException.unexpectedAnswer("Binance lists %s as %s/%s, expected %s/%s".formatted(symbol,
        info.baseAsset(), info.quoteAsset(), base, quote));
    }
    return info;
  }

  private static @Nullable Filter filter(SymbolInfo info, String type) {
    return Optional.ofNullable(info.filters()).orElse(List.of()).stream()
      .filter(filter -> type.equals(filter.filterType()))
      .findFirst()
      .orElse(null);
  }

  private BigDecimal takerFeeRate(String symbol) {
    var fees = call(() -> binance.tradeFee(symbol));
    return Optional.ofNullable(fees).orElse(List.of()).stream()
      .filter(fee -> symbol.equals(fee.symbol()))
      .map(TradeFee::takerCommission)
      .filter(Objects::nonNull)
      .findFirst()
      .orElseThrow(() -> VenueUnavailableException.unexpectedAnswer("Binance gave no trade fee for " + symbol));
  }

  // A timeout or a refused connection reaches here as Feign's RetryableException. A 4xx answers a
  // request built from our configuration, so it is a refusal (ADR-0019), except Binance's rate
  // limit (429) and the ban that follows ignored 429s (418), which say "try later".
  // Feign makes a 429 with a Retry-After header a RetryableException, so the status is read first.
  private static <T> @Nullable T call(Supplier<@Nullable T> request) {
    try {
      return request.get();
    } catch (FeignException e) {
      throw translate(e);
    }
  }

  private static RuntimeException translate(FeignException exception) {
    if (exception.status() == TOO_MANY_REQUESTS || exception.status() == RATE_LIMIT_BAN) {
      return VenueUnavailableException.limitedRate(VENUE, exception.status(), exception);
    }
    if (exception instanceof RetryableException || exception instanceof FeignException.FeignServerException) {
      return VenueServerException.noAnswer(VENUE, exception);
    }
    if (exception instanceof FeignException.FeignClientException) {
      return VenueRefusedException.refused(VENUE, exception.status(), exception);
    }
    return VenueUnavailableException.unreadableAnswer(VENUE, exception);
  }
}
