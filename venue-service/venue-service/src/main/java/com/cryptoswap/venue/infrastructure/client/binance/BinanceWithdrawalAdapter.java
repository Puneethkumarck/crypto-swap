package com.cryptoswap.venue.infrastructure.client.binance;

import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.BAD_REQUEST;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.INVALID_TIMESTAMP;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.errorCodeOf;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.isNotTaken;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.networkOf;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.present;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.translate;

import com.cryptoswap.venue.domain.exceptions.SendNotTakenException;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import com.cryptoswap.venue.domain.withdrawal.VenueWithdrawals;
import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalSend;
import com.cryptoswap.venue.domain.withdrawal.model.core.VenueWithdrawalStatus;
import com.cryptoswap.venue.domain.withdrawal.model.core.WithdrawalOrder;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.WithdrawAnswer;
import com.cryptoswap.venue.infrastructure.client.binance.BinanceResponses.WithdrawalRecord;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

// Translates between the VenueWithdrawals port and Binance's wallet withdrawal API (ADR-0002,
// ADR-0021, ADR-0022). The withdrawOrderId is the one the domain gives. No call is retried here
// (Architecture standard, retries on writes; the consumer and the poll ask again). A send is:
// Accepted when Binance answers its withdrawal ID; Refused for a 400 whose code does not leave the
// outcome open; not taken (SendNotTakenException) for the refusals given before Binance acts (429,
// 418, 401, 403, and 400 with a stale timestamp) and a connection never made; otherwise unknown. The
// history is asked by withdrawOrderId in a window from a minute before the first attempt, under the
// 7 days Binance allows for such a query, so a withdrawal pending for weeks is still found. The error
// codes and statuses are from Binance's documentation, unverified until the vendor sandbox check
// (#47).
@Slf4j
@Component
@RequiredArgsConstructor
class BinanceWithdrawalAdapter implements VenueWithdrawals {

  static final String REFUSED = "Binance refused the withdrawal with %d and code %d";
  // Binance's UNEXPECTED_RESP and TIMEOUT: the request's execution status is unknown.
  private static final Set<Integer> OUTCOME_UNKNOWN = Set.of(-1006, -1007);
  // Clock differences between us and Binance: the window opens this long before the first attempt.
  static final Duration CLOCK_MARGIN = Duration.ofMinutes(1);
  // Binance takes a window under 7 days for a query by withdrawOrderId.
  static final Duration WINDOW = Duration.ofDays(6);

  private static final Set<Integer> PENDING = Set.of(0, 2, 4);
  private static final int COMPLETED = 6;
  private static final int CANCELLED = 1;
  private static final int REJECTED = 3;
  private static final int FAILURE = 5;

  private final BinanceClient binance;
  private final ObjectMapper objectMapper;
  private final Clock clock;

  @Override
  public VenueWithdrawalSend send(WithdrawalOrder order) {
    var asset = order.amount().asset();
    WithdrawAnswer answer;
    try {
      answer = binance.withdraw(asset.name(), networkOf(asset), order.address(),
        order.amount().value().toPlainString(), order.withdrawOrderId());
    } catch (FeignException e) {
      var status = e.status();
      var code = status == BAD_REQUEST ? errorCodeOf(e, objectMapper) : null;
      if (isNotTaken(e, code)) {
        log.warn("Binance did not take the withdrawal withdrawOrderId={} status={} code={}", order.withdrawOrderId(),
          status, code);
        throw SendNotTakenException.of(order.withdrawOrderId(), e);
      }
      if (code != null && !OUTCOME_UNKNOWN.contains(code)) {
        log.warn("Binance refused the withdrawal withdrawOrderId={} status={} code={}", order.withdrawOrderId(),
          status, code);
        return new VenueWithdrawalSend.Refused(REFUSED.formatted(status, code));
      }
      throw translate(e);
    }
    if (answer == null || answer.id() == null || answer.id().isBlank()) {
      throw VenueUnavailableException.unexpectedAnswer(
        "Binance gave no withdrawal ID for withdrawal " + order.withdrawOrderId());
    }
    return new VenueWithdrawalSend.Accepted(answer.id());
  }

