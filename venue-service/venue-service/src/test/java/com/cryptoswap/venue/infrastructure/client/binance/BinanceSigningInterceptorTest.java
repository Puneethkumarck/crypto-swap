package com.cryptoswap.venue.infrastructure.client.binance;

import static org.assertj.core.api.Assertions.assertThat;

import feign.RequestTemplate;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BinanceSigningInterceptorTest {

  private static final String API_KEY = "test-api-key";
  private static final Clock CLOCK = Clock.fixed(Instant.ofEpochMilli(1764547200000L), ZoneOffset.UTC);

  private final BinanceSigningInterceptor interceptor = new BinanceSigningInterceptor(API_KEY,
    new BinanceRequestSigner("test-secret-key", CLOCK));

  private record Signed(String query, Map<String, Collection<String>> headers) {
  }

  @Test
  void shouldSignTheQueryOfAUserDataCall() {
    // given
    var template = new RequestTemplate().uri("/sapi/v1/asset/tradeFee").query("symbol", "ETHBTC");
    // printf 'symbol=ETHBTC&timestamp=1764547200000' | openssl dgst -sha256 -hmac test-secret-key
    var expected = new Signed("?symbol=ETHBTC&timestamp=1764547200000"
      + "&signature=8ab65120301648e528aa10603cd5e7e28abc1d350d929ce7b7fc03c953034ff1",
      Map.of("X-MBX-APIKEY", List.of(API_KEY)));

    // when
    interceptor.apply(template);

    // then
    assertThat(new Signed(template.queryLine(), template.headers())).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldSignAUserDataCallWithoutParameters() {
    // given
    var template = new RequestTemplate().uri("/sapi/v1/capital/config/getall");
    // printf 'timestamp=1764547200000' | openssl dgst -sha256 -hmac test-secret-key
    var expected = new Signed("?timestamp=1764547200000"
      + "&signature=8fe587d56a89d52f63869e541a5ffe0fbbb67f858871dc5d147af013984a3593",
      Map.of("X-MBX-APIKEY", List.of(API_KEY)));

    // when
    interceptor.apply(template);

    // then
    assertThat(new Signed(template.queryLine(), template.headers())).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldLeaveAPublicCallUnsigned() {
    // given
    var template = new RequestTemplate().uri("/api/v3/ticker/price").query("symbol", "ETHBTC");

    // when
    interceptor.apply(template);

    // then
    assertThat(new Signed(template.queryLine(), template.headers())).usingRecursiveComparison()
      .isEqualTo(new Signed("?symbol=ETHBTC", Map.of()));
  }
}
