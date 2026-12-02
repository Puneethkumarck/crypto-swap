package com.cryptoswap.exchange.api.model.validator;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

// A creation pause names one ordered pair, with both send and receive, or all pairs, with neither. The
// violation is reported on the side left out.
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = OnePairOrAllValidator.class)
public @interface OnePairOrAll {

  String message() default ErrorMessages.ONE_PAIR_OR_ALL;

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
