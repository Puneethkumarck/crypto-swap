package com.cryptoswap.exchange.domain.exchange.model.core;

import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RECOVERY_KEY;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RECOVERY_REASON;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_ORDER;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class OperatorRecoveryTest {

  private static final Instant ORDERED_AT = Instant.parse("2026-12-02T10:00:00.123456789Z");
  private static final Instant CARRIED_OUT_AT = Instant.parse("2026-12-02T10:00:01.987654321Z");

  @Test
  void shouldRecordTheOrderAtTheStageItStoppedInToTheMicrosecond() {
    // when
    var actual = OperatorRecovery.ordered(SOME_RETRY_ORDER, Exchange.Stage.SWEEP_POSTING_FAILED, ORDERED_AT);

    // then
    assertThat(actual).isEqualTo(new OperatorRecovery(SOME_RECOVERY_KEY, RecoveryAction.RETRY, SOME_RECOVERY_REASON,
      Exchange.Stage.SWEEP_POSTING_FAILED, Instant.parse("2026-12-02T10:00:00.123456Z"), null));
  }

  @Test
  void shouldRecordWhenItWasCarriedOutToTheMicrosecond() {
    // given
    var ordered = OperatorRecovery.ordered(SOME_RETRY_ORDER, Exchange.Stage.SWEEP_POSTING_FAILED, ORDERED_AT);

    // when
    var actual = ordered.carriedOut(CARRIED_OUT_AT);

    // then
    assertThat(actual.carriedOutAt()).isEqualTo(Instant.parse("2026-12-02T10:00:01.987654Z"));
  }

  @Test
  void shouldBeTheOrderOfTheSameActionAndReason() {
    // given
    var ordered = OperatorRecovery.ordered(SOME_RETRY_ORDER, Exchange.Stage.SWEEP_POSTING_FAILED, ORDERED_AT);

    // when
    var actual = ordered.isOrderOf(new RecoveryOrder("another-key", RecoveryAction.RETRY, SOME_RECOVERY_REASON));

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldNotBeTheOrderOfAnotherAction() {
    // given
    var ordered = OperatorRecovery.ordered(SOME_RETRY_ORDER, Exchange.Stage.VENUE_ORDER_FAILED, ORDERED_AT);

    // when
    var actual = ordered.isOrderOf(SOME_RETURN_ORDER);

    // then
    assertThat(actual).isFalse();
  }
}
