package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import java.util.UUID;

public interface ComplianceReviewRecorder {

  void recordReviewDecision(UUID exchangeId, String idempotencyKey, ReviewOutcome outcome, UserDetails operator);

  void linkKycDocument(UUID exchangeId, String idempotencyKey, String documentReference, UserDetails operator);
}
