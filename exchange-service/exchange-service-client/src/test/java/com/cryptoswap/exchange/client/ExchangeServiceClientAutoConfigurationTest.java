package com.cryptoswap.exchange.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class ExchangeServiceClientAutoConfigurationTest {

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ExchangeServiceClientAutoConfiguration.class));

  @Test
  void shouldGiveAClientForTheConfiguredUrl() {
    // given
    var configured = runner.withPropertyValues("application.clients.exchange-service.url=http://exchange.test");

    // when / then
    configured.run(context -> assertThat(context).hasSingleBean(ExchangeServiceClient.class));
  }

  @Test
  void shouldGiveNoClientWithoutAUrl() {
    // when / then
    runner.run(context -> assertThat(context).doesNotHaveBean(ExchangeServiceClient.class));
  }
}
