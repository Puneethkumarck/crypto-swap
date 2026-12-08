package com.cryptoswap.venue.infrastructure.client.binance;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

@Slf4j
final class BinanceCalls {

  static final String VENUE = "Binance";
  static final int BAD_REQUEST = 400;
  static final int INVALID_TIMESTAMP = -1021;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int RATE_LIMIT_BAN = 418;
  private static final Set<Integer> NOT_TAKEN_STATUSES = Set.of(429, 418, 401, 403);

  private static final List<Market> MARKETS = List.of(
    new Market(Asset.BTC, Asset.USDT), new Market(Asset.ETH, Asset.USDT), new Market(Asset.ETH, Asset.BTC),
    new Market(Asset.BTC, Asset.USDC), new Market(Asset.ETH, Asset.USDC), new Market(Asset.USDC, Asset.USDT));

  record Market(Asset base, Asset quote) {

    String symbol() {
      return base.name() + quote.name();
    }

    boolean sellsBase(Pair pair) {
      return pair.send() == base;
    }
  }

  private BinanceCalls() {
  }

  static Market marketOf(Pair pair) {
    return MARKETS.stream()
      .filter(market -> Set.of(market.base(), market.quote()).equals(Set.of(pair.send(), pair.receive())))
      .findFirst()
      .orElseThrow(() -> new IllegalArgumentException("No Binance market for " + pair));
  }

  static String networkOf(Asset asset) {
    return switch (asset.network()) {
      case BITCOIN -> "BTC";
      case ETHEREUM -> "ETH";
    };
  }

  static <T> Stream<T> present(@Nullable List<@Nullable T> list) {
    return Optional.ofNullable(list).stream().flatMap(List::stream).filter(Objects::nonNull)
      .map(Objects::requireNonNull);
  }

  static <T> @Nullable T call(Supplier<@Nullable T> request) {
    try {
      return request.get();
    } catch (FeignException e) {
      throw translate(e);
    }
  }

  static boolean isNotTaken(FeignException e, @Nullable Integer code) {
    var status = e.status();
    if (NOT_TAKEN_STATUSES.contains(status)) {
      return true;
    }
    if (status == BAD_REQUEST) {
      return Objects.equals(code, INVALID_TIMESTAMP);
    }
    return status <= 0 && (e.getCause() instanceof ConnectException || e.getCause() instanceof UnknownHostException
      || e.getCause() instanceof NoRouteToHostException);
  }

  static @Nullable Integer errorCodeOf(FeignException e, ObjectMapper objectMapper) {
    try {
      return objectMapper.readValue(e.contentUTF8(), BinanceResponses.ErrorAnswer.class).code();
    } catch (JacksonException unreadable) {
      log.debug("Binance refusal has no readable error code status={}", e.status(), unreadable);
      return null;
    }
  }

  static RuntimeException translate(FeignException exception) {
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
