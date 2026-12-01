package com.cryptoswap.venue.infrastructure.client.binance;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.VenueRefusedException;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import feign.FeignException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

// What every Binance adapter shares: how a failed call is translated (ADR-0019), how a list in an
// answer is read, and Binance's network codes.
final class BinanceCalls {

  static final String VENUE = "Binance";
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int RATE_LIMIT_BAN = 418;

  private BinanceCalls() {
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
