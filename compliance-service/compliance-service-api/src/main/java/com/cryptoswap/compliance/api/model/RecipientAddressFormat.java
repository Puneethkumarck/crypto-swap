package com.cryptoswap.compliance.api.model;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

// The address has the shape of an address on its Asset's network, so a Guest's typo is a 400 before any vendor call
// (ADR-0019).
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = RecipientAddressFormatValidator.class)
public @interface RecipientAddressFormat {

  String message() default "must be an address on the network of the asset";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
