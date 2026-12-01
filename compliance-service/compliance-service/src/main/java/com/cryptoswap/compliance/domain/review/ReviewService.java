package com.cryptoswap.compliance.domain.review;

import com.cryptoswap.compliance.domain.exceptions.DuplicateIdempotencyKeyException;
import com.cryptoswap.compliance.domain.exceptions.IdempotencyException;
import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.RecordedEntry;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.UUID;
import org.springframework.stereotype.Service;

// Records each review entry once per Exchange and idempotency key (ADR-0014). An entry on record for the same
// request is returned as it is, marked as on record rather than created; one for another request is refused. Not transactional: when a concurrent request
// wins the race on the unique key, its entry is read in a transaction of its own, after the failed one ended.
@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewService {

  private final ReviewQueryHandler queryHandler;
  private final ReviewCommandHandler commandHandler;

  public RecordedEntry<ReviewDecision> recordDecision(UUID exchangeId, String idempotencyKey, ReviewOutcome outcome,
    String operator) {
    var recorded = queryHandler.findDecision(exchangeId, idempotencyKey);
    if (recorded.isPresent()) {
      return sameDecision(recorded.get(), outcome, operator);
    }
    try {
      var decision = commandHandler.recordDecision(exchangeId, idempotencyKey, outcome, operator);
      log.info("Review decision {} of Exchange {} recorded under key {} by {}", outcome, exchangeId, idempotencyKey,
        operator);
      return RecordedEntry.newlyRecorded(decision);
    } catch (DuplicateIdempotencyKeyException e) {
      var winner = queryHandler.findDecision(exchangeId, idempotencyKey).orElseThrow(() -> e);
      return sameDecision(winner, outcome, operator);
    }
  }

  public RecordedEntry<KycDocumentLink> linkKycDocument(UUID exchangeId, String idempotencyKey,
    String documentReference,
    String operator) {
    var recorded = queryHandler.findKycDocument(exchangeId, idempotencyKey);
    if (recorded.isPresent()) {
      return sameLink(recorded.get(), documentReference, operator);
    }
    try {
      var link = commandHandler.linkKycDocument(exchangeId, idempotencyKey, documentReference, operator);
      log.info("KYC document of Exchange {} linked under key {} by {}", exchangeId, idempotencyKey, operator);
      return RecordedEntry.newlyRecorded(link);
    } catch (DuplicateIdempotencyKeyException e) {
      var winner = queryHandler.findKycDocument(exchangeId, idempotencyKey).orElseThrow(() -> e);
      return sameLink(winner, documentReference, operator);
    }
  }

  private static RecordedEntry<ReviewDecision> sameDecision(ReviewDecision recorded, ReviewOutcome outcome,
    String operator) {
    if (!recorded.isSameDecision(outcome, operator)) {
      throw IdempotencyException.keyUsedForAnotherReviewDecision(recorded.exchangeId(), recorded.idempotencyKey());
    }
    log.info("Review decision of Exchange {} under key {} already on record", recorded.exchangeId(),
      recorded.idempotencyKey());
    return RecordedEntry.onRecord(recorded);
  }

  private static RecordedEntry<KycDocumentLink> sameLink(KycDocumentLink recorded, String documentReference,
    String operator) {
    if (!recorded.isSameLink(documentReference, operator)) {
      throw IdempotencyException.keyUsedForAnotherKycDocument(recorded.exchangeId(), recorded.idempotencyKey());
    }
    log.info("KYC document link of Exchange {} under key {} already on record", recorded.exchangeId(),
      recorded.idempotencyKey());
    return RecordedEntry.onRecord(recorded);
  }
}
