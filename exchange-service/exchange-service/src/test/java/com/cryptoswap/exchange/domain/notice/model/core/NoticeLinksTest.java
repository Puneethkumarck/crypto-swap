package com.cryptoswap.exchange.domain.notice.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_NOTICE_LINKS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NoticeLinksTest {

  @Test
  void shouldLinkTheStatusPage() {
    // when
    var actual = SOME_NOTICE_LINKS.statusPage(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo("https://crypto-swap.test/exchanges/5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  }

  @Test
  void shouldPutTheTokenInTheSecretFragment() {
    // when
    var actual = SOME_NOTICE_LINKS.actionLink(SOME_EXCHANGE_ID, SOME_ACTION_TOKEN);

    // then
    assertThat(actual).isEqualTo("https://crypto-swap.test/exchanges/5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90"
      + "#secret=tokn-AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
  }

  @Test
  void shouldTakeAnOriginWrittenWithATrailingSlash() {
    // given
    var links = new NoticeLinks(URI.create("http://localhost/"));

    // when
    var actual = links.statusPage(SOME_EXCHANGE_ID);

    // then
    assertThat(actual).isEqualTo("http://localhost/exchanges/5f0c2a7e-3b1d-4c8e-9a6f-2d7b8e1c4a90");
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://crypto-swap.test/exchanges", "https://crypto-swap.test?a=b",
    "https://crypto-swap.test#top"})
  void shouldRefuseAUrlWithAPathQueryOrFragment(String url) {
    // when / then
    assertThatThrownBy(() -> new NoticeLinks(URI.create(url)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The website URL must have no path, query or fragment, got " + url);
  }

  @ParameterizedTest
  @ValueSource(strings = {"ftp://crypto-swap.test", "crypto-swap.test", "mailto:notices@crypto-swap.test"})
  void shouldRefuseAUrlThatIsNotAnHttpOrigin(String url) {
    // when / then
    assertThatThrownBy(() -> new NoticeLinks(URI.create(url)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The website URL must be an absolute http or https URL, got " + url);
  }
}
