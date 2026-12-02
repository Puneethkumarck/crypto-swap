package com.cryptoswap.exchange.domain.creationpause;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.BTC_ETH_SCOPE;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.RESUME_REASON;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.pausedCreation;
import static com.cryptoswap.exchange.test.fixtures.CreationPauseFixtures.resumedCreation;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.BOB_USER;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.creationpause.model.core.CreationScope;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CreationPauseCommandHandlerTest {

  @Mock
  private CreationPauseRepository pauses;
  @Mock
  private OperatorActionRepository actions;

  private CreationPauseCommandHandler handler;

  @BeforeEach
  void setUp() {
    handler = new CreationPauseCommandHandler(pauses, actions, SOME_ACTION_CLOCK);
  }

  @Nested
  class WhenPausing {

    @Test
    void shouldPauseAScopeNeverPausedAndRecordTheAction() {
      // given
      given(pauses.findByScope(BTC_ETH_SCOPE)).willReturn(Optional.empty());
      var expected = CreationPause.createNew(BTC_ETH_SCOPE, ALICE_USER, SOME_REASON, SOME_ACTION_CLOCK)
        .creationPause();
      var action = OperatorAction.record(ALICE_USER, OperatorActionType.PAUSE_CREATION, BTC_ETH_SCOPE.subject(),
        SOME_REASON, SOME_ACTION_CLOCK);

      // when
      handler.pause(BTC_ETH_SCOPE, ALICE_USER, SOME_REASON);

      // then
      then(pauses).should().save(argThatIsEqualIgnoringTimestampsAnd(expected, "id", "publicId"));
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(action, "id", "publicId"));
    }

    @Test
    void shouldPauseAgainAResumedScope() {
      // given
      var resumed = resumedCreation(CreationScope.ALL);
      given(pauses.findByScope(CreationScope.ALL)).willReturn(Optional.of(resumed));
      var expected = resumed.pause(BOB_USER, SOME_REASON, SOME_ACTION_CLOCK).creationPause();
      var action = OperatorAction.record(BOB_USER, OperatorActionType.PAUSE_CREATION, CreationScope.ALL.subject(),
        SOME_REASON, SOME_ACTION_CLOCK);

      // when
      handler.pause(CreationScope.ALL, BOB_USER, SOME_REASON);

      // then
      then(pauses).should().save(expected);
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(action, "id", "publicId"));
    }

    @Test
    void shouldLeaveAPausedScopeAloneAndRecordNothing() {
      // given
      given(pauses.findByScope(BTC_ETH_SCOPE)).willReturn(Optional.of(pausedCreation(BTC_ETH_SCOPE)));

      // when
      handler.pause(BTC_ETH_SCOPE, BOB_USER, "Again");

      // then
      then(pauses).should().findByScope(BTC_ETH_SCOPE);
      then(pauses).shouldHaveNoMoreInteractions();
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldRecordNothingWhenAnotherChangeWasKeptFirst() {
      // given
      given(pauses.findByScope(BTC_ETH_SCOPE)).willReturn(Optional.empty());
      var expected = CreationPause.createNew(BTC_ETH_SCOPE, ALICE_USER, SOME_REASON, SOME_ACTION_CLOCK)
        .creationPause();
      var conflict = ConcurrentChangeException.ofCreationPause("BTC-ETH", new IllegalStateException("duplicate"));
      given(pauses.save(argThatIsEqualIgnoringTimestampsAnd(expected, "id", "publicId"))).willThrow(conflict);

      // when / then
      assertThatThrownBy(() -> handler.pause(BTC_ETH_SCOPE, ALICE_USER, SOME_REASON))
        .isSameAs(conflict);
      then(actions).shouldHaveNoInteractions();
    }
  }

  @Nested
  class WhenResuming {

    @Test
    void shouldResumeAPausedScopeAndRecordTheAction() {
      // given
      var paused = pausedCreation(BTC_ETH_SCOPE);
      given(pauses.findByScope(BTC_ETH_SCOPE)).willReturn(Optional.of(paused));
      var expected = paused.resume(BOB_USER, RESUME_REASON, SOME_ACTION_CLOCK).creationPause();
      var action = OperatorAction.record(BOB_USER, OperatorActionType.RESUME_CREATION, BTC_ETH_SCOPE.subject(),
        RESUME_REASON, SOME_ACTION_CLOCK);

      // when
      handler.resume(BTC_ETH_SCOPE, BOB_USER, RESUME_REASON);

      // then
      then(pauses).should().save(expected);
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(action, "id", "publicId"));
    }

    @Test
    void shouldLeaveAResumedScopeAloneAndRecordNothing() {
      // given
      given(pauses.findByScope(BTC_ETH_SCOPE)).willReturn(Optional.of(resumedCreation(BTC_ETH_SCOPE)));

      // when
      handler.resume(BTC_ETH_SCOPE, BOB_USER, RESUME_REASON);

      // then
      then(pauses).should().findByScope(BTC_ETH_SCOPE);
      then(pauses).shouldHaveNoMoreInteractions();
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldLeaveAScopeNeverPausedAloneAndRecordNothing() {
      // given
      given(pauses.findByScope(BTC_ETH_SCOPE)).willReturn(Optional.empty());

      // when
      handler.resume(BTC_ETH_SCOPE, BOB_USER, RESUME_REASON);

      // then
      then(pauses).should().findByScope(BTC_ETH_SCOPE);
      then(pauses).shouldHaveNoMoreInteractions();
      then(actions).shouldHaveNoInteractions();
    }
  }
}
