package com.cryptoswap.compliance.client;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import java.util.UUID;

// What exchange-service and its Ops Console call on compliance-service. Every failure, a refused call or an unreachable
// service, is a ComplianceServiceException.
public interface ComplianceServiceClient {

  ScreeningDecisionResponse screenRecipientAddress(RecipientAddressScreeningRequest request);

  ComplianceRecordResponse getComplianceRecord(UUID exchangeId);
}
