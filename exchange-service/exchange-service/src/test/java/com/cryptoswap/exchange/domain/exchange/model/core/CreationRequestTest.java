package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_CREATION_REQUEST;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_IDEMPOTENCY_KEY;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CreationRequestTest {

  @Test
  void shouldBeTheSameRequestWhenThePayloadHashesMatch() {
    // given
    var other = new CreationRequest(Channel.WEB, SOME_IDEMPOTENCY_KEY, SOME_CREATION_REQUEST.payloadHash(),
      UUID.fromString("0f1e2d3c-4b5a-4968-8776-655443322110"));

    // when
    var actual = SOME_CREATION_REQUEST.sameRequestAs(other);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldBeAnotherRequestWhenThePayloadHashesDiffer() {
    // given
    var other = new CreationRequest(Channel.WEB, SOME_IDEMPOTENCY_KEY, "another hash", SOME_EXCHANGE_ID);

    // when
    var actual = SOME_CREATION_REQUEST.sameRequestAs(other);

    // then
    assertThat(actual).isFalse();
  }
}
