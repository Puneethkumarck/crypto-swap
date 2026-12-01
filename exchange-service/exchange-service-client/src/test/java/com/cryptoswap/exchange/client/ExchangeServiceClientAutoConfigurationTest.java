package com.cryptoswap.exchange.client;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

// A consuming service gets a client once it names exchange-service's URL, and none before.
class ExchangeServiceClientAutoConfigurationTest {

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ExchangeServiceClientAutoConfiguration.class));

  @Test
  void shouldGiveAClientForTheConfiguredUrl() {
    runner.withPropertyValues("application.clients.exchange-service.url=http://exchange-service.test")
      .run(context -> assertThat(context).hasSingleBean(ExchangeServiceClient.class));
  }

  @Test
  void shouldGiveNoClientWithoutAUrl() {
    runner.run(context -> assertThat(context).doesNotHaveBean(ExchangeServiceClient.class));
  }
}
