package com.cryptoswap.exchange.application.config;

import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.SOME_IP_KEY_SECRET;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.creationlimit.model.core.CreationLimits;
import java.io.IOException;
import java.time.Duration;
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

// The IP key secret has no default (#46, ADR-0027): the service starts only with one of at least 32 characters, and
// with limits of at least 1.
class CreationLimitsPropertiesIntegrationTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(CreationLimitsProperties.class)
  @Import(CreationLimitsConfiguration.class)
  static class LimitsConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
    .withUserConfiguration(LimitsConfiguration.class)
    .withPropertyValues("application.creation-limits.rate.max-attempts=10",
      "application.creation-limits.rate.window=PT1H", "application.creation-limits.max-open-unfunded=3");

  @Test
  void shouldStartWithAConfiguredSecretAndLimits() {
    // given
    var configured = runner.withPropertyValues("application.creation-limits.ip-key-secret=" + SOME_IP_KEY_SECRET);

    // when / then
    configured.run(context -> assertThat(context.getBean(CreationLimits.class))
      .isEqualTo(new CreationLimits(10, Duration.ofHours(1), 3)));
  }

  @Test
  void shouldNotStartWithoutASecret() {
    // when / then
    runner.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void shouldNotStartWithASecretUnder32Characters() {
    // given
    var configured = runner.withPropertyValues("application.creation-limits.ip-key-secret=" + "s".repeat(31));

    // when / then
    configured.run(context -> assertThat(context).hasFailed().getFailure().rootCause()
      .hasMessage("The IP key secret must be at least 32 characters"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"rate.max-attempts=0", "rate.window=PT0S", "max-open-unfunded=0"})
  void shouldNotStartWithALimitOutOfRange(String limit) {
    // given
    var configured = runner.withPropertyValues("application.creation-limits.ip-key-secret=" + SOME_IP_KEY_SECRET,
      "application.creation-limits." + limit);

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  // The base configuration takes the secret from the environment, with no default to fall back on.
  @Test
  void shouldTakeTheSecretFromTheEnvironmentWithNoDefault() throws IOException {
    // given
    var loader = new YamlPropertySourceLoader();

    // when
    var sources = loader.load("application.yml", new ClassPathResource("application.yml"));

    // then
    assertThat(sources.getFirst().getProperty("application.creation-limits.ip-key-secret"))
      .hasToString("${CREATION_IP_KEY_SECRET}");
  }
}
