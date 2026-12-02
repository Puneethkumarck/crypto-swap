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

// What every Binance adapter shares: how a failed call is translated (ADR-0019), how a list in an
// answer is read, which refusals provably did nothing, Binance's network codes and the markets that
// cover our pairs.
@Slf4j
final class BinanceCalls {

  static final String VENUE = "Binance";
  static final int BAD_REQUEST = 400;
  // Binance's INVALID_TIMESTAMP: the request is outside its receive window and was not executed.
  static final int INVALID_TIMESTAMP = -1021;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int RATE_LIMIT_BAN = 418;
  // A rate limit (429), a ban for exceeding one (418), and our credentials (401) or their
  // permissions (403) refused: answers given before anything is executed.
  private static final Set<Integer> NOT_TAKEN_STATUSES = Set.of(429, 418, 401, 403);

  // The six Binance markets that cover the 12 pairs.
  private static final List<Market> MARKETS = List.of(
    new Market(Asset.BTC, Asset.USDT), new Market(Asset.ETH, Asset.USDT), new Market(Asset.ETH, Asset.BTC),
    new Market(Asset.BTC, Asset.USDC), new Market(Asset.ETH, Asset.USDC), new Market(Asset.USDC, Asset.USDT));

  // A Binance market: the base Asset priced in the quote Asset.
  record Market(Asset base, Asset quote) {

    String symbol() {
      return base.name() + quote.name();
    }

    // Whether selling the pair's send Asset sells this market's base Asset.
    boolean sellsBase(Pair pair) {
      return pair.send() == base;
    }
  }

  private BinanceCalls() {
  }

  // The market that trades the pair's two Assets, in whichever direction Binance lists it.
  static Market marketOf(Pair pair) {
    return MARKETS.stream()
      .filter(market -> Set.of(market.base(), market.quote()).equals(Set.of(pair.send(), pair.receive())))
      .findFirst()
      .orElseThrow(() -> new IllegalArgumentException("No Binance market for " + pair));
  }

  // Binance's network codes, unverified until the vendor sandbox check (#47).
  static String networkOf(Asset asset) {
    return switch (asset.network()) {
      case BITCOIN -> "BTC";
      case ETHEREUM -> "ETH";
    };
  }

  // The elements of a list in an answer, without the list's nulls or the list's absence.
  static <T> Stream<T> present(@Nullable List<@Nullable T> list) {
    return Optional.ofNullable(list).stream().flatMap(List::stream).filter(Objects::nonNull)
      .map(Objects::requireNonNull);
  }

  // A timeout or a refused connection reaches here as Feign's RetryableException with no status.
  // Feign also makes any error answer with a Retry-After header a RetryableException, whatever its
  // status, so the status decides first. A 4xx answers a request built from our configuration, so it
  // is a refusal (ADR-0019), except Binance's rate limit (429) and the ban that follows ignored 429s
  // (418), which say "try later" and count as unavailable.
  static <T> @Nullable T call(Supplier<@Nullable T> request) {
    try {
      return request.get();
    } catch (FeignException e) {
      throw translate(e);
    }
  }

  // Only the listed refusals provably executed nothing: a rate limit, our credentials or permissions
  // refused, or a stale timestamp. Any other 4xx may carry an unknown execution status (Binance's
  // TIMEOUT -1007 and UNEXPECTED_RESP -1006), so it is not one. With no status, the request was sent
  // only when a connection was made: a refused connection or an unknown host sent nothing, a timeout
  // or a connection closed without an answer may have. The client sends a POST once and retries only
  // a connection it could not make (BinanceFeignConfiguration), so a ConnectException never follows
  // a write already sent. code is Binance's error code of a 400, or null.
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

  // Binance's error code in the body of a refusal, or null when the body has none.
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
