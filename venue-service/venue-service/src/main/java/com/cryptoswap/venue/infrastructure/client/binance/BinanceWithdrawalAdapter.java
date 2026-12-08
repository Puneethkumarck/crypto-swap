package com.cryptoswap.venue.infrastructure.client.binance;

import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.BAD_REQUEST;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.errorCodeOf;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.isNotTaken;
import static com.cryptoswap.venue.infrastructure.client.binance.BinanceCalls.networkOf;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
class BinanceWithdrawalAdapter implements VenueWithdrawals {

  static final String REFUSED = "Binance refused the withdrawal with %d and code %d";
  static final String NO_READABLE_HISTORY = "Binance gave no readable history for withdrawal %s";
  private static final Set<Integer> WITHDRAWAL_REFUSALS = Set.of(-1100, -1102, -1111, -1130, -4007, -4008, -4018,
    -4019, -4021, -4022, -4023, -4024, -4025, -4026, -4028, -4033, -4034, -4035, -4036, -4060, -4106);
  private static final Set<Integer> NOT_TAKEN_CODES = Set.of(-1003, -1022, -4005, -4015, -4041);
  private static final Set<Integer> QUERY_PARAMETER_FAULTS = Set.of(-1100, -1102, -1105, -1127, -1128, -1130,
    -4047);
  static final Duration CLOCK_MARGIN = Duration.ofMinutes(1);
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
      if (isNotTaken(e, code) || (code != null && NOT_TAKEN_CODES.contains(code))) {
        log.warn("Binance did not take the withdrawal withdrawOrderId={} status={} code={}", order.withdrawOrderId(),
          status, code);
        throw SendNotTakenException.of(order.withdrawOrderId(), e);
      }
      if (code != null && WITHDRAWAL_REFUSALS.contains(code)) {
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

  @Override
  public Optional<String> find(WithdrawalOrder order, Instant firstAttemptAt) {
    Optional<List<WithdrawalRecord>> answer;
    try {
      answer = history(order, firstAttemptAt);
    } catch (FeignException e) {
      throw translate(e);
    }
    var records = answer.orElseThrow(() -> VenueUnavailableException.unexpectedAnswer(
      NO_READABLE_HISTORY.formatted(order.withdrawOrderId())));
    if (namesAnother(records, order)) {
      throw VenueUnavailableException.unexpectedAnswer(
        "Binance answered a query for withdrawal %s with another withdrawal".formatted(order.withdrawOrderId()));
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

  @Override
  public VenueWithdrawalStatus status(WithdrawalOrder order, Instant firstAttemptAt) {
    Optional<List<WithdrawalRecord>> answer;
    try {
      answer = history(order, firstAttemptAt);
    } catch (FeignException e) {
      var code = e.status() == BAD_REQUEST ? errorCodeOf(e, objectMapper) : null;
      if (code != null && QUERY_PARAMETER_FAULTS.contains(code)) {
        return new VenueWithdrawalStatus.Unusable(
          "Binance refused the history query with %d and code %d".formatted(e.status(), code));
      }
      throw translate(e);
    }
    var records = answer.orElseThrow(() -> VenueUnavailableException.unexpectedAnswer(
      NO_READABLE_HISTORY.formatted(order.withdrawOrderId())));
    if (namesAnother(records, order)) {
      return new VenueWithdrawalStatus.Unusable(
        "Binance answered a query for withdrawal %s with another withdrawal".formatted(order.withdrawOrderId()));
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
    if (absent(record.status())) {
      return new VenueWithdrawalStatus.Unusable("Binance lists withdrawal %s without a status"
        .formatted(order.withdrawOrderId()));
    }
    var read = statusOf(record.status());
    if (read.isEmpty()) {
      return new VenueWithdrawalStatus.Unusable("Binance lists withdrawal %s with a status that cannot be read"
        .formatted(order.withdrawOrderId()));
    }
    int status = read.get();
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
    var fee = feeOf(record.transactionFee()).orElse(null);
    if (hash == null || hash.isBlank() || fee == null || fee.signum() < 0) {
      return new VenueWithdrawalStatus.Unusable("Binance reports withdrawal %s completed without its hash or fee"
        .formatted(order.withdrawOrderId()));
    }
    return new VenueWithdrawalStatus.Completed(hash, fee);
  }

  private static boolean absent(@Nullable JsonNode field) {
    return field == null || field.isNull() || field.isMissingNode();
  }

  private static Optional<Integer> statusOf(@Nullable JsonNode status) {
    if (status == null || !status.isIntegralNumber() || !status.canConvertToInt()) {
      return Optional.empty();
    }
    return Optional.of(status.intValue());
  }

  private static Optional<BigDecimal> feeOf(@Nullable JsonNode fee) {
    if (fee == null || !(fee.isNumber() || fee.isString())) {
      return Optional.empty();
    }
    try {
      return Optional.of(fee.isNumber() ? fee.decimalValue() : new BigDecimal(fee.stringValue()));
    } catch (NumberFormatException unreadable) {
      return Optional.empty();
    }
  }

  private static VenueWithdrawalStatus failed(int status, String name) {
    return new VenueWithdrawalStatus.Failed("Binance reported the withdrawal %s (status %d)".formatted(name, status));
  }

  private Optional<List<WithdrawalRecord>> history(WithdrawalOrder order, Instant firstAttemptAt) {
    var start = firstAttemptAt.minus(CLOCK_MARGIN);
    var end = latest(start, earliest(clock.instant(), start.plus(WINDOW)));
    var asset = order.amount().asset();
    return listed(binance.withdrawHistory(asset.name(), order.withdrawOrderId(), start.toEpochMilli(),
      end.toEpochMilli()));
  }

  private static Optional<List<WithdrawalRecord>> listed(@Nullable List<@Nullable WithdrawalRecord> answer) {
    if (answer == null || answer.stream().anyMatch(Objects::isNull)) {
      return Optional.empty();
    }
    return Optional.of(answer.stream().map(Objects::requireNonNull).toList());
  }

  private static boolean namesAnother(List<WithdrawalRecord> records, WithdrawalOrder order) {
    return records.stream().anyMatch(record -> !order.withdrawOrderId().equals(record.withdrawOrderId()));
  }

  private static Instant earliest(Instant first, Instant second) {
    return first.isBefore(second) ? first : second;
  }

  private static Instant latest(Instant first, Instant second) {
    return first.isAfter(second) ? first : second;
  }
}
