package com.cryptoswap.venue.infrastructure.binance;

import com.cryptoswap.venue.application.config.BinanceProperties;
import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.quote.Pair;
import com.cryptoswap.venue.domain.quote.Venue;
import com.cryptoswap.venue.domain.quote.VenueMarket;
import com.cryptoswap.venue.domain.quote.VenueUnavailableException;
import com.cryptoswap.venue.infrastructure.binance.BinanceResponses.CoinConfig;
import com.cryptoswap.venue.infrastructure.binance.BinanceResponses.ExchangeInfo;
import com.cryptoswap.venue.infrastructure.binance.BinanceResponses.Filter;
import com.cryptoswap.venue.infrastructure.binance.BinanceResponses.SymbolInfo;
import com.cryptoswap.venue.infrastructure.binance.BinanceResponses.TickerPrice;
import com.cryptoswap.venue.infrastructure.binance.BinanceResponses.TradeFee;
import lombok.extern.slf4j.Slf4j;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// Translates between the Venue port and Binance's spot and wallet APIs; what the answers mean for
// a quote is the domain's.
@Slf4j
@Component
class BinanceVenueAdapter implements Venue {

  private static final String TICKER_PRICE = "/api/v3/ticker/price";
  private static final String EXCHANGE_INFO = "/api/v3/exchangeInfo";
  private static final String TRADE_FEE = "/sapi/v1/asset/tradeFee";
  private static final String CAPITAL_CONFIG = "/sapi/v1/capital/config/getall";
  private static final String API_KEY_HEADER = "X-MBX-APIKEY";
  private static final String TRADING = "TRADING";

  // The six Binance markets that cover the 12 pairs, base Asset first.
  private static final List<List<Asset>> MARKETS = List.of(
    List.of(Asset.BTC, Asset.USDT), List.of(Asset.ETH, Asset.USDT), List.of(Asset.ETH, Asset.BTC),
    List.of(Asset.BTC, Asset.USDC), List.of(Asset.ETH, Asset.USDC), List.of(Asset.USDC, Asset.USDT));

  private final RestClient restClient;
  private final BinanceRequestSigner signer;
  private final String apiKey;

  BinanceVenueAdapter(BinanceProperties properties, Clock clock) {
    // HTTP/1.1: the JDK client's cleartext HTTP/2 upgrade is reset by some servers, WireMock among them.
    var httpClient = HttpClient.newBuilder()
      .version(HttpClient.Version.HTTP_1_1)
      .connectTimeout(properties.connectTimeout())
      .build();
    var requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(properties.readTimeout());
    this.restClient = RestClient.builder()
      .baseUrl(properties.baseUrl())
      .requestFactory(requestFactory)
      .build();
    this.signer = new BinanceRequestSigner(properties.secretKey(), clock);
    this.apiKey = properties.apiKey();
  }

  @Override
  public VenueMarket market(Pair pair) {
    var assets = MARKETS.stream()
      .filter(market -> market.contains(pair.send()) && market.contains(pair.receive()))
      .findFirst()
      .orElseThrow(() -> new IllegalArgumentException("No Binance market for " + pair));
    var base = assets.getFirst();
    var quote = assets.getLast();
    var symbol = base.name() + quote.name();

    var price = call(() -> restClient.get().uri(TICKER_PRICE + "?symbol=" + symbol).retrieve()
      .body(TickerPrice.class));
    var lastPrice = Optional.ofNullable(price).map(TickerPrice::price)
      .orElseThrow(() -> unavailable("Binance gave no price for " + symbol));
    var info = symbolInfo(symbol, base, quote);
    var lotSize = filter(info, "LOT_SIZE");
    var notional = filter(info, "NOTIONAL");
    if (lotSize == null || notional == null || lotSize.minQty() == null || lotSize.maxQty() == null
      || notional.minNotional() == null || notional.maxNotional() == null) {
      throw unavailable("Binance gave no LOT_SIZE and NOTIONAL limits for " + symbol);
    }
    return new VenueMarket(base, quote, TRADING.equals(info.status()), lastPrice, lotSize.minQty(),
      lotSize.maxQty(), notional.minNotional(), notional.maxNotional(), takerFeeRate(symbol));
  }

  @Override
  public BigDecimal withdrawalFee(Asset asset) {
    var network = networkOf(asset);
    var coins = call(() -> signed(CAPITAL_CONFIG, "").body(new ParameterizedTypeReference<List<CoinConfig>>() {
    }));
    return Optional.ofNullable(coins).orElse(List.of()).stream()
      .filter(coin -> asset.name().equals(coin.coin()))
      .flatMap(coin -> Optional.ofNullable(coin.networkList()).orElse(List.of()).stream())
      .filter(config -> network.equals(config.network()))
      .map(BinanceResponses.NetworkConfig::withdrawFee)
      .filter(Objects::nonNull)
      .findFirst()
      .orElseThrow(() -> unavailable("Binance reports no withdrawal fee for %s on %s".formatted(asset, network)));
  }

  // Binance's network codes, unverified until the vendor sandbox check (#47).
  private static String networkOf(Asset asset) {
    return switch (asset.network()) {
      case BITCOIN -> "BTC";
      case ETHEREUM -> "ETH";
    };
  }

  private SymbolInfo symbolInfo(String symbol, Asset base, Asset quote) {
    var exchangeInfo = call(() -> restClient.get().uri(EXCHANGE_INFO + "?symbol=" + symbol).retrieve()
      .body(ExchangeInfo.class));
    var info = Optional.ofNullable(exchangeInfo).map(ExchangeInfo::symbols).orElse(List.of()).stream()
      .filter(candidate -> symbol.equals(candidate.symbol()))
      .findFirst()
      .orElseThrow(() -> unavailable("Binance gave no exchange information for " + symbol));
    if (!base.name().equals(info.baseAsset()) || !quote.name().equals(info.quoteAsset())) {
      throw unavailable("Binance lists %s as %s/%s, expected %s/%s".formatted(symbol, info.baseAsset(),
        info.quoteAsset(), base, quote));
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
    var fees = call(() -> signed(TRADE_FEE, "symbol=" + symbol).body(new ParameterizedTypeReference<List<TradeFee>>() {
    }));
    return Optional.ofNullable(fees).orElse(List.of()).stream()
      .filter(fee -> symbol.equals(fee.symbol()))
      .map(TradeFee::takerCommission)
      .filter(Objects::nonNull)
      .findFirst()
      .orElseThrow(() -> unavailable("Binance gave no trade fee for " + symbol));
  }

  private RestClient.ResponseSpec signed(String path, String parameters) {
    return restClient.get()
      .uri(path + "?" + signer.signedQuery(parameters))
      .header(API_KEY_HEADER, apiKey)
      .retrieve();
  }

  private static <T> @Nullable T call(Supplier<@Nullable T> request) {
    try {
      return request.get();
    } catch (RestClientException e) {
      log.warn("Binance did not answer: {}", e.getMessage());
      throw new VenueUnavailableException("Binance did not answer: " + e.getMessage(), e);
    }
  }

  private static VenueUnavailableException unavailable(String message) {
    log.warn(message);
    return new VenueUnavailableException(message);
  }
}
