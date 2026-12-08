package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenLifetime;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeLinks;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class NotifierConfiguration {

  @Bean
  ActionTokenLifetime actionTokenLifetime(NotifierProperties properties) {
    return new ActionTokenLifetime(properties.actionTokenLifetime());
  }

  @Bean
  NoticeLinks noticeLinks(NotifierProperties properties) {
    return new NoticeLinks(properties.websiteUrl());
  }
}
