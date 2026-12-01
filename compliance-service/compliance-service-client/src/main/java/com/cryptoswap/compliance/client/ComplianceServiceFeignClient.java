package com.cryptoswap.compliance.client;

import com.cryptoswap.compliance.api.model.RecipientAddressScreeningRequest;
import com.cryptoswap.compliance.api.model.ScreeningDecisionResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

// compliance-service's internal routes (ADR-0017). They are admitted by the private network, so no
// credential is sent.
public interface ComplianceServiceFeignClient {

  @PostMapping(value = "/internal/v1/screenings/recipient-address", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
  ScreeningDecisionResponse screenRecipientAddress(@RequestBody RecipientAddressScreeningRequest request);
}
