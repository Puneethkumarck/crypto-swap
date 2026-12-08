package com.cryptoswap.compliance.domain.screening.model.core;

import java.util.Objects;

public record CompliancePolicy(ScreeningPolicy recipientAddress, ScreeningPolicy deposit) {

  public static final ScreeningPolicy RECIPIENT_ADDRESS_DEFAULT = new ScreeningPolicy(Decision.PROCEED,
    Decision.REFUSE, Decision.REFUSE);
  public static final ScreeningPolicy DEPOSIT_DEFAULT = new ScreeningPolicy(Decision.PROCEED, Decision.HOLD,
    Decision.HOLD);
  public static final CompliancePolicy DEFAULT = new CompliancePolicy(RECIPIENT_ADDRESS_DEFAULT, DEPOSIT_DEFAULT);

  public CompliancePolicy {
    Objects.requireNonNull(recipientAddress, "recipientAddress");
    Objects.requireNonNull(deposit, "deposit");
  }
}
