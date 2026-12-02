package com.cryptoswap.exchange.application.controller.guest.argumentresolver;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Marks the IdempotencyKey parameter that receives a creation's Idempotency-Key header, required and
// read by IdempotencyKeyArgumentResolver.
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface IdempotencyKeyHeader {
}
