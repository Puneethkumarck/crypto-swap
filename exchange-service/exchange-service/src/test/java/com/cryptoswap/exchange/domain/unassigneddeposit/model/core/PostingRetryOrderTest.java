package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETRY_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETRY_KEY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PostingRetryOrderTest {

  @Test
  void shouldHoldTheKeyReasonAndOperator() {
    // when
    var actual = new PostingRetryOrder(SOME_RETRY_KEY, RETRY_REASON, ALICE_USER);

    // then
    assertThat(actual).extracting(PostingRetryOrder::idempotencyKey, PostingRetryOrder::reason,
      PostingRetryOrder::operator).containsExactly(SOME_RETRY_KEY, RETRY_REASON, ALICE_USER);
  }

  @Test
  void shouldRefuseAMissingKey() {
    // when / then
    assertThatThrownBy(() -> new PostingRetryOrder(null, RETRY_REASON, ALICE_USER))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("idempotencyKey");
  }

  @Test
  void shouldRefuseAMissingReason() {
    // when / then
    assertThatThrownBy(() -> new PostingRetryOrder(SOME_RETRY_KEY, null, ALICE_USER))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("reason");
  }

  @Test
  void shouldRefuseAMissingOperator() {
    // when / then
    assertThatThrownBy(() -> new PostingRetryOrder(SOME_RETRY_KEY, RETRY_REASON, null))
      .isInstanceOf(NullPointerException.class)
      .hasMessage("operator");
  }
}
