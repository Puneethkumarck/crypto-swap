package com.cryptoswap.exchange.infrastructure.client.postmark;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableFeignClients(clients = PostmarkClient.class)
class PostmarkClientConfiguration {
}
