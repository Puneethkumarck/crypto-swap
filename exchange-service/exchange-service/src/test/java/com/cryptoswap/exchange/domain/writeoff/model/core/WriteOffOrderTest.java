package com.cryptoswap.exchange.domain.writeoff.model.core;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVAL;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVE_KEY;
import static com.cryptoswap.exchange.test.fixtures.WriteOffFixtures.APPROVE_REASON;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class WriteOffOrderTest {

  @Test
  void shouldAskTheSameWhenActionAndReasonMatchWhoeverSendsIt() {
    // given
    var others = List.of(new WriteOffOrder(APPROVE_KEY, WriteOffAction.APPROVE, APPROVE_REASON, BOB_USER),
      new WriteOffOrder(APPROVE_KEY, WriteOffAction.REJECT, APPROVE_REASON, BOB_USER),
      new WriteOffOrder(APPROVE_KEY, WriteOffAction.APPROVE, "Another reason", BOB_USER));

    // when
    var actual = others.stream().map(APPROVAL::asksTheSameAs).toList();

    // then
    assertThat(actual).containsExactly(true, false, false);
  }
}
