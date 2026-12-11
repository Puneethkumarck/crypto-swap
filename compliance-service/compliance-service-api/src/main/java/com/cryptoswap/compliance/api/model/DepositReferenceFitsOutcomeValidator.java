package com.cryptoswap.compliance.api.model;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class DepositReferenceFitsOutcomeValidator
  implements
    ConstraintValidator<DepositReferenceFitsOutcome, ReviewDecisionRequest> {

  @Override
  @SuppressWarnings("NullAway") // a request that breaks @NotNull still reaches this validator
  public boolean isValid(ReviewDecisionRequest request, ConstraintValidatorContext context) {
    var outcome = request.outcome();
    if (outcome == null) {
      return true;
    }
    var given = request.depositReference() != null;
    var fits = switch (outcome) {
      case RELEASE -> !given;
      case KEEP -> given;
      case REFUND -> true;
    };
    if (fits) {
      return true;
    }
    context.disableDefaultConstraintViolation();
    context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
      .addPropertyNode("depositReference")
      .addConstraintViolation();
    return false;
  }
}
