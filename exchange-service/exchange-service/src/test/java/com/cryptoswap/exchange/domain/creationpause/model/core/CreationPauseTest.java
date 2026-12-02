package com.cryptoswap.exchange.domain.creationpause.model.core;

import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.RESUME_REASON;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.pausedCreation;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.resumedCreation;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_TIME_IN_MICROS;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.creationpause.model.CreationPauseChangeResult;
import com.cryptoswap.exchange.domain.exceptions.CreationPauseStateMachineException;
import com.cryptoswap.exchange.domain.statemachine.StateMachine;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CreationPauseTest {

  private static final StatusHistory PAUSED_BY_ALICE = new StatusHistory(CreationPause.Status.PAUSED,
    SOME_ACTION_TIME_IN_MICROS.atZone(ZoneOffset.UTC), ALICE_USER, SOME_REASON);
  private static final StatusHistory RESUMED_BY_BOB = new StatusHistory(CreationPause.Status.RESUMED,
    SOME_ACTION_TIME_IN_MICROS.atZone(ZoneOffset.UTC), BOB_USER, RESUME_REASON);

  @Test
  void shouldBeBornPausedByItsOperator() {
    // when
    var actual = CreationPause.createNew(BTC_ETH_SCOPE, ALICE_USER, SOME_REASON, SOME_ACTION_CLOCK);

    // then
    // The ids are generated; they are taken from the result.
    var expected = new CreationPauseChangeResult(CreationPause.builder()
      .id(actual.creationPause().id())
      .publicId(actual.creationPause().publicId())
      .version(null)
      .scope(BTC_ETH_SCOPE)
      .statusHistory(List.of(PAUSED_BY_ALICE))
      .build(), null);
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldGiveEachNewPauseItsOwnIds() {
    // given
    var first = pausedCreation(BTC_ETH_SCOPE);

    // when
    var second = pausedCreation(BTC_ETH_SCOPE);

    // then
    assertThat(List.of(second.id(), second.publicId())).doesNotContain(first.id(), first.publicId());
  }

  @Test
  void shouldResumeAPause() {
    // given
    var paused = pausedCreation(BTC_ETH_SCOPE);

    // when
    var actual = paused.resume(BOB_USER, RESUME_REASON, SOME_ACTION_CLOCK);

    // then
    var expected = new CreationPauseChangeResult(
      paused.toBuilder().statusHistory(List.of(PAUSED_BY_ALICE, RESUMED_BY_BOB)).build(), null);
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldPauseAgainAfterAResume() {
    // given
    var resumed = resumedCreation(BTC_ETH_SCOPE);

    // when
    var actual = resumed.pause(BOB_USER, SOME_REASON, SOME_ACTION_CLOCK);

    // then
    var pausedByBob = new StatusHistory(CreationPause.Status.PAUSED, SOME_ACTION_TIME_IN_MICROS.atZone(ZoneOffset.UTC),
      BOB_USER, SOME_REASON);
    var expected = new CreationPauseChangeResult(
      resumed.toBuilder().statusHistory(List.of(PAUSED_BY_ALICE, RESUMED_BY_BOB, pausedByBob)).build(), null);
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldRefuseToPauseWhatIsPaused() {
    // given
    var paused = pausedCreation(BTC_ETH_SCOPE);

    // when / then
    assertThatThrownBy(() -> paused.pause(BOB_USER, SOME_REASON, SOME_ACTION_CLOCK))
      .isExactlyInstanceOf(CreationPauseStateMachineException.class)
      .hasMessage("The creation pause of BTC to ETH cannot move from PAUSED to PAUSED");
  }

  @Test
  void shouldRefuseToResumeWhatIsResumed() {
    // given
    var resumed = resumedCreation(BTC_ETH_SCOPE);

    // when / then
    assertThatThrownBy(() -> resumed.resume(BOB_USER, RESUME_REASON, SOME_ACTION_CLOCK))
      .isExactlyInstanceOf(CreationPauseStateMachineException.class)
      .hasMessage("The creation pause of BTC to ETH cannot move from RESUMED to RESUMED");
  }

  @Test
  void shouldAllowExactlyItsListedTransitions() {
    // when
    var actual = CreationPause.STATE_MACHINE.transitions();

    // then
    assertThat(actual).isEqualTo(Set.of(
      new StateMachine.Transition<>(CreationPause.Status.PAUSED, CreationPause.Status.RESUMED),
      new StateMachine.Transition<>(CreationPause.Status.RESUMED, CreationPause.Status.PAUSED)));
  }

  @Test
  void shouldBePausedWhilePaused() {
    // given
    var pause = pausedCreation(BTC_ETH_SCOPE);

    // when
    var actual = pause.isPaused();

    // then
    assertThat(actual).isTrue();
  }

  @Test
  void shouldNotBePausedOnceResumed() {
    // given
    var pause = resumedCreation(BTC_ETH_SCOPE);

    // when
    var actual = pause.isPaused();

    // then
    assertThat(actual).isFalse();
  }

  @Test
  void shouldKeepTheLastChange() {
    // when
    var actual = resumedCreation(BTC_ETH_SCOPE).lastChange();

    // then
    assertThat(actual).isEqualTo(RESUMED_BY_BOB);
  }

  @Test
  void shouldBeKnownByItsPublicId() {
    // given
    var paused = pausedCreation(BTC_ETH_SCOPE);

    // when
    var actual = paused.getIdentifier();

    // then
    assertThat(actual).isEqualTo(paused.publicId());
  }

  @Test
  void shouldRefuseAnEmptyHistory() {
    // when / then
    assertThatThrownBy(() -> pausedCreation(BTC_ETH_SCOPE).toBuilder().statusHistory(List.of()).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A creation pause has at least one status");
  }
}
