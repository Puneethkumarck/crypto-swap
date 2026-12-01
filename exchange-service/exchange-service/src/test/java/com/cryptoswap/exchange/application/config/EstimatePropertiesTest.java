package com.cryptoswap.exchange.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

// The Margin has no default: the service starts only with one from 0 to below 1.
class EstimatePropertiesTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(EstimateProperties.class)
  @Import(ExchangeConfiguration.class)
  static class MarginConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
    .withUserConfiguration(MarginConfiguration.class);

  @Test
  void shouldStartWithAConfiguredMargin() {
    runner.withPropertyValues("application.estimate.margin=0.005").run(context -> {
      // then
      assertThat(context).hasNotFailed();
      assertThat(context.getBean(Margin.class)).isEqualTo(new Margin(new BigDecimal("0.005")));
    });
  }

  @Test
  void shouldNotStartWithoutAMargin() {
    runner.run(context -> assertThat(context).hasFailed());
  }

  @ParameterizedTest
  @ValueSource(strings = {"-0.001", "1", "2", "abc"})
  void shouldNotStartWithAMarginOutsideZeroToBelowOne(String margin) {
    runner.withPropertyValues("application.estimate.margin=" + margin)
      .run(context -> assertThat(context).hasFailed());
  }
}
