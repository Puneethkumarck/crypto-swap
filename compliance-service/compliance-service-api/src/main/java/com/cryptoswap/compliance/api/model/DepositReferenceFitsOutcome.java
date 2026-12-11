package com.cryptoswap.compliance.api.model;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = DepositReferenceFitsOutcomeValidator.class)
public @interface DepositReferenceFitsOutcome {

  String message() default "must be given for keep and not for release";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
