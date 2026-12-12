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
@Constraint(validatedBy = OneScreeningSubjectValidator.class)
public @interface OneScreeningSubject {

  String message() default "must name exactly one of exchangeId and unassignedDepositId";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
