package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.notice.model.core.NoticeLinks;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// The links the Notifier's email notices carry (#41); NoticeLinks refuses to start on a website URL that is not an
// http or https origin.
@Configuration(proxyBeanMethods = false)
public class NotifierConfiguration {

  @Bean
  NoticeLinks noticeLinks(NotifierProperties properties) {
    return new NoticeLinks(properties.websiteUrl());
  }
}
