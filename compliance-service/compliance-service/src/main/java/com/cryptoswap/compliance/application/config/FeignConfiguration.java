package com.cryptoswap.compliance.application.config;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableFeignClients(basePackages = "com.cryptoswap.compliance.infrastructure.client")
public class FeignConfiguration {
}
