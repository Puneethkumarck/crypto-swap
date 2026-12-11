package com.cryptoswap.compliance.domain.review;

import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import com.cryptoswap.compliance.domain.review.model.core.ReviewOutcome;
import lombok.RequiredArgsConstructor;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ReviewCommandHandler {

  private final ReviewRecordRepository reviewRecordRepository;
  private final Clock clock;

  @Transactional
  public ReviewDecision recordDecision(UUID exchangeId, String idempotencyKey, ReviewOutcome outcome,
    @Nullable String depositReference, String operator) {
    return reviewRecordRepository.saveDecision(ReviewDecision.createNew(exchangeId, idempotencyKey, outcome,
      depositReference, operator, now()));
  }

  @Transactional
  public KycDocumentLink linkKycDocument(UUID exchangeId, String idempotencyKey, String documentReference,
    String operator) {
    return reviewRecordRepository.saveKycDocument(KycDocumentLink.createNew(exchangeId, idempotencyKey,
      documentReference, operator, now()));
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
