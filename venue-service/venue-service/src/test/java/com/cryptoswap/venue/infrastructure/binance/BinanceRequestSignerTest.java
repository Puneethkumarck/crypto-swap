package com.cryptoswap.venue.infrastructure.binance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class BinanceRequestSignerTest {

  // The worked HMAC-SHA256 example of Binance's "Request security" documentation.
  private static final String DOCS_SECRET = "NhqPtmdSJYdKjVHjA7PZj4Mge3R5YNiP1e3UZjInClVN65XAbvqqM6A7H5fATj0j";
  private static final String DOCS_PARAMETERS = "symbol=LTCBTC&side=BUY&type=LIMIT&timeInForce=GTC&quantity=1&price=0.1"
    + "&recvWindow=5000";
  private static final String DOCS_SIGNATURE = "c8db56825ae71d6d79447849e617115f4a920fa2acdcab2b053c4b2838bd6b71";
  private static final Clock DOCS_CLOCK = Clock.fixed(Instant.ofEpochMilli(1499827319559L), ZoneOffset.UTC);

  @Test
  void shouldSignTheQueryWithTheTimestampOfTheClock() {
    // given
    var signer = new BinanceRequestSigner(DOCS_SECRET, DOCS_CLOCK);
    var expected = DOCS_PARAMETERS + "&timestamp=1499827319559&signature=" + DOCS_SIGNATURE;

    // when
    var actual = signer.signedQuery(DOCS_PARAMETERS);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldSignAQueryWithNoParameters() {
    // given
    var signer = new BinanceRequestSigner(DOCS_SECRET, DOCS_CLOCK);

    // when
    var actual = signer.signedQuery("");

    // then
    assertThat(actual).startsWith("timestamp=1499827319559&signature=")
      .matches("timestamp=1499827319559&signature=[0-9a-f]{64}")
      .doesNotContain(DOCS_SECRET);
  }
}
