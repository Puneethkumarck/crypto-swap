package com.cryptoswap.compliance.application.config;

import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("application.compliance-policy")
public record CompliancePolicyProperties(
  @DefaultValue("PROCEED") Decision onClear,
  @DefaultValue("REFUSE") Decision onFlagged,
  @DefaultValue("REFUSE") Decision onUnavailable) {

  public CompliancePolicy toPolicy() {
    return new CompliancePolicy(onClear, onFlagged, onUnavailable);
  }
}
