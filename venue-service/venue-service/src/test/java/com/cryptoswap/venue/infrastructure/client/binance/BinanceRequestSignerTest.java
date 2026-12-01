package com.cryptoswap.venue.infrastructure.client.binance;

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
  private static final long DOCS_TIMESTAMP = 1499827319559L;
  private static final Clock DOCS_CLOCK = Clock.fixed(Instant.ofEpochMilli(DOCS_TIMESTAMP), ZoneOffset.UTC);

  @Test
  void shouldSignTheQueryWithTheTimestampOfTheClock() {
    // given
    var signer = new BinanceRequestSigner(DOCS_SECRET, DOCS_CLOCK);

    // when
    var actual = signer.sign(DOCS_PARAMETERS);

    // then
    assertThat(actual).isEqualTo(new BinanceRequestSigner.Signature(DOCS_TIMESTAMP, DOCS_SIGNATURE));
  }

  @Test
  void shouldSignTheTimestampAloneWhenThereAreNoParameters() {
    // given
    var signer = new BinanceRequestSigner(DOCS_SECRET, DOCS_CLOCK);
    // printf 'timestamp=1499827319559' | openssl dgst -sha256 -hmac <DOCS_SECRET>
    var expected = new BinanceRequestSigner.Signature(DOCS_TIMESTAMP,
      "2222d49722f6af5da13f6da6bfc0d7de19ca2815ebc98bbc49e4942268472f3f");

    // when
    var actual = signer.sign("");

    // then
    assertThat(actual).isEqualTo(expected);
  }
}
