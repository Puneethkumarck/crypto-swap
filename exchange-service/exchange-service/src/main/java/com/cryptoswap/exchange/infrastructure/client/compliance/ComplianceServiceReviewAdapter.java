package com.cryptoswap.exchange.infrastructure.client.compliance;

import static com.cryptoswap.exchange.infrastructure.client.compliance.ComplianceServiceFailures.SERVICE;

import com.cryptoswap.compliance.api.model.ApiError;
import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.client.ComplianceServiceClient;
import com.cryptoswap.compliance.client.ComplianceServiceException;
import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exchange.ComplianceReviewRecorder;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.KycDocumentLink;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
class ComplianceServiceReviewAdapter implements ComplianceReviewRecorder {

  private static final int UNPROCESSABLE = 422;
  private static final String KEY_REUSED = "CSW-CMP-0008";

  private final ComplianceServiceClient complianceServiceClient;

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public void recordReviewDecision(UUID exchangeId, String idempotencyKey, ReviewOutcome outcome,
    UserDetails operator) {
    var answer = call(idempotencyKey, () -> complianceServiceClient.recordReviewDecision(exchangeId, idempotencyKey,
      new ReviewDecisionRequest(com.cryptoswap.compliance.api.model.ReviewOutcome.valueOf(outcome.name()),
        operator.name())));
    requireAnswerFor(exchangeId, answer == null ? null : answer.exchangeId());
    log.info("Review decision recorded in compliance-service exchangeId={} outcome={}", exchangeId, outcome);
  }

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public void recordCooldownDepositDecision(UUID exchangeId, String idempotencyKey,
    CooldownReviewAction.Kind outcome, String depositReference, UserDetails operator) {
    if (outcome != CooldownReviewAction.Kind.REFUND && outcome != CooldownReviewAction.Kind.KEEP) {
      throw new IllegalArgumentException("A cooldown deposit's review decision is a refund or a keep, got " + outcome);
    }
    var answer = call(idempotencyKey, () -> complianceServiceClient.recordReviewDecision(exchangeId, idempotencyKey,
      new ReviewDecisionRequest(com.cryptoswap.compliance.api.model.ReviewOutcome.valueOf(outcome.name()),
        operator.name(), depositReference)));
    requireAnswerFor(exchangeId, answer == null ? null : answer.exchangeId());
    log.info("Cooldown deposit review decision recorded in compliance-service exchangeId={} outcome={}", exchangeId,
      outcome);
  }

  @Override
  @Retryable(includes = DependencyUnavailableException.class, maxRetries = 2, delay = 200, multiplier = 2, maxDelay = 2000, jitter = 100)
  public KycDocumentLink linkKycDocument(UUID exchangeId, String idempotencyKey, String documentReference,
    UserDetails operator) {
    var answer = call(idempotencyKey, () -> complianceServiceClient.linkKycDocument(exchangeId, idempotencyKey,
      new KycDocumentLinkRequest(documentReference, operator.name())));
    requireAnswerFor(exchangeId, answer == null ? null : answer.exchangeId());
    if (answer.documentReference() == null || answer.operator() == null || answer.linkedAt() == null) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "a link without its reference, operator or time",
        null);
    }
    log.info("KYC document linked in compliance-service exchangeId={}", exchangeId);
    return new KycDocumentLink(exchangeId, answer.documentReference(), answer.operator(), answer.linkedAt());
  }

  private static <T> T call(String idempotencyKey, Supplier<T> call) {
    try {
      return call.get();
    } catch (ComplianceServiceException e) {
      if (e.httpStatus() == UNPROCESSABLE && e.error().map(ApiError::code).filter(KEY_REUSED::equals).isPresent()) {
        throw IdempotencyException.complianceKeyReused(idempotencyKey);
      }
      throw ComplianceServiceFailures.translate(e);
    }
  }

  private static void requireAnswerFor(UUID exchangeId, @Nullable UUID answered) {
    if (answered == null) {
      throw DependencyUnavailableException.unusableAnswer(SERVICE, "an answer without its Exchange", null);
    }
    if (!exchangeId.equals(answered)) {
      throw DependencyRefusedException.unusableAnswer(SERVICE, "the answer of another Exchange", null);
    }
  }
}
