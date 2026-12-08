package com.cryptoswap.custody.client;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnProperty("application.clients.custody-service.url")
@EnableFeignClients(clients = CustodyServiceFeignClient.class)
public class CustodyServiceClientAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  CustodyServiceClient custodyServiceClient(CustodyServiceFeignClient feignClient) {
    return new DefaultCustodyServiceClient(feignClient);
  }
}
