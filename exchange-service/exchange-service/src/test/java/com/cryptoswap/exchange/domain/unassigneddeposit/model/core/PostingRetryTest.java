package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETRY_REASON;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_POSTING_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.SOME_RETRY_KEY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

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

  @ParameterizedTest
  @EnumSource(value = RetriedPosting.class, names = {"DEPOSIT", "DROP"})
  void shouldRefuseARetryNamingAReturnAttemptOfAPostingThatIsNoReturn(RetriedPosting posting) {
    // when / then
    assertThatThrownBy(() -> PostingRetry.of(SOME_POSTING_RETRY_ORDER, posting, 1))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("Only a retry of a return or fee Posting names a return attempt");
  }

  @Test
  void shouldRefuseAFeeRetryWithoutAnAttempt() {
    // when / then
    assertThatThrownBy(() -> PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.FEE, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A retry of a return or fee Posting names its return attempt, from 1");
  }

  @Test
  void shouldNotTakeAFeeRetryForTheReturnPostingsOfItsAttempt() {
    // given
    var retry = PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.FEE, 1);

    // when
    var actual = retry.retries(RetriedPosting.RETURN, 1);

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldTakeADropRetryWithNoAttempt() {
    // when
    var actual = PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.DROP, null);

    // then
    assertThat(actual.retries(RetriedPosting.DROP, null)).isTrue();
    assertThat(actual.retries(RetriedPosting.DEPOSIT, null)).isFalse();
  }

  @Test
  void shouldRefuseAReturnRetryWithoutAnAttempt() {
    // when / then
    assertThatThrownBy(() -> PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.RETURN, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A retry of a return or fee Posting names its return attempt, from 1");
  }

  @Test
  void shouldRefuseAReturnRetryOfAttemptZero() {
    // when / then
    assertThatThrownBy(() -> PostingRetry.of(SOME_POSTING_RETRY_ORDER, RetriedPosting.RETURN, 0))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A retry of a return or fee Posting names its return attempt, from 1");
  }

  @ParameterizedTest
  @MethodSource("retriesMissingAField")
  void shouldRefuseAMissingField(Supplier<PostingRetry> retry, String field) {
    // when / then
    assertThatThrownBy(retry::get).isInstanceOf(NullPointerException.class).hasMessage(field);
  }

  static Stream<Arguments> retriesMissingAField() {
    return Stream.of(
      Arguments.of((Supplier<PostingRetry>) () -> new PostingRetry(null, RetriedPosting.DEPOSIT, null, RETRY_REASON,
        ALICE_USER), "idempotencyKey"),
      Arguments.of((Supplier<PostingRetry>) () -> new PostingRetry(SOME_RETRY_KEY, null, null, RETRY_REASON,
        ALICE_USER), "posting"),
      Arguments.of((Supplier<PostingRetry>) () -> new PostingRetry(SOME_RETRY_KEY, RetriedPosting.DEPOSIT, null, null,
        ALICE_USER), "reason"),
      Arguments.of((Supplier<PostingRetry>) () -> new PostingRetry(SOME_RETRY_KEY, RetriedPosting.DEPOSIT, null,
        RETRY_REASON, null), "operator"));
  }
}
