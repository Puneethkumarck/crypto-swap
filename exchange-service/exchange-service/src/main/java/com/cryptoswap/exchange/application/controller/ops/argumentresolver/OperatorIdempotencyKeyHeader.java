package com.cryptoswap.exchange.application.controller.ops.argumentresolver;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Marks the String parameter that receives an operator's Idempotency-Key header, required and read by
// OperatorIdempotencyKeyArgumentResolver.
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface OperatorIdempotencyKeyHeader {
}
