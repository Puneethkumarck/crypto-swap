package com.cryptoswap.compliance.client;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import java.util.UUID;

// What exchange-service and its Ops Console call on compliance-service. Every failure, a refused call or an unreachable
// service, is a ComplianceServiceException.
public interface ComplianceServiceClient {

  ScreeningDecisionResponse screenRecipientAddress(RecipientAddressScreeningRequest request);

  ComplianceRecordResponse getComplianceRecord(UUID exchangeId);

  // Recorded once per Exchange and idempotency key; a retry with the same key answers the decision on record.
  ReviewDecisionResponse recordReviewDecision(UUID exchangeId, String idempotencyKey, ReviewDecisionRequest request);

  // Recorded once per Exchange and idempotency key; a retry with the same key answers the link on record.
  KycDocumentLinkResponse linkKycDocument(UUID exchangeId, String idempotencyKey, KycDocumentLinkRequest request);
}
