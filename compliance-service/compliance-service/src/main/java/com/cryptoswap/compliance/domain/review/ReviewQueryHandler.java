package com.cryptoswap.compliance.domain.review;

import com.cryptoswap.compliance.domain.review.model.core.KycDocumentLink;
import com.cryptoswap.compliance.domain.review.model.core.ReviewDecision;
import lombok.RequiredArgsConstructor;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// Reads the review entries on record under an Exchange and idempotency key.
@Component
@RequiredArgsConstructor
public class ReviewQueryHandler {

  private final ReviewRecordRepository reviewRecordRepository;

  @Transactional(readOnly = true)
  public Optional<ReviewDecision> findDecision(UUID exchangeId, String idempotencyKey) {
    return reviewRecordRepository.findDecision(exchangeId, idempotencyKey);
  }

  @Transactional(readOnly = true)
  public Optional<KycDocumentLink> findKycDocument(UUID exchangeId, String idempotencyKey) {
    return reviewRecordRepository.findKycDocument(exchangeId, idempotencyKey);
  }
}
