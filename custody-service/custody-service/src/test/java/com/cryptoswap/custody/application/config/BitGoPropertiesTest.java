package com.cryptoswap.custody.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.application.config.BitGoProperties.BitGoWallet;
import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BitGoPropertiesTest {

  private static BitGoProperties withBaseUrl(String webhookBaseUrl) {
    return new BitGoProperties("https://bitgo-express.example.invalid", "token", "secret", webhookBaseUrl,
      Map.of(Asset.BTC, new BitGoWallet("btc", null, "0123456789abcdef0123456789abcdef")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://custody.example.invalid", "https://custody.example.invalid/",
    "https://custody.example.invalid//"})
  void shouldJoinTheBaseUrlAndTheRouteWithOneSlash(String webhookBaseUrl) {
    // given
    var properties = withBaseUrl(webhookBaseUrl);

    // when
    var url = properties.transferWebhookUrl();

    // then
    assertThat(url).isEqualTo("https://custody.example.invalid/webhooks/bitgo/transfers");
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://example.invalid/custody", "https://example.invalid/custody/"})
  void shouldKeepABasePath(String webhookBaseUrl) {
    // given
    var properties = withBaseUrl(webhookBaseUrl);

    // when
    var url = properties.transferWebhookUrl();

    // then
    assertThat(url).isEqualTo("https://example.invalid/custody/webhooks/bitgo/transfers");
  }
}
