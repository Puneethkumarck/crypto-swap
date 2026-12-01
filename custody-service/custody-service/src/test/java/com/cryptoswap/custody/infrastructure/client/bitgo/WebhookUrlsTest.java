package com.cryptoswap.custody.infrastructure.client.bitgo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class WebhookUrlsTest {

  private static final String OURS = "https://custody.example.invalid/webhooks/bitgo/transfers";

  @ParameterizedTest
  @ValueSource(strings = {
    "https://custody.example.invalid/webhooks/bitgo/transfers",
    "  https://custody.example.invalid/webhooks/bitgo/transfers ",
    "HTTPS://Custody.Example.INVALID/webhooks/bitgo/transfers",
    "https://custody.example.invalid:443/webhooks/bitgo/transfers"})
  void shouldTakeTheSameAddressSpelledAnotherWayAsOurs(String listed) {
    // when
    var same = WebhookUrls.sameAddress(listed, OURS);

    // then
    assertThat(same).isTrue();
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {
    "https://custody.example.invalid/WEBHOOKS/bitgo/transfers",
    "https://custody.example.invalid:8443/webhooks/bitgo/transfers",
    "http://custody.example.invalid/webhooks/bitgo/transfers",
    "https://custody.example.invalid/webhooks/bitgo/transfers?x=1",
    "https://elsewhere.invalid/webhooks/bitgo/transfers",
    "/webhooks/bitgo/transfers",
    "not a url",
    ""})
  void shouldNotTakeAnotherAddressAsOurs(String listed) {
    // when
    var same = WebhookUrls.sameAddress(listed, OURS);

    // then
    assertThat(same).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"http://custody.example.invalid:80/hook", "HTTP://CUSTODY.example.invalid/hook"})
  void shouldDropTheDefaultPortAndLowerTheSchemeAndHost(String url) {
    // when
    var normalised = WebhookUrls.normalise(url);

    // then
    assertThat(normalised).contains("http://custody.example.invalid/hook");
  }
}
