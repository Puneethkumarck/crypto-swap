package com.cryptoswap.exchange.api.model.validator;

import com.cryptoswap.exchange.api.model.CreationPauseRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class OnePairOrAllValidator implements ConstraintValidator<OnePairOrAll, CreationPauseRequest> {

  @Override
  public boolean isValid(CreationPauseRequest request, ConstraintValidatorContext context) {
    if ((request.send() == null) == (request.receive() == null)) {
      return true;
    }
    context.disableDefaultConstraintViolation();
    context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
      .addPropertyNode(request.send() == null ? "send" : "receive")
      .addConstraintViolation();
    return false;
  }
}
