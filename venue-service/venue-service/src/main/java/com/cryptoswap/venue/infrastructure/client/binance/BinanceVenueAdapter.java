package com.cryptoswap.venue.infrastructure.client.binance;

import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.call;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.marketOf;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.networkOf;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.present;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.quote.VenueTermsProvider;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import com.cryptoswap.venue.domain.quote.model.core.VenueMarket;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.Filter;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.SymbolInfo;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.TradeFee;
import com.cryptoswap.venue.infrastructure.client.binance.mapper.BinanceMarketMapper;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

// Translates between the VenueTermsProvider port and Binance's spot and wallet APIs; what the
// answers mean for a quote is the domain's. Every call is a read, so a server error or a timeout is
// tried up to three times in all.
@Component
@RequiredArgsConstructor
class BinanceVenueAdapter implements VenueTermsProvider {

  private final BinanceClient binance;
  private final BinanceMarketMapper mapper;

  @Override
  @Retryable(includes = VenueServerException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public VenueMarket market(Pair pair) {
    var market = marketOf(pair);
    var base = market.base();
    var quote = market.quote();
    var symbol = market.symbol();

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
}
