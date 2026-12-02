package com.cryptoswap.exchange.application.config;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY_HASH;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_KEY_HASH;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.application.config.OpsProperties.OperatorEntry;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.io.ClassPathResource;

// The operators come from OPS_OPERATORS as one comma-separated text (ADR-0025, ADR-0015).
class OpsPropertiesIntegrationTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(OpsProperties.class)
  static class OperatorsConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withUserConfiguration(OperatorsConfiguration.class);

  @Test
  void shouldReadTheOperatorsFromOneCommaSeparatedValue() {
    // given
    var configured = runner.withPropertyValues(
      "application.ops.operators=%s:%s,%s:%s".formatted(ALICE, ALICE_KEY_HASH, BOB, BOB_KEY_HASH));

    // when / then
    configured.run(context -> assertThat(context.getBean(OpsProperties.class).entries()).usingRecursiveComparison()
      .isEqualTo(List.of(new OperatorEntry(ALICE, ALICE_KEY_HASH), new OperatorEntry(BOB, BOB_KEY_HASH))));
  }

  @Test
  void shouldStartWithNoOperatorsWhenTheValueIsEmpty() {
    // given
    var configured = runner.withInitializer(context -> context.getEnvironment().getPropertySources()
      .addFirst(new SystemEnvironmentPropertySource("environment", Map.of("APPLICATION_OPS_OPERATORS", ""))));

    // when / then
    configured.run(context -> assertThat(context.getBean(OpsProperties.class).entries()).isEmpty());
  }

  @Test
  void shouldStartWithNoOperatorsWhenNoneIsConfigured() {
    // when / then
    runner.run(context -> assertThat(context.getBean(OpsProperties.class).entries()).isEmpty());
  }

  @Test
  void shouldNotStartWithAnEntryItCannotRead() {
    // given
    var configured = runner.withPropertyValues("application.ops.operators=%s".formatted(ALICE));

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  // The base configuration takes the operators from the environment, and lists none by default.
  @Test
  void shouldTakeTheOperatorsFromTheEnvironmentWithNoneByDefault() throws IOException {
    // given
    var sources = new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"));

    // when
    var actual = sources.getFirst().getProperty("application.ops.operators");

    // then
    assertThat(String.valueOf(actual)).isEqualTo("${OPS_OPERATORS:}");
  }
}
