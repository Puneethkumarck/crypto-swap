package com.cryptoswap.compliance.application.controller.record.argumentresolver;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Marks the String parameter that receives the request's Idempotency-Key header, required and checked by
// IdempotencyKeyArgumentResolver.
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface IdempotencyKeyHeader {
}