  // More than one withdrawal under one withdrawOrderId cannot be told apart, so the answer is unclear
  // and nothing is sent.
  @Override
  public Optional<String> find(WithdrawalOrder order, Instant firstAttemptAt) {
    List<WithdrawalRecord> records;
    try {
      records = history(order, firstAttemptAt);
    } catch (FeignException e) {
      throw translate(e);
    }
    if (records.size() > 1) {
      throw VenueUnavailableException.unexpectedAnswer("Binance lists %d withdrawals under withdrawal %s"
        .formatted(records.size(), order.withdrawOrderId()));
    }
    if (records.isEmpty()) {
      return Optional.empty();
    }
    var id = records.getFirst().id();
    if (id == null || id.isBlank()) {
      throw VenueUnavailableException.unexpectedAnswer(
        "Binance lists withdrawal %s without its ID".formatted(order.withdrawOrderId()));
    }
    return Optional.of(id);
  }

  // A 400 to this one query, other than a stale timestamp, is a fault of this withdrawal's
  // parameters, so it counts against it rather than stopping the poll.
  @Override
  public VenueWithdrawalStatus status(WithdrawalOrder order, Instant firstAttemptAt) {
    List<WithdrawalRecord> records;
    try {
      records = history(order, firstAttemptAt);
    } catch (FeignException e) {
      var code = e.status() == BAD_REQUEST ? errorCodeOf(e, objectMapper) : null;
      if (e.status() == BAD_REQUEST && !Objects.equals(code, INVALID_TIMESTAMP)) {
        return new VenueWithdrawalStatus.Unusable(
          "Binance refused the history query with %d and code %s".formatted(e.status(), code));
      }
      throw translate(e);
    }
    if (records.isEmpty()) {
      return new VenueWithdrawalStatus.Pending();
    }
    if (records.size() > 1) {
      return new VenueWithdrawalStatus.Unusable("Binance lists %d withdrawals under withdrawal %s"
        .formatted(records.size(), order.withdrawOrderId()));
    }
    return statusOf(records.getFirst(), order);
  }

  private static VenueWithdrawalStatus statusOf(WithdrawalRecord record, WithdrawalOrder order) {
    var asset = order.amount().asset();
    if (!asset.name().equals(record.coin())) {
      return new VenueWithdrawalStatus.Unusable(
        "Binance lists withdrawal %s in %s, not %s".formatted(order.withdrawOrderId(), record.coin(), asset));
    }
    var status = record.status();
    if (status == null) {
      return new VenueWithdrawalStatus.Unusable("Binance lists withdrawal %s without a status"
        .formatted(order.withdrawOrderId()));
    }
    if (PENDING.contains(status)) {
      return new VenueWithdrawalStatus.Pending();
    }
    return switch (status) {
      case COMPLETED -> completed(record, order);
      case CANCELLED -> failed(status, "cancelled");
      case REJECTED -> failed(status, "rejected");
      case FAILURE -> failed(status, "failure");
      default -> new VenueWithdrawalStatus.Unusable(
        "Binance reports withdrawal %s with unknown status %d".formatted(order.withdrawOrderId(), status));
    };
  }

  private static VenueWithdrawalStatus completed(WithdrawalRecord record, WithdrawalOrder order) {
    var hash = record.txId();
    var fee = record.transactionFee();
    if (hash == null || hash.isBlank() || fee == null || fee.signum() < 0) {
      return new VenueWithdrawalStatus.Unusable("Binance reports withdrawal %s completed without its hash or fee"
        .formatted(order.withdrawOrderId()));
    }
    return new VenueWithdrawalStatus.Completed(hash, fee);
  }

  private static VenueWithdrawalStatus failed(int status, String name) {
    return new VenueWithdrawalStatus.Failed("Binance reported the withdrawal %s (status %d)".formatted(name, status));
  }

  // The withdrawals Binance lists under the order's withdrawOrderId, in the window anchored at the
  // first attempt: from a minute before it, until now, at most WINDOW after its start.
  private List<WithdrawalRecord> history(WithdrawalOrder order, Instant firstAttemptAt) {
    var start = firstAttemptAt.minus(CLOCK_MARGIN);
    var end = latest(start, earliest(clock.instant(), start.plus(WINDOW)));
    var asset = order.amount().asset();
    return present(binance.withdrawHistory(asset.name(), order.withdrawOrderId(), start.toEpochMilli(),
      end.toEpochMilli()))
      .filter(record -> order.withdrawOrderId().equals(record.withdrawOrderId()))
      .toList();
  }

  private static Instant earliest(Instant first, Instant second) {
    return first.isBefore(second) ? first : second;
  }

  private static Instant latest(Instant first, Instant second) {
    return first.isAfter(second) ? first : second;
  }
}
