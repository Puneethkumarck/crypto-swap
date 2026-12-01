package com.cryptoswap.venue.infrastructure.client.binance;

import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.call;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.networkOf;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.present;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.depositwatch.VenueDeposits;
import com.cryptoswap.venue.domain.depositwatch.model.core.VenueDeposit;
import com.cryptoswap.venue.domain.exceptions.VenueServerException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.funding.FundingAddressProvider;
import com.cryptoswap.venue.domain.funding.model.core.FundingAddress;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.DepositRecord;
import lombok.RequiredArgsConstructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

// Translates between the funding-address and deposit ports and Binance's wallet API (ADR-0002).
// Both calls are reads, so a server error or a timeout is tried up to three times in all. The status
// codes and network names are from Binance's documentation, unverified until the vendor sandbox check
// (#47).
@Component
@RequiredArgsConstructor
class BinanceWalletAdapter implements FundingAddressProvider, VenueDeposits {

  // Binance's deposit statuses that mean the deposit is on our account: 1 success, 6 credited but
  // not yet withdrawable.
  private static final Set<Integer> CREDITED = Set.of(1, 6);
  // The history is asked from a week before the watch was requested, so a request consumed late
  // still finds a deposit the Venue recorded before it, for less than the 90 days Binance allows in
  // one request.
  private static final Duration BEFORE_REQUEST = Duration.ofDays(7);
  private static final Duration MAX_WINDOW = Duration.ofDays(89);

  private final BinanceClient binance;
  private final Clock clock;

  // An address Binance gives with a tag (memo) needs it on every transfer; none of our Assets uses
  // one, so such an address could not receive a sweep.
  @Override
  @Retryable(includes = VenueServerException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public FundingAddress fundingAddress(Asset asset) {
    var network = networkOf(asset);
    var answer = call(() -> binance.depositAddress(asset.name(), network));
    if (answer == null || answer.address() == null || answer.address().isBlank()) {
      throw VenueUnavailableException.unexpectedAnswer(
        "Binance gave no deposit address for %s on %s".formatted(asset, network));
    }
    if (!asset.name().equals(answer.coin())) {
      throw VenueUnavailableException.unexpectedAnswer(
        "Binance gave a deposit address for %s, asked for %s".formatted(answer.coin(), asset));
    }
    if (answer.tag() != null && !answer.tag().isBlank()) {
      throw VenueUnavailableException.unexpectedAnswer(
        "Binance gave a deposit address for %s on %s that needs a tag".formatted(asset, network));
    }
    return new FundingAddress(asset, answer.address());
  }

  // Pending until Binance lists the transaction for the Asset's coin and network and every such
  // entry is credited; the credited amount is their sum. Hashes are compared ignoring case. A
  // credited entry with no amount is unusable for this deposit only.
  @Override
  @Retryable(includes = VenueServerException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public VenueDeposit deposit(Asset asset, String transactionHash, Instant requestedAt) {
    var network = networkOf(asset);
    var start = requestedAt.minus(BEFORE_REQUEST);
    var end = earliest(clock.instant(), start.plus(MAX_WINDOW));
    var entries = present(call(() -> binance.depositHistory(asset.name(), transactionHash, start.toEpochMilli(),
      end.toEpochMilli())))
      .filter(entry -> transactionHash.toLowerCase(Locale.ROOT).equals(lowerCase(entry.txId())))
      .filter(entry -> asset.name().equals(entry.coin()) && network.equals(entry.network()))
      .toList();
    if (entries.isEmpty() || !entries.stream().allMatch(BinanceWalletAdapter::isCredited)) {
      return new VenueDeposit.Pending();
    }
    if (entries.stream().anyMatch(entry -> entry.amount() == null)) {
      return new VenueDeposit.Unusable("Binance lists a credited deposit of %s with no amount".formatted(asset));
    }
    var amount = entries.stream().map(DepositRecord::amount).map(Objects::requireNonNull)
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new VenueDeposit.Credited(amount);
  }

  private static boolean isCredited(DepositRecord entry) {
    return entry.status() != null && CREDITED.contains(entry.status());
  }

  private static String lowerCase(@Nullable String value) {
    return value == null ? "" : value.toLowerCase(Locale.ROOT);
  }

  private static Instant earliest(Instant first, Instant second) {
    return first.isBefore(second) ? first : second;
  }
}
