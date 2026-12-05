package com.cryptoswap.exchange.application.config;

import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN_LIFETIME;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_WEBSITE_URL;
import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.exchange.model.core.ActionTokenLifetime;
import com.cryptoswap.exchange.domain.notice.model.core.NoticeLinks;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;

// The Notifier's website URL and sender, and Postmark's server token, have no default (#41, ADR-0028): the service
// starts only with all three, and only with a website URL that is an http or https origin.
class NotifierPropertiesIntegrationTest {

  private static final String WEBSITE_URL = "application.notifier.website-url=";
  private static final String FROM = "application.notifier.from=notices@crypto-swap.test";
  private static final String POSTMARK_URL = "application.clients.postmark.url=https://api.postmarkapp.com";
  private static final String SERVER_TOKEN = "application.clients.postmark.server-token=some-token";
  private static final String MESSAGE_STREAM = "application.clients.postmark.message-stream=outbound";
  private static final String TOKEN_LIFETIME = "application.notifier.action-token-lifetime=P7D";

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties({NotifierProperties.class, PostmarkProperties.class})
  @Import(NotifierConfiguration.class)
  static class NotifierPropertiesConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
    .withUserConfiguration(NotifierPropertiesConfiguration.class);

  @Test
  void shouldStartWithTheWebsiteUrlTheSenderAndTheServerToken() {
    // given
    var configured = runner.withPropertyValues(WEBSITE_URL + SOME_WEBSITE_URL, FROM, POSTMARK_URL, SERVER_TOKEN,
      MESSAGE_STREAM, TOKEN_LIFETIME);

    // when / then
    configured.run(context -> {
      assertThat(context.getBean(NoticeLinks.class)).isEqualTo(new NoticeLinks(URI.create(SOME_WEBSITE_URL)));
      assertThat(context.getBean(ActionTokenLifetime.class)).isEqualTo(SOME_ACTION_TOKEN_LIFETIME);
    });
  }

  // The binding's validation names the record's field, not the property.
  @ParameterizedTest
  @CsvSource({"application.notifier.website-url, websiteUrl", "application.notifier.from, from",
    "application.clients.postmark.server-token, serverToken"})
  void shouldNotStartWithoutARequiredProperty(String missing, String field) {
    // given
    var all = Map.of("application.notifier.website-url", WEBSITE_URL + SOME_WEBSITE_URL,
      "application.notifier.from", FROM, "application.clients.postmark.server-token", SERVER_TOKEN);
    var configured = runner.withPropertyValues(POSTMARK_URL, MESSAGE_STREAM, TOKEN_LIFETIME)
      .withPropertyValues(all.entrySet().stream()
        .filter(entry -> !entry.getKey().equals(missing))
        .map(Map.Entry::getValue)
        .toArray(String[]::new));

    // when / then
    configured.run(context -> assertThat(context).hasFailed().getFailure().rootCause()
      .hasMessageContaining("on field '%s'".formatted(field)));
  }

  @Test
  void shouldNotStartWithAWebsiteUrlThatHasAPath() {
    // given
    var configured = runner.withPropertyValues(WEBSITE_URL + "https://crypto-swap.test/exchanges", FROM, POSTMARK_URL,
      SERVER_TOKEN, MESSAGE_STREAM, TOKEN_LIFETIME);

    // when / then
    configured.run(context -> assertThat(context).hasFailed().getFailure().rootCause()
      .hasMessage("The website URL must have no path, query or fragment, got https://crypto-swap.test/exchanges"));
  }

  // A bare number binds as milliseconds.
  @Test
  void shouldNotStartWithATokenLifetimeOutsideOneMinuteToOneYear() {
    // given
    var configured = runner.withPropertyValues(WEBSITE_URL + SOME_WEBSITE_URL, FROM, POSTMARK_URL, SERVER_TOKEN,
      MESSAGE_STREAM, "application.notifier.action-token-lifetime=7");

    // when / then
    configured.run(context -> assertThat(context).hasFailed().getFailure().rootCause()
      .hasMessage("An action token lifetime is from PT1M to PT8760H, got PT0.007S"));
  }

  @Test
  void shouldNotStartWithAWebsiteUrlThatIsNotHttp() {
    // given
    var configured = runner.withPropertyValues(WEBSITE_URL + "ftp://crypto-swap.test", FROM, POSTMARK_URL,
      SERVER_TOKEN, MESSAGE_STREAM, TOKEN_LIFETIME);

    // when / then
    configured.run(context -> assertThat(context).hasFailed().getFailure().rootCause()
      .hasMessage("The website URL must be an absolute http or https URL, got ftp://crypto-swap.test"));
  }

  // The base configuration takes the three from the environment with no default, and gives Postmark's API, its
  // transactional stream and a token lifetime of seven days as defaults.
  @Test
  void shouldTakeTheNotifierAndPostmarkSettingsFromTheEnvironment() throws IOException {
    // given
    var loader = new YamlPropertySourceLoader();

    // when
    var source = loader.load("application.yml", new ClassPathResource("application.yml")).getFirst();

    // then
    assertThat(Map.of(
      "website-url", String.valueOf(source.getProperty("application.notifier.website-url")),
      "from", String.valueOf(source.getProperty("application.notifier.from")),
      "url", String.valueOf(source.getProperty("application.clients.postmark.url")),
      "server-token", String.valueOf(source.getProperty("application.clients.postmark.server-token")),
      "message-stream", String.valueOf(source.getProperty("application.clients.postmark.message-stream")),
      "action-token-lifetime", String.valueOf(source.getProperty("application.notifier.action-token-lifetime"))))
      .isEqualTo(Map.of(
        "website-url", "${WEBSITE_URL}",
        "from", "${NOTIFIER_FROM_EMAIL}",
        "url", "${POSTMARK_URL:https://api.postmarkapp.com}",
        "server-token", "${POSTMARK_SERVER_TOKEN}",
        "message-stream", "${POSTMARK_MESSAGE_STREAM:outbound}",
        "action-token-lifetime", "${ACTION_TOKEN_LIFETIME:P7D}"));
  }
}
