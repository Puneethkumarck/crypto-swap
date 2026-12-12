package com.cryptoswap.compliance.api.model;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class OneScreeningSubjectValidator
  implements
    ConstraintValidator<OneScreeningSubject, RecipientAddressScreeningRequest> {

  @Override
  public boolean isValid(RecipientAddressScreeningRequest request, ConstraintValidatorContext context) {
    if ((request.exchangeId() == null) != (request.unassignedDepositId() == null)) {
      return true;
    }
    context.disableDefaultConstraintViolation();
    context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
      .addPropertyNode("exchangeId")
      .addConstraintViolation();
    return false;
  }
}
