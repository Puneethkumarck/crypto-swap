package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REFUND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_RELEASE_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_KEY;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewReleasedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.heldExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.ReviewNotOpenException;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReviewDecisionServiceTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private ComplianceReviewRecorder complianceReviews;
  @Mock
  private ExchangeOperatorCommandHandler commandHandler;

  private ReviewDecisionService service;

  @BeforeEach
  void createService() {
    service = new ReviewDecisionService(exchanges, complianceReviews, commandHandler);
  }

  @Test
  void shouldRecordTheDecisionInComplianceServiceBeforeApplyingIt() {
    // given
    var released = reviewReleasedExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));
    given(commandHandler.decideReview(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER)).willReturn(released);

    // when
    var actual = service.decide(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(released);
    InOrder inOrder = Mockito.inOrder(complianceReviews, commandHandler);
    then(complianceReviews).should(inOrder).recordReviewDecision(SOME_EXCHANGE_ID, SOME_REVIEW_KEY,
      ReviewOutcome.RELEASE, ALICE_USER);
    then(commandHandler).should(inOrder).decideReview(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER);
  }

  @Test
  void shouldAnswerAReplayWithoutCallingAnyone() {
    // given
    var released = reviewReleasedExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(released));

    // when
    var actual = service.decide(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(released);
    then(complianceReviews).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseTheOtherDecisionUnderTheSameKey() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(reviewReleasedExchange()));

    // when / then
    assertThatThrownBy(() -> service.decide(SOME_EXCHANGE_ID, SOME_REFUND_ORDER, ALICE_USER))
      .isInstanceOf(IdempotencyException.class);
    then(complianceReviews).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnExchangeNotHeldBeforeCallingComplianceService() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));

    // when / then
    assertThatThrownBy(() -> service.decide(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER))
      .isInstanceOf(ReviewNotOpenException.class)
      .hasMessage("Exchange %s is not held for a review".formatted(SOME_EXCHANGE_ID));
    then(complianceReviews).shouldHaveNoInteractions();
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldLeaveTheExchangeAloneWhenComplianceServiceFails() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));
    willThrow(DependencyUnavailableException.of("compliance-service", 503, new IllegalStateException("down")))
      .given(complianceReviews)
      .recordReviewDecision(SOME_EXCHANGE_ID, SOME_REVIEW_KEY, ReviewOutcome.RELEASE, ALICE_USER);

    // when / then
    assertThatThrownBy(() -> service.decide(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER))
      .isInstanceOf(DependencyUnavailableException.class);
    then(commandHandler).shouldHaveNoInteractions();
  }

  @Test
  void shouldLetAConcurrentDecisionThrough() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldExchange()));
    willThrow(ConcurrentChangeException.ofExchange(SOME_EXCHANGE_ID, new IllegalStateException("version")))
      .given(commandHandler)
      .decideReview(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER);

    // when / then
    assertThatThrownBy(() -> service.decide(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER))
      .isInstanceOf(ConcurrentChangeException.class);
  }

  @Test
  void shouldRefuseAnExchangeNoOneHas() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> service.decide(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER))
      .isInstanceOf(ExchangeNotFoundException.class);
    then(complianceReviews).shouldHaveNoInteractions();
  }
}
