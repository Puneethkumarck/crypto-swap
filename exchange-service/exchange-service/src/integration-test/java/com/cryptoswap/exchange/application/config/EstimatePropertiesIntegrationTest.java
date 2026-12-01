package com.cryptoswap.exchange.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import java.io.IOException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;

// The Margin has no default: the service starts only with one from 0 to below 1.
class EstimatePropertiesIntegrationTest {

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
    // given
    var configured = runner.withPropertyValues("application.estimate.margin=0.005");

    // when / then
    configured.run(context -> assertThat(context.getBean(Margin.class)).isEqualTo(new Margin(new BigDecimal("0.005"))));
  }

  @Test
  void shouldNotStartWithoutAMargin() {
    // when / then
    runner.run(context -> assertThat(context).hasFailed());
  }

  @ParameterizedTest
  @ValueSource(strings = {"-0.001", "1", "2", "abc"})
  void shouldNotStartWithAMarginOutsideZeroToBelowOne(String margin) {
    // given
    var configured = runner.withPropertyValues("application.estimate.margin=" + margin);

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  // The base configuration takes the Margin from the environment, with no default to fall back on.
  @Test
  void shouldTakeTheMarginFromTheEnvironmentWithNoDefault() throws IOException {
    // given
    var loader = new YamlPropertySourceLoader();

    // when
    var sources = loader.load("application.yml", new ClassPathResource("application.yml"));

    // then
    assertThat(sources.getFirst().getProperty("application.estimate.margin")).hasToString("${ESTIMATE_MARGIN}");
  }
}
