package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.OTHER_APPROVAL_KEY;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_ANSWER_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_ANSWER_TIME;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_APPROVAL_KEY;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.SOME_DEADLINE_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.approvedExchange;
import static com.cryptoswap.exchange.test.fixtures.ApprovalFixtures.awaitingApprovalExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_ACTION_SECRET;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN;
import static com.cryptoswap.exchange.test.fixtures.NoticeFixtures.SOME_ACTION_TOKEN_LIFETIME;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screenedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.exceptions.ActionSecretRefusedException;
import com.cryptoswap.exchange.domain.exceptions.ApprovalNotWantedException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalAnswer;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// The fixtures' Exchange in Awaiting Approval, answered a minute after its fresh Estimate drifted.
@ExtendWith(MockitoExtension.class)
class ApprovalServiceTest {

  private static final String WRONG_SECRET = "x".repeat(43);

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private ExchangeCommandHandler commandHandler;
  @Mock
  private ActionTokenRepository tokens;

  @ParameterizedTest
  @EnumSource(value = ApprovalAnswer.class, names = {"APPROVED", "DECLINED"})
  void shouldRecordTheAnswerWithTheExchangesSecret(ApprovalAnswer answer) {
    // given
    var answered = awaitingApprovalExchange().answerApproval(answer, SOME_APPROVAL_KEY, SOME_ANSWER_CLOCK).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaitingApprovalExchange()));
    given(commandHandler.answerApproval(SOME_EXCHANGE_ID, answer, SOME_APPROVAL_KEY)).willReturn(answered);

    // when
    var actual = serviceAt(SOME_ANSWER_CLOCK).answer(SOME_EXCHANGE_ID, answer, SOME_ACTION_SECRET, SOME_APPROVAL_KEY);

    // then
    assertThat(actual).isEqualTo(answered);
  }

  // An action token emailed to the Guest stands in for the secret (#41).
  @Test
  void shouldRecordTheAnswerWithOneOfTheExchangesActionTokens() {
    // given
    var awaiting = awaitingApprovalExchange();
    var answered = awaiting.answerApproval(ApprovalAnswer.APPROVED, SOME_APPROVAL_KEY, SOME_ANSWER_CLOCK).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaiting));
    given(tokens.hashesIssuedAfter(awaiting.id(), SOME_ANSWER_TIME.minus(SOME_ACTION_TOKEN_LIFETIME.duration())))
      .willReturn(List.of(SOME_ACTION_TOKEN.hash()));
    given(commandHandler.answerApproval(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, SOME_APPROVAL_KEY))
      .willReturn(answered);

    // when
    var actual = serviceAt(SOME_ANSWER_CLOCK).answer(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED,
      SOME_ACTION_TOKEN.value(), SOME_APPROVAL_KEY);

    // then
    assertThat(actual).isEqualTo(answered);
  }

  @Test
  void shouldRefuseAWrongSecretBeforeAnythingElse() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaitingApprovalExchange()));
    var service = serviceAt(SOME_ANSWER_CLOCK);

    // when / then
    assertThatThrownBy(() -> service.answer(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, WRONG_SECRET,
      SOME_APPROVAL_KEY))
      .isInstanceOf(ActionSecretRefusedException.class)
      .hasMessage("The action secret does not allow acting on Exchange %s".formatted(SOME_EXCHANGE_ID));
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAWrongSecretEvenWhenNoAnswerIsWanted() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    var service = serviceAt(SOME_ANSWER_CLOCK);

    // when / then
    assertThatThrownBy(() -> service.answer(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, WRONG_SECRET,
      SOME_APPROVAL_KEY))
      .isInstanceOf(ActionSecretRefusedException.class);
  }

  @Test
  void shouldAnswerARetryWithTheSameKeyAndAnswerWithTheExchangeAsItIs() {
    // given
    var approved = approvedExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(approved));

    // when
    var actual = serviceAt(SOME_DEADLINE_CLOCK).answer(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, SOME_ACTION_SECRET,
      SOME_APPROVAL_KEY);

    // then
    assertThat(actual).isEqualTo(approved);
  }

  @Test
  void shouldWriteNothingForARetryWithTheSameKeyAndAnswer() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(approvedExchange()));

    // when
    serviceAt(SOME_ANSWER_CLOCK).answer(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, SOME_ACTION_SECRET,
      SOME_APPROVAL_KEY);

    // then
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseTheSameKeyWithTheOtherAnswer() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(approvedExchange()));
    var service = serviceAt(SOME_ANSWER_CLOCK);

    // when / then
    assertThatThrownBy(() -> service.answer(SOME_EXCHANGE_ID, ApprovalAnswer.DECLINED, SOME_ACTION_SECRET,
      SOME_APPROVAL_KEY))
      .isInstanceOf(IdempotencyException.class)
      .hasMessage("The Idempotency-Key %s was already used for a different request".formatted(SOME_APPROVAL_KEY));
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnAnswerWhenNoneIsWanted() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screenedExchange()));
    var service = serviceAt(SOME_ANSWER_CLOCK);

    // when / then
    assertThatThrownBy(() -> service.answer(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, SOME_ACTION_SECRET,
      SOME_APPROVAL_KEY))
      .isInstanceOf(ApprovalNotWantedException.class)
      .hasMessage("Exchange %s waits for no answer to a new Estimate".formatted(SOME_EXCHANGE_ID));
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseASecondAnswerWithAnotherKey() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(approvedExchange()));
    var service = serviceAt(SOME_ANSWER_CLOCK);

    // when / then
    assertThatThrownBy(() -> service.answer(SOME_EXCHANGE_ID, ApprovalAnswer.DECLINED, SOME_ACTION_SECRET,
      OTHER_APPROVAL_KEY))
      .isInstanceOf(ApprovalNotWantedException.class);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnAnswerOnceTheDeadlineHasPassed() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(awaitingApprovalExchange()));
    var service = serviceAt(SOME_DEADLINE_CLOCK);

    // when / then
    assertThatThrownBy(() -> service.answer(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, SOME_ACTION_SECRET,
      SOME_APPROVAL_KEY))
      .isInstanceOf(ApprovalNotWantedException.class);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnUnknownExchange() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());
    var service = serviceAt(SOME_ANSWER_CLOCK);

    // when / then
    assertThatThrownBy(() -> service.answer(SOME_EXCHANGE_ID, ApprovalAnswer.APPROVED, SOME_ACTION_SECRET,
      SOME_APPROVAL_KEY))
      .isInstanceOf(ExchangeNotFoundException.class);
  }

  @Test
  void shouldRefuseATimeoutAsTheGuestsAnswer() {
    // given
    var service = serviceAt(SOME_ANSWER_CLOCK);

    // when / then
    assertThatThrownBy(() -> service.answer(SOME_EXCHANGE_ID, ApprovalAnswer.TIMED_OUT, SOME_ACTION_SECRET,
      SOME_APPROVAL_KEY))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A Guest approves or declines, got TIMED_OUT");
    then(exchanges).shouldHaveNoInteractions();
  }

  private ApprovalService serviceAt(Clock clock) {
    return new ApprovalService(exchanges, new ActionCredentials(tokens, SOME_ACTION_TOKEN_LIFETIME, clock),
      commandHandler, clock);
  }
}
