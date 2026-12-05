package com.cryptoswap.exchange.application.controller.guest.argumentresolver;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// Marks the ClientAddress parameter that receives a creation's X-Client-IP header, required and read by
// ClientAddressArgumentResolver.
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface ClientAddressHeader {
}
