package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETRY_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_POSTING_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETRY_KEY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PostingRetryTest {

  @Test
  void shouldTakeTheOrdersKeyReasonAndOperator() {
    // when
    var actual = PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.RETURN, 2);

    // then
    assertThat(actual).isEqualTo(new PostingRetry(SOME_RETRY_KEY, RetriedPosting.RETURN, 2, RETRY_REASON,
      ALICE_USER));
  }

  @Test
  void shouldRetryItsOwnPostingAndAttempt() {
    // given
    var retry = PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.RETURN, 1);

    // when
    var actual = retry.retries(RetriedPosting.RETURN, 1);

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldNotRetryAnotherReturnAttempt() {
    // given
    var retry = PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.RETURN, 1);

    // when
    var actual = retry.retries(RetriedPosting.RETURN, 2);

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldNotRetryTheDepositPosting() {
    // given
    var retry = PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.RETURN, 1);

    // when
    var actual = retry.retries(RetriedPosting.DEPOSIT, null);

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldRefuseADepositRetryNamingAReturnAttempt() {
    // when / then
    assertThatThrownBy(() -> PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.DEPOSIT, 1))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A retry of the deposit Posting names no return attempt");
  }

  @Test
  void shouldRefuseAReturnRetryWithoutAnAttempt() {
    // when / then
    assertThatThrownBy(() -> PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.RETURN, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A retry of a return Posting names its return attempt, from 1");
  }

  @Test
  void shouldRefuseAReturnRetryOfAttemptZero() {
    // when / then
    assertThatThrownBy(() -> PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.RETURN, 0))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A retry of a return Posting names its return attempt, from 1");
  }
}
