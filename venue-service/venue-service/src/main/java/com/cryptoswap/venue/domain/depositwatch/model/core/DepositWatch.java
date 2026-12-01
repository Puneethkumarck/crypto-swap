package com.cryptoswap.venue.domain.depositwatch.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.depositwatch.model.events.DepositCredited;
import com.cryptoswap.venue.domain.depositwatch.model.events.WatchDeposit;
import com.cryptoswap.venue.domain.exceptions.DepositWatchTransitionException;
import com.cryptoswap.venue.domain.exceptions.UnusableCreditException;
import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One swept deposit that exchange-service asked about, until the Venue credits it (ADR-0002). The
// idempotent reference names the request that opened it.
@Builder(toBuilder = true, access = PACKAGE)
public record DepositWatch(
  UUID id,
  UUID exchangeId,
  String idempotencyReference,
  Asset asset,
  String transactionHash,
  DepositWatchStatus status,
  Instant requestedAt,
  @Nullable CryptoAmount creditedAmount,
  @Nullable Instant creditedAt,
  int failedChecks,
  @Nullable Long version) {

  public static DepositWatch open(WatchDeposit request, Clock clock) {
    return new DepositWatch(UuidCreator.getTimeOrderedEpoch(), request.exchangeId(), request.idempotencyReference(),
      request.asset(), request.transactionHash(), DepositWatchStatus.WATCHING, clock.instant(), null, null, 0, null);
  }

  // Whether the request asks about the same deposit for the same Exchange. Transaction hashes are
  // hexadecimal, so letter case does not tell two apart.
  public boolean watches(WatchDeposit request) {
    return exchangeId.equals(request.exchangeId()) && asset == request.asset()
      && transactionHash.equalsIgnoreCase(request.transactionHash());
  }

  public boolean isWatching() {
    return status == DepositWatchStatus.WATCHING;
  }

  // Closes the watch with the amount the Venue reports, which must be a positive amount of the
  // watch's Asset; any other figure throws UnusableCreditException.
  public DepositWatch credit(BigDecimal reported, Clock clock) {
    refuseUnlessWatching();
    if (reported.signum() <= 0 || reported.stripTrailingZeros().scale() > asset.decimals()) {
      throw UnusableCreditException.of(id, reported, asset);
    }
    return toBuilder().status(DepositWatchStatus.CREDITED).creditedAmount(new CryptoAmount(reported, asset))
      .creditedAt(clock.instant()).build();
  }

  // Counts a failure specific to this watch; the watch fails at the limit.
  public DepositWatch recordFailedCheck(int maxFailedChecks) {
    refuseUnlessWatching();
    var failed = failedChecks + 1;
    var next = failed >= maxFailedChecks ? DepositWatchStatus.FAILED : DepositWatchStatus.WATCHING;
    return toBuilder().failedChecks(failed).status(next).build();
  }

  public DepositCredited credited() {
    if (status != DepositWatchStatus.CREDITED) {
      throw new IllegalStateException("Deposit watch %s is %s, not CREDITED".formatted(id, status));
    }
    return new DepositCredited(exchangeId, idempotencyReference, asset, transactionHash,
      Objects.requireNonNull(creditedAmount, "a credited watch has its amount"),
      Objects.requireNonNull(creditedAt, "a credited watch has its time"));
  }

  private void refuseUnlessWatching() {
    if (!isWatching()) {
      throw DepositWatchTransitionException.notWatching(id, status);
    }
  }
}
