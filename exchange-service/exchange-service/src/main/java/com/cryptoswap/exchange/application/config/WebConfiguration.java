package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.application.controller.guest.argumentresolver.ClientAddressArgumentResolver;
import com.cryptoswap.exchange.application.controller.guest.argumentresolver.IdempotencyKeyArgumentResolver;
import com.cryptoswap.exchange.application.controller.ops.argumentresolver.OperatorIdempotencyKeyArgumentResolver;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
public class WebConfiguration implements WebMvcConfigurer {

  @Override
  public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
    resolvers.add(new IdempotencyKeyArgumentResolver());
    resolvers.add(new ClientAddressArgumentResolver());
    resolvers.add(new OperatorIdempotencyKeyArgumentResolver());
  }
}
