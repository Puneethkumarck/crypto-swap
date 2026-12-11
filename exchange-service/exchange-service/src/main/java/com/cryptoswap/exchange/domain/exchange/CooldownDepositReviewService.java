package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.ReportTimeInFutureException;
import com.cryptoswap.exchange.domain.exceptions.RescreenNotOfferedException;
import com.cryptoswap.exchange.domain.exchange.model.compliance.ScreeningResult;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class CooldownDepositReviewService {

  private static final String SERVICE = "compliance-service";

  private final ExchangeRepository exchanges;
  private final ComplianceRecordProvider complianceRecords;
  private final ComplianceReviewRecorder complianceReviews;
  private final ExchangeOperatorCommandHandler commandHandler;
  private final Clock clock;

  public Exchange decide(UUID exchangeId, String transferId, String idempotencyKey, CooldownReviewAction.Kind outcome,
    String reason, UserDetails operator) {
    if (outcome != CooldownReviewAction.Kind.REFUND && outcome != CooldownReviewAction.Kind.KEEP) {
      throw new IllegalArgumentException("A review decision is a refund or a keep, got " + outcome);
    }
    var exchange = find(exchangeId);
    var record = cooldownDeposit(exchange, transferId);
    var asked = action(outcome, idempotencyKey, reason, operator, null, false, null);
    if (record.isReplayOf(asked)) {
      log.info("Cooldown deposit review decision replayed exchangeId={} depositId={} outcome={}", exchangeId,
        record.publicId(), outcome);
      return exchange;
    }
    requireUnusedKey(exchange, idempotencyKey);
    record.requireReviewable(outcome);
    var reference = latestReference(record);
    var rescreen = outcome == CooldownReviewAction.Kind.REFUND && heldForAnUnavailableVendor(exchangeId, reference);
    complianceReviews.recordCooldownDepositDecision(exchangeId, idempotencyKey, outcome, reference, operator);
    return commandHandler.reviewCooldownDeposit(exchangeId, transferId,
      action(outcome, idempotencyKey, reason, operator, reference, rescreen, null), operator);
  }

  public Exchange rescreen(UUID exchangeId, String transferId, String idempotencyKey, String reason,
    UserDetails operator) {
    var exchange = find(exchangeId);
    var record = cooldownDeposit(exchange, transferId);
    var asked = action(CooldownReviewAction.Kind.RESCREEN, idempotencyKey, reason, operator, null, false, null);
    if (record.isReplayOf(asked)) {
      log.info("Cooldown deposit re-screen replayed exchangeId={} depositId={}", exchangeId, record.publicId());
      return exchange;
    }
    requireUnusedKey(exchange, idempotencyKey);
    record.requireReviewable(CooldownReviewAction.Kind.RESCREEN);
    var reference = latestReference(record);
    if (!heldForAnUnavailableVendor(exchangeId, reference)) {
      log.warn("Re-screen refused, the vendor answered the screening exchangeId={} depositId={}", exchangeId,
        record.publicId());
      throw RescreenNotOfferedException.of(record);
    }
    return commandHandler.reviewCooldownDeposit(exchangeId, transferId,
      action(CooldownReviewAction.Kind.RESCREEN, idempotencyKey, reason, operator, reference, true, null), operator);
  }

  public Exchange recordReport(UUID exchangeId, String transferId, String idempotencyKey, Instant madeAt,
    String reason, UserDetails operator) {
    var exchange = find(exchangeId);
    var record = cooldownDeposit(exchange, transferId);
    if (madeAt.isAfter(clock.instant())) {
      log.warn("Report time refused, it is in the future exchangeId={} transferId={}", exchangeId, transferId);
      throw ReportTimeInFutureException.of(madeAt);
    }
    var action = action(CooldownReviewAction.Kind.REPORT, idempotencyKey, reason, operator, null, false,
      madeAt.truncatedTo(ChronoUnit.MICROS));
    if (record.isReplayOf(action)) {
      log.info("Cooldown deposit report replayed exchangeId={} depositId={}", exchangeId, record.publicId());
      return exchange;
    }
    requireUnusedKey(exchange, idempotencyKey);
    record.requireReviewable(CooldownReviewAction.Kind.REPORT);
    return commandHandler.reviewCooldownDeposit(exchangeId, transferId, action, operator);
  }

  private static void requireUnusedKey(Exchange exchange, String idempotencyKey) {
    if (exchange.usesExtraDepositKey(idempotencyKey)) {
      throw IdempotencyException.extraDepositKeyReused(idempotencyKey);
    }
  }

  private Exchange find(UUID exchangeId) {
    return exchanges.findByPublicId(exchangeId).orElseThrow(() -> ExchangeNotFoundException.of(exchangeId));
  }

  private static ExtraDeposit cooldownDeposit(Exchange exchange, String transferId) {
    return exchange.cooldownDepositOf(transferId)
      .orElseThrow(() -> ExtraDepositNotFoundException.ofTransfer(exchange.publicId(), transferId));
  }

  private static String latestReference(ExtraDeposit record) {
    return record.heldScreeningReference().orElseThrow(() -> new IllegalStateException(
      "Cooldown deposit %s is held without a screening".formatted(record.publicId())));
  }

  private boolean heldForAnUnavailableVendor(UUID exchangeId, String reference) {
    var screening = complianceRecords.complianceRecordOf(exchangeId).depositScreening(reference)
      .orElseThrow(() -> DependencyUnavailableException.unusableAnswer(SERVICE,
        "a record without the screening of a held deposit", null));
    return screening.result() == ScreeningResult.UNAVAILABLE;
  }

  private CooldownReviewAction action(CooldownReviewAction.Kind kind, String idempotencyKey, String reason,
    UserDetails operator, @Nullable String reference, boolean rescreen, @Nullable Instant madeAt) {
    return new CooldownReviewAction(kind, idempotencyKey, reason, operator.name(), reference, rescreen, madeAt,
      clock.instant().truncatedTo(ChronoUnit.MICROS));
  }
}
