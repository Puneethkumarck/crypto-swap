package com.cryptoswap.compliance.client;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import java.util.UUID;

public interface ComplianceServiceClient {

  ScreeningDecisionResponse screenRecipientAddress(RecipientAddressScreeningRequest request);

  ComplianceRecordResponse getComplianceRecord(UUID exchangeId);

  ReviewDecisionResponse recordReviewDecision(UUID exchangeId, String idempotencyKey, ReviewDecisionRequest request);

  KycDocumentLinkResponse linkKycDocument(UUID exchangeId, String idempotencyKey, KycDocumentLinkRequest request);
}
