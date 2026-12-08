package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;

public class WithdrawalRuleViolationException extends RuntimeException {

  private WithdrawalRuleViolationException(String message) {
    super(message);
  }

  public static WithdrawalRuleViolationException notSending(Withdrawal withdrawal) {
    return new WithdrawalRuleViolationException(
      "Withdrawal %s is %s, not being sent".formatted(withdrawal.publicId(), withdrawal.getCurrentState()));
  }

  public static WithdrawalRuleViolationException noSendAttempted(Withdrawal withdrawal) {
    return new WithdrawalRuleViolationException(
      "Withdrawal %s was never sent, so the Venue cannot have accepted it".formatted(withdrawal.publicId()));
  }
}
