package com.cryptoswap.venue.infrastructure.client.binance;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableFeignClients(clients = BinanceClient.class)
class BinanceClientConfiguration {
}
