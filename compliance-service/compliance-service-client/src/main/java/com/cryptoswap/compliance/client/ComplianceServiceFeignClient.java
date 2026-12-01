package com.cryptoswap.compliance.client;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.IdempotencyKey;
import com.cryptoswap.compliance.api.model.KycDocumentLinkRequest;
import com.cryptoswap.compliance.api.model.KycDocumentLinkResponse;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionResponse;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

// compliance-service's internal routes (ADR-0017). They are admitted by the private network, so no
// credential is sent.
public interface ComplianceServiceFeignClient {

  @PostMapping(value = "/internal/v1/screenings/recipient-address", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  ScreeningDecisionResponse screenRecipientAddress(@RequestBody RecipientAddressScreeningRequest request);

  @GetMapping(value = "/internal/v1/compliance-records/{exchangeId}", produces = MediaType.APPLICATION_JSON_VALUE)
  ComplianceRecordResponse getComplianceRecord(@PathVariable("exchangeId") UUID exchangeId);

  @PostMapping(value = "/internal/v1/compliance-records/{exchangeId}/review-decisions", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  ReviewDecisionResponse recordReviewDecision(@PathVariable("exchangeId") UUID exchangeId,
    @RequestHeader(IdempotencyKey.HEADER) String idempotencyKey, @RequestBody ReviewDecisionRequest request);

  @PostMapping(value = "/internal/v1/compliance-records/{exchangeId}/kyc-documents", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  KycDocumentLinkResponse linkKycDocument(@PathVariable("exchangeId") UUID exchangeId,
    @RequestHeader(IdempotencyKey.HEADER) String idempotencyKey, @RequestBody KycDocumentLinkRequest request);
}
