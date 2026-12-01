package com.cryptoswap.compliance.application.config;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

// The Feign clients of the vendors and services compliance-service calls.
@Configuration(proxyBeanMethods = false)
@EnableFeignClients(basePackages = "com.cryptoswap.compliance.infrastructure.client")
public class FeignConfiguration {
}
