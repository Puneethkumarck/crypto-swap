package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.DRIFTED_RECEIVE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_ANSWER_TIME;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_DEADLINE;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_KEY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class ApprovalTest {

  @Test
  void shouldAwaitAnAnswerUntilTheDeadlineKeptToTheMicrosecond() {
    // given
    var deadline = Instant.parse("2026-12-02T10:00:00.123456789Z");
    var expected = new Approval(DRIFTED_RECEIVE, Instant.parse("2026-12-02T10:00:00.123456Z"), null, null, null);

    // when
    var actual = Approval.awaiting(DRIFTED_RECEIVE, deadline);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRecordAGuestsAnswerWithItsKey() {
    // given
    var expected = new Approval(DRIFTED_RECEIVE, SOME_APPROVAL_DEADLINE, ApprovalAnswer.DECLINED, SOME_APPROVAL_KEY,
      SOME_ANSWER_TIME);

    // when
    var actual = Approval.awaiting(DRIFTED_RECEIVE, SOME_APPROVAL_DEADLINE)
      .answered(ApprovalAnswer.DECLINED, SOME_APPROVAL_KEY, SOME_ANSWER_TIME);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRecordATimeoutWithNoKey() {
    // given
    var expected = new Approval(DRIFTED_RECEIVE, SOME_APPROVAL_DEADLINE, ApprovalAnswer.TIMED_OUT, null,
      SOME_APPROVAL_DEADLINE);

    // when
    var actual = Approval.awaiting(DRIFTED_RECEIVE, SOME_APPROVAL_DEADLINE).timedOut(SOME_APPROVAL_DEADLINE);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseAnAnswerWithoutItsTime() {
    // when / then
    assertThatThrownBy(() -> new Approval(DRIFTED_RECEIVE, SOME_APPROVAL_DEADLINE, ApprovalAnswer.APPROVED,
      SOME_APPROVAL_KEY, null))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An answer and its time come together");
  }

  @Test
  void shouldRefuseAGuestsAnswerWithoutItsKey() {
    // when / then
    assertThatThrownBy(() -> new Approval(DRIFTED_RECEIVE, SOME_APPROVAL_DEADLINE, ApprovalAnswer.APPROVED, null,
      SOME_ANSWER_TIME))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Guest's answer, and only one, carries its Idempotency-Key");
  }

  @Test
  void shouldRefuseATimeoutWithAKey() {
    // when / then
    assertThatThrownBy(() -> new Approval(DRIFTED_RECEIVE, SOME_APPROVAL_DEADLINE, ApprovalAnswer.TIMED_OUT,
      SOME_APPROVAL_KEY, SOME_ANSWER_TIME))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Guest's answer, and only one, carries its Idempotency-Key");
  }
}
