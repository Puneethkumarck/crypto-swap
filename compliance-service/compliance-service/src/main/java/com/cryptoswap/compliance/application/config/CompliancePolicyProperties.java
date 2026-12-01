package com.cryptoswap.compliance.application.config;

import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningPolicy;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

// Each kind of screening has its own rules and defaults; see CompliancePolicy.
@ConfigurationProperties("application.compliance-policy")
public record CompliancePolicyProperties(
  @DefaultValue RecipientAddress recipientAddress,
  @DefaultValue Deposit deposit) {

  public CompliancePolicy toPolicy() {
    return new CompliancePolicy(recipientAddress.toPolicy(), deposit.toPolicy());
  }

  public record RecipientAddress(
    @DefaultValue("PROCEED") Decision onClear,
    @DefaultValue("REFUSE") Decision onFlagged,
    @DefaultValue("REFUSE") Decision onUnavailable) {

    ScreeningPolicy toPolicy() {
      return new ScreeningPolicy(onClear, onFlagged, onUnavailable);
    }
  }

  public record Deposit(
    @DefaultValue("PROCEED") Decision onClear,
    @DefaultValue("HOLD") Decision onFlagged,
    @DefaultValue("HOLD") Decision onUnavailable) {

    ScreeningPolicy toPolicy() {
      return new ScreeningPolicy(onClear, onFlagged, onUnavailable);
    }
  }
}
