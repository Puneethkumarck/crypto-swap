package com.cryptoswap.venue.infrastructure.client.binance;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.quote.VenueTermsProvider;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.quote.model.core.VenueMarket;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.Filter;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.SymbolInfo;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.TradeFee;
import com.cryptoswap.venue.infrastructure.client.binance.mapper.BinanceMarketMapper;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

// Translates between the VenueTermsProvider port and Binance's spot and wallet APIs; what the
// answers mean for a quote is the domain's. Every call is a read, so a server error or a timeout is
// tried up to three times in all.
@Component
@RequiredArgsConstructor
class BinanceVenueAdapter implements VenueTermsProvider {

  private static final String VENUE = "Binance";
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int RATE_LIMIT_BAN = 418;

  // The six Binance markets that cover the 12 pairs, base Asset first.
  private static final List<List<Asset>> MARKETS = List.of(
    List.of(Asset.BTC, Asset.USDT), List.of(Asset.ETH, Asset.USDT), List.of(Asset.ETH, Asset.BTC),
    List.of(Asset.BTC, Asset.USDC), List.of(Asset.ETH, Asset.USDC), List.of(Asset.USDC, Asset.USDT));

  private final BinanceClient binance;
  private final BinanceMarketMapper mapper;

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

    var ticker = call(() -> binance.tickerPrice(symbol));
    if (ticker == null || ticker.price() == null) {
      throw VenueUnavailableException.unexpectedAnswer("Binance gave no price for " + symbol);
    }
    var info = symbolInfo(symbol, base, quote);
    var lotSize = filter(info, "LOT_SIZE");
    var notional = filter(info, "NOTIONAL");
    if (lotSize == null || notional == null || lotSize.minQty() == null || lotSize.maxQty() == null
      || notional.minNotional() == null || notional.maxNotional() == null) {
      throw VenueUnavailableException.unexpectedAnswer("Binance gave no LOT_SIZE and NOTIONAL limits for " + symbol);
    }
    return mapper.toMarket(base, quote, ticker, info, lotSize, notional, tradeFee(symbol));
  }

  @Override
  @Retryable(includes = VenueServerException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public CryptoAmount withdrawalFee(Asset asset) {
    var network = networkOf(asset);
    var config = present(call(binance::capitalConfig))
      .filter(coin -> asset.name().equals(coin.coin()))
      .flatMap(coin -> present(coin.networkList()))
      .filter(candidate -> network.equals(candidate.network()) && candidate.withdrawFee() != null)
      .findFirst()
      .orElseThrow(() -> VenueUnavailableException.unexpectedAnswer(
        "Binance reports no withdrawal fee for %s on %s".formatted(asset, network)));
    return mapper.toWithdrawalFee(config, asset);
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
    var info = present(exchangeInfo == null ? null : exchangeInfo.symbols())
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
    return present(info.filters())
      .filter(filter -> type.equals(filter.filterType()))
      .findFirst()
      .orElse(null);
  }

  private TradeFee tradeFee(String symbol) {
    return present(call(() -> binance.tradeFee(symbol)))
      .filter(fee -> symbol.equals(fee.symbol()) && fee.takerCommission() != null)
      .findFirst()
      .orElseThrow(() -> VenueUnavailableException.unexpectedAnswer("Binance gave no trade fee for " + symbol));
  }

  // The elements of a list in an answer, without the list's nulls or the list's absence.
  private static <T> Stream<T> present(@Nullable List<@Nullable T> list) {
    return Optional.ofNullable(list).stream().flatMap(List::stream).filter(Objects::nonNull)
      .map(Objects::requireNonNull);
  }

  // A timeout or a refused connection reaches here as Feign's RetryableException with no status.
  // Feign also makes any error answer with a Retry-After header a RetryableException, whatever its
  // status, so the status decides first. A 4xx answers a request built from our configuration, so it
  // is a refusal (ADR-0019), except Binance's rate limit (429) and the ban that follows ignored 429s
  // (418), which say "try later" and count as unavailable.
  private static <T> @Nullable T call(Supplier<@Nullable T> request) {
    try {
      return request.get();
    } catch (FeignException e) {
      throw translate(e);
    }
  }

  private static RuntimeException translate(FeignException exception) {
    var status = exception.status();
    if (status == TOO_MANY_REQUESTS || status == RATE_LIMIT_BAN) {
      return VenueUnavailableException.limitedRate(VENUE, status, exception);
    }
    if (status >= 400 && status < 500) {
      return VenueRefusedException.refused(VENUE, status, exception);
    }
    if (status >= 500 || status <= 0) {
      return VenueServerException.noAnswer(VENUE, exception);
    }
    return VenueUnavailableException.unreadableAnswer(VENUE, exception);
  }
}
