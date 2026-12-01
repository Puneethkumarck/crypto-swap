package com.cryptoswap.compliance.client;

import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;

// What exchange-service calls on compliance-service. Every failure, a refused call or an unreachable
// service, is a ComplianceServiceException.
public interface ComplianceServiceClient {

  ScreeningDecisionResponse screenRecipientAddress(RecipientAddressScreeningRequest request);
}
