package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestampsAnd;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_ADDRESS_COOLDOWN;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_END_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_START_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.expiredCoolingExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.EXTRA_DEPOSIT_MINIMUMS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_DEPOSIT_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.createdExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.SOME_COOLDOWN_REVIEW_REASON;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownReview;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownScreeningReference;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withConfirmingExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withHeldCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMovedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withPostedExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withReopenedExtraDepositPosted;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreenedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.wrongAssetSeen;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.OTHER_HELD_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_REASON;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_REFUSAL;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_RELEASE;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingClaimedExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingHeldExchange;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPostedExchange;
import static com.cryptoswap.exchange.test.fixtures.OperatorActionFixtures.SOME_ACTION_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_USER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RECOVERY_KEY;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RECOVERY_REASON;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_REFUND_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETRY_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.SOME_RETURN_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RecoveryFixtures.orderFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_OPERATOR_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_ADDRESS_ORDER;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.operatorRefundAddressGivenExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundAddressMissingExchange;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundingExchange;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_RELEASE_ORDER;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.SOME_REVIEW_REASON;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewOrder;
import static com.cryptoswap.exchange.test.fixtures.ReviewFixtures.reviewReleasedExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.heldExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingFailedExchange;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRefusedExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.cryptoswap.exchange.domain.EventPublisher;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.ConcurrentChangeException;
import com.cryptoswap.exchange.domain.exceptions.ExchangeNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotActionableException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositNotFoundException;
import com.cryptoswap.exchange.domain.exceptions.ExtraDepositRetryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.HeldRefundAddressNotOpenException;
import com.cryptoswap.exchange.domain.exceptions.IdempotencyException;
import com.cryptoswap.exchange.domain.exceptions.RecoveryNotOfferedException;
import com.cryptoswap.exchange.domain.exceptions.RefundAddressNotSettableException;
import com.cryptoswap.exchange.domain.exceptions.ReviewNotOpenException;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrder;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundFeeQuote;
import com.cryptoswap.exchange.domain.exchange.model.core.ReviewOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositChanged;
import com.cryptoswap.exchange.domain.exchange.model.events.ExtraDepositPostingRequested;
import com.cryptoswap.exchange.domain.exchange.model.events.RecoveryOrdered;
import com.cryptoswap.exchange.domain.exchange.model.events.RefundAddressGiven;
import com.cryptoswap.exchange.domain.exchange.model.events.ReviewDecided;
import com.cryptoswap.exchange.domain.exchange.model.ledger.EntrySide;
import com.cryptoswap.exchange.domain.exchange.model.ledger.LedgerAccount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.operatoraction.OperatorActionRepository;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorAction;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionSubject;
import com.cryptoswap.exchange.domain.operatoraction.model.core.OperatorActionType;
import com.cryptoswap.exchange.domain.operatoraction.model.core.SubjectType;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExchangeOperatorCommandHandlerTest {

  private static final OperatorAction SET_BY_ALICE = OperatorAction.record(ALICE_USER,
    OperatorActionType.SET_REFUND_ADDRESS, new OperatorActionSubject(SubjectType.EXCHANGE, SOME_EXCHANGE_ID.toString()),
    SOME_OPERATOR_REFUND_REASON, SOME_ACTION_CLOCK);

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private OperatorActionRepository actions;
  @Mock
  private EventPublisher<StateChangedEvent> publisher;

  private ExchangeOperatorCommandHandler handler;

  @BeforeEach
  void createHandler() {
    handler = new ExchangeOperatorCommandHandler(exchanges, actions, publisher, new ExchangeStateUpdater(),
      SOME_ACTION_CLOCK);
  }

  @Test
  void shouldAnswerTheExchangeWithTheOperatorsRefundAddress() {
    // given
    var pending = refundAddressMissingExchange();
    var expected = pending.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(exchanges.save(expected)).willReturn(expected);

    // when
    var actual = handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldTellTheWorkflowAndRecordTheActionForAnExchangeWaitingForAnAddress() {
    // given
    var pending = refundAddressMissingExchange();
    var set = pending.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(pending));
    given(exchanges.save(set)).willReturn(set);

    // when
    handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    then(publisher).should().publish(new RefundAddressGiven(SOME_EXCHANGE_ID));
    then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(SET_BY_ALICE, "id", "publicId"));
  }

  @Test
  void shouldRecordTheActionAndPublishNothingBeforeARefundIsDue() {
    // given
    var created = createdExchange();
    var set = created.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(created));
    given(exchanges.save(set)).willReturn(set);

    // when
    handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    then(publisher).shouldHaveNoInteractions();
    then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(SET_BY_ALICE, "id", "publicId"));
  }

  @Test
  void shouldAnswerAReplayFoundInTheTransactionWithTheExchangeAsItIs() {
    // given
    var set = operatorRefundAddressGivenExchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(set));

    // when
    var actual = handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    assertThat(actual).isEqualTo(set);
  }

  @Test
  void shouldWriteNothingForAReplay() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(operatorRefundAddressGivenExchange()));

    // when
    handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    then(exchanges).shouldHaveNoMoreInteractions();
    then(actions).shouldHaveNoInteractions();
    then(publisher).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnAddressOnceTheRefundIsRequestedMeanwhile() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refundingExchange()));

    // when / then
    assertThatThrownBy(() -> handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER))
      .isInstanceOf(RefundAddressNotSettableException.class)
      .hasMessage("Exchange %s takes no Refund Address now".formatted(SOME_EXCHANGE_ID));
    then(actions).shouldHaveNoInteractions();
  }

  @Test
  void shouldRefuseAnExchangeNoOneHas() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER))
      .isInstanceOf(ExchangeNotFoundException.class)
      .hasMessage("No Exchange has the Exchange ID %s".formatted(SOME_EXCHANGE_ID));
  }

  @Nested
  class ReviewDecisionTests {

    @ParameterizedTest
    @EnumSource(ReviewOutcome.class)
    void shouldMoveTheHeldExchangePublishTheDecisionAndRecordTheAction(ReviewOutcome outcome) {
      // given
      var held = heldExchange();
      var order = reviewOrder(outcome);
      var decided = held.decideReview(order, SOME_ACTION_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
      given(exchanges.save(decided)).willReturn(decided);

      // when
      var actual = handler.decideReview(SOME_EXCHANGE_ID, order, ALICE_USER);

      // then
      assertThat(actual).isEqualTo(decided);
      InOrder inOrder = Mockito.inOrder(exchanges, publisher, actions);
      then(exchanges).should(inOrder).save(decided);
      then(publisher).should(inOrder).publish(new ReviewDecided(SOME_EXCHANGE_ID));
      then(actions).should(inOrder).save(argThatIsEqualIgnoringTimestampsAnd(
        OperatorAction.record(ALICE_USER, outcome == ReviewOutcome.RELEASE
          ? OperatorActionType.RELEASE_FROM_REVIEW
          : OperatorActionType.REFUND_FROM_REVIEW,
          new OperatorActionSubject(SubjectType.EXCHANGE,
            SOME_EXCHANGE_ID.toString()),
          SOME_REVIEW_REASON, SOME_ACTION_CLOCK),
        "id", "publicId"));
    }

    @Test
    void shouldWriteNothingWhenTheSameDecisionIsMadeAgain() {
      // given
      var released = reviewReleasedExchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(released));

      // when
      var actual = handler.decideReview(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER);

      // then
      assertThat(actual).isEqualTo(released);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(actions).shouldHaveNoInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseADecisionOnAnExchangeNotHeld() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));

      // when / then
      assertThatThrownBy(() -> handler.decideReview(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER))
        .isInstanceOf(ReviewNotOpenException.class);
      then(actions).shouldHaveNoInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldLetAFailedActionRecordThroughSoTheChangeRollsBack() {
      // given
      var held = heldExchange();
      var decided = held.decideReview(SOME_RELEASE_ORDER, SOME_ACTION_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
      given(exchanges.save(decided)).willReturn(decided);
      given(actions.save(argThatIsEqualIgnoringTimestampsAnd(OperatorAction.record(ALICE_USER,
        OperatorActionType.RELEASE_FROM_REVIEW, new OperatorActionSubject(SubjectType.EXCHANGE,
          SOME_EXCHANGE_ID.toString()),
        SOME_REVIEW_REASON, SOME_ACTION_CLOCK), "id", "publicId")))
        .willThrow(new IllegalStateException("db down"));

      // when / then
      assertThatThrownBy(() -> handler.decideReview(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("db down");
    }

    @Test
    void shouldRefuseADecisionOnAnExchangeNoOneHas() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.decideReview(SOME_EXCHANGE_ID, SOME_RELEASE_ORDER, ALICE_USER))
        .isInstanceOf(ExchangeNotFoundException.class);
    }
  }

  @Nested
  class RecoveryOrderTests {

    @Test
    void shouldRecordARetryPublishItAndRecordTheActionWithTheKey() {
      // given
      var stopped = sweepPostingFailedExchange();
      var ordered = stopped.orderRecovery(SOME_RETRY_ORDER, SOME_ACTION_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(stopped));
      given(exchanges.save(ordered)).willReturn(ordered);

      // when
      var actual = handler.orderRecovery(SOME_EXCHANGE_ID, SOME_RETRY_ORDER, ALICE_USER);

      // then
      assertThat(actual).isEqualTo(ordered);
      InOrder inOrder = Mockito.inOrder(exchanges, publisher, actions);
      then(exchanges).should(inOrder).save(ordered);
      then(publisher).should(inOrder).publish(new RecoveryOrdered(SOME_EXCHANGE_ID));
      then(actions).should(inOrder).save(argThatIsEqualIgnoringTimestampsAnd(OperatorAction.keyed(ALICE_USER,
        OperatorActionType.RETRY_STEP, new OperatorActionSubject(SubjectType.EXCHANGE, SOME_EXCHANGE_ID.toString()),
        SOME_RECOVERY_REASON, SOME_RECOVERY_KEY, SOME_ACTION_CLOCK), "id", "publicId"));
    }

    @Test
    void shouldRecordAReturnFromTheVenue() {
      // given
      var stopped = orderFailedExchange();
      var ordered = stopped.orderRecovery(SOME_RETURN_ORDER, SOME_ACTION_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(stopped));
      given(exchanges.save(ordered)).willReturn(ordered);

      // when
      handler.orderRecovery(SOME_EXCHANGE_ID, SOME_RETURN_ORDER, ALICE_USER);

      // then
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(OperatorAction.keyed(ALICE_USER,
        OperatorActionType.RETURN_FROM_VENUE, new OperatorActionSubject(SubjectType.EXCHANGE,
          SOME_EXCHANGE_ID.toString()),
        SOME_RECOVERY_REASON, SOME_RECOVERY_KEY, SOME_ACTION_CLOCK), "id",
        "publicId"));
    }

    @Test
    void shouldRecordARefundFromCustody() {
      // given
      var stopped = sweepRefusedExchange();
      var ordered = stopped.orderRecovery(SOME_REFUND_ORDER, SOME_ACTION_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(stopped));
      given(exchanges.save(ordered)).willReturn(ordered);

      // when
      handler.orderRecovery(SOME_EXCHANGE_ID, SOME_REFUND_ORDER, ALICE_USER);

      // then
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(OperatorAction.keyed(ALICE_USER,
        OperatorActionType.REFUND_FROM_CUSTODY, new OperatorActionSubject(SubjectType.EXCHANGE,
          SOME_EXCHANGE_ID.toString()),
        SOME_RECOVERY_REASON, SOME_RECOVERY_KEY, SOME_ACTION_CLOCK), "id",
        "publicId"));
    }

    @Test
    void shouldWriteNothingWhenTheSameOrderIsGivenAgain() {
      // given
      var ordered = sweepPostingFailedExchange().orderRecovery(SOME_RETRY_ORDER, SOME_ACTION_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(ordered));

      // when
      var actual = handler.orderRecovery(SOME_EXCHANGE_ID, SOME_RETRY_ORDER, ALICE_USER);

      // then
      assertThat(actual).isEqualTo(ordered);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(actions).shouldHaveNoInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseAnOrderThatIsNotOffered() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));

      // when / then
      assertThatThrownBy(() -> handler.orderRecovery(SOME_EXCHANGE_ID, SOME_RETRY_ORDER, ALICE_USER))
        .isInstanceOf(RecoveryNotOfferedException.class);
      then(actions).shouldHaveNoInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldLetAFailedActionRecordThroughSoTheOrderRollsBack() {
      // given
      var stopped = sweepPostingFailedExchange();
      var ordered = stopped.orderRecovery(SOME_RETRY_ORDER, SOME_ACTION_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(stopped));
      given(exchanges.save(ordered)).willReturn(ordered);
      given(actions.save(argThatIsEqualIgnoringTimestampsAnd(OperatorAction.keyed(ALICE_USER,
        OperatorActionType.RETRY_STEP, new OperatorActionSubject(SubjectType.EXCHANGE, SOME_EXCHANGE_ID.toString()),
        SOME_RECOVERY_REASON, SOME_RECOVERY_KEY, SOME_ACTION_CLOCK), "id", "publicId")))
        .willThrow(new IllegalStateException("db down"));

      // when / then
      assertThatThrownBy(() -> handler.orderRecovery(SOME_EXCHANGE_ID, SOME_RETRY_ORDER, ALICE_USER))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("db down");
    }

    @Test
    void shouldRefuseAnOrderOnAnExchangeNoOneHas() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.orderRecovery(SOME_EXCHANGE_ID, SOME_RETRY_ORDER, ALICE_USER))
        .isInstanceOf(ExchangeNotFoundException.class);
    }
  }

  @Nested
  class HeldRefundAddressTests {

    @Test
    void shouldReleaseTheAddressTellTheWorkflowAndRecordTheActionWithTheKey() {
      // given
      var held = holdingHeldExchange();
      var released = held.decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
      given(exchanges.save(released)).willReturn(released);

      // when
      handler.decideHeldRefundAddress(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE, ALICE_USER);

      // then
      InOrder inOrder = Mockito.inOrder(exchanges, publisher, actions);
      then(exchanges).should(inOrder).save(released);
      then(publisher).should(inOrder).publish(new RefundAddressGiven(SOME_EXCHANGE_ID));
      then(actions).should(inOrder).save(argThatIsEqualIgnoringTimestampsAnd(OperatorAction.keyed(ALICE_USER,
        OperatorActionType.RELEASE_HELD_REFUND_ADDRESS, new OperatorActionSubject(SubjectType.EXCHANGE,
          SOME_EXCHANGE_ID.toString()),
        SOME_HELD_ADDRESS_REASON, SOME_HELD_ADDRESS_KEY, SOME_ACTION_CLOCK),
        "id", "publicId"));
    }

    @Test
    void shouldAnswerTheExchangeWithTheReleasedAddress() {
      // given
      var held = holdingHeldExchange();
      var released = held.decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
      given(exchanges.save(released)).willReturn(released);

      // when
      var actual = handler.decideHeldRefundAddress(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE, ALICE_USER);

      // then
      assertThat(actual).isEqualTo(released);
    }

    @Test
    void shouldRefuseTheAddressPublishNothingAndRecordTheAction() {
      // given
      var held = holdingHeldExchange();
      var refused = held.decideHeldRefundAddress(SOME_HELD_ADDRESS_REFUSAL).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
      given(exchanges.save(refused)).willReturn(refused);

      // when
      handler.decideHeldRefundAddress(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_REFUSAL, ALICE_USER);

      // then
      then(publisher).shouldHaveNoInteractions();
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(OperatorAction.keyed(ALICE_USER,
        OperatorActionType.REFUSE_HELD_REFUND_ADDRESS, new OperatorActionSubject(SubjectType.EXCHANGE,
          SOME_EXCHANGE_ID.toString()),
        SOME_HELD_ADDRESS_REFUSAL.reason(), OTHER_HELD_ADDRESS_KEY,
        SOME_ACTION_CLOCK), "id", "publicId"));
    }

    @Test
    void shouldWriteNothingWhenTheSameDecisionIsMadeAgain() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingClaimedExchange()));

      // when
      handler.decideHeldRefundAddress(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE, ALICE_USER);

      // then
      then(exchanges).shouldHaveNoMoreInteractions();
      then(actions).shouldHaveNoInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerAReplayWithTheExchangeAsItIs() {
      // given
      var claimed = holdingClaimedExchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(claimed));

      // when
      var actual = handler.decideHeldRefundAddress(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE, ALICE_USER);

      // then
      assertThat(actual).isEqualTo(claimed);
    }

    @Test
    void shouldRefuseADecisionWithNoAddressHeld() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(holdingPostedExchange()));

      // when / then
      assertThatThrownBy(() -> handler.decideHeldRefundAddress(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE,
        ALICE_USER))
        .isInstanceOf(HeldRefundAddressNotOpenException.class);
      then(actions).shouldHaveNoInteractions();
      then(publisher).shouldHaveNoInteractions();
    }

    @Test
    void shouldLetAFailedActionRecordThroughSoTheDecisionRollsBack() {
      // given
      var held = holdingHeldExchange();
      var released = held.decideHeldRefundAddress(SOME_HELD_ADDRESS_RELEASE).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
      given(exchanges.save(released)).willReturn(released);
      given(actions.save(argThatIsEqualIgnoringTimestampsAnd(OperatorAction.keyed(ALICE_USER,
        OperatorActionType.RELEASE_HELD_REFUND_ADDRESS, new OperatorActionSubject(SubjectType.EXCHANGE,
          SOME_EXCHANGE_ID.toString()),
        SOME_HELD_ADDRESS_REASON, SOME_HELD_ADDRESS_KEY, SOME_ACTION_CLOCK),
        "id", "publicId")))
        .willThrow(new IllegalStateException("db down"));

      // when / then
      assertThatThrownBy(() -> handler.decideHeldRefundAddress(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE,
        ALICE_USER))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("db down");
    }

    @Test
    void shouldRefuseADecisionOnAnExchangeNoOneHas() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.empty());

      // when / then
      assertThatThrownBy(() -> handler.decideHeldRefundAddress(SOME_EXCHANGE_ID, SOME_HELD_ADDRESS_RELEASE,
        ALICE_USER))
        .isInstanceOf(ExchangeNotFoundException.class);
    }
  }

  @Nested
  class ExtraDepositOrders {

    private static final String KEY = "6c1f2a8e-0d4b-4e7a-9b3c-5f8d2e1a7c40";
    private static final String REASON = "Guest asked for it back";

    private static ExtraDepositOrder order(ExtraDepositOrderKind kind, String reason) {
      return new ExtraDepositOrder(kind, KEY, kind == ExtraDepositOrderKind.RETURN ? "0xdestination" : null, reason,
        ALICE, kind == ExtraDepositOrderKind.RETURN ? cryptoAmount("0.001", Asset.ETH) : null,
        SOME_ACTION_CLOCK.instant(), false);
    }

    private static UUID depositIdOf(Exchange exchange) {
      return exchange.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
    }

    @Test
    void shouldRecordTheCloseSignalTheWorkflowAndRecordTheAction() {
      // given
      var posted = withPostedExtraDeposit(createdExchange());
      var depositId = depositIdOf(posted);
      var close = order(ExtraDepositOrderKind.CLOSE, REASON);
      var expected = posted.orderExtraDeposit(depositId, close, SOME_DEPOSIT_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
      given(exchanges.save(expected)).willReturn(expected);
      var action = OperatorAction.keyed(ALICE_USER, OperatorActionType.CLOSE_EXTRA_DEPOSIT,
        new OperatorActionSubject(SubjectType.EXCHANGE, SOME_EXCHANGE_ID.toString()),
        "extra deposit %s: %s".formatted(depositId, REASON), KEY, SOME_ACTION_CLOCK);

      // when
      var actual = handler.orderExtraDeposit(SOME_EXCHANGE_ID, depositId, close, ALICE_USER);

      // then
      assertThat(actual).isEqualTo(expected);
      then(publisher).should().publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(action, "id", "publicId"));
    }

    @Test
    void shouldRecordAReturnAsItsOwnAction() {
      // given
      var posted = withPostedExtraDeposit(createdExchange());
      var depositId = depositIdOf(posted);
      var expected = posted
        .orderExtraDeposit(depositId, order(ExtraDepositOrderKind.RETURN, REASON), SOME_DEPOSIT_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      handler.orderExtraDeposit(SOME_EXCHANGE_ID, depositId, order(ExtraDepositOrderKind.RETURN, REASON), ALICE_USER);

      // then
      then(actions).should().save(argThat(action -> action.action() == OperatorActionType.RETURN_EXTRA_DEPOSIT));
      then(publisher).should().publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
    }

    @Test
    void shouldWriteNothingWhenTheSameOrderIsSentAgain() {
      // given
      var posted = withPostedExtraDeposit(createdExchange());
      var depositId = depositIdOf(posted);
      var closed = posted.orderExtraDeposit(depositId, order(ExtraDepositOrderKind.CLOSE, REASON), SOME_DEPOSIT_CLOCK)
        .exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(closed));

      // when
      var actual = handler.orderExtraDeposit(SOME_EXCHANGE_ID, depositId, order(ExtraDepositOrderKind.CLOSE, REASON),
        ALICE_USER);

      // then
      assertThat(actual).isEqualTo(closed);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(publisher).shouldHaveNoInteractions();
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseTheSameKeyForAnotherOrder() {
      // given
      var posted = withPostedExtraDeposit(createdExchange());
      var depositId = depositIdOf(posted);
      var closed = posted.orderExtraDeposit(depositId, order(ExtraDepositOrderKind.CLOSE, REASON), SOME_DEPOSIT_CLOCK)
        .exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(closed));

      // when / then
      assertThatThrownBy(() -> handler.orderExtraDeposit(SOME_EXCHANGE_ID, depositId,
        order(ExtraDepositOrderKind.CLOSE, "Another reason"), ALICE_USER))
        .isInstanceOf(IdempotencyException.class);
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseTheKeyOfAnotherExtraDepositsOrderOnTheSameExchange() {
      // given
      var posted = withPostedExtraDeposit(createdExchange());
      var closed = posted
        .orderExtraDeposit(depositIdOf(posted), order(ExtraDepositOrderKind.CLOSE, REASON), SOME_DEPOSIT_CLOCK)
        .exchange();
      var other = new SeenDeposit("transfer-other", EXTRA_TRANSACTION_HASH, cryptoAmount("0.5", Asset.ETH), 0);
      var twoRecords = new ExchangeStateUpdater().apply(closed, closed.depositSteps(other, REQUIRED_CONFIRMATIONS,
        EXTRA_DEPOSIT_MINIMUMS, SOME_DEPOSIT_CLOCK)).getLast().exchange();
      var otherId = twoRecords.requireExtraDeposit("transfer-other").publicId();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(twoRecords));

      // when / then
      assertThatThrownBy(() -> handler.orderExtraDeposit(SOME_EXCHANGE_ID, otherId,
        order(ExtraDepositOrderKind.CLOSE, REASON), ALICE_USER))
        .isInstanceOf(IdempotencyException.class);
      then(exchanges).should(never()).save(any());
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseToCloseARecordStillConfirming() {
      // given
      var confirming = withConfirmingExtraDeposit(createdExchange());
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));

      // when / then
      assertThatThrownBy(() -> handler.orderExtraDeposit(SOME_EXCHANGE_ID, depositIdOf(confirming),
        order(ExtraDepositOrderKind.CLOSE, REASON), ALICE_USER))
        .isInstanceOf(ExtraDepositNotActionableException.class);
      then(publisher).shouldHaveNoInteractions();
      then(actions).shouldHaveNoInteractions();
    }

    private ExchangeOperatorCommandHandler handlerAt(Clock clock) {
      return new ExchangeOperatorCommandHandler(exchanges, actions, publisher, new ExchangeStateUpdater(), clock);
    }

    @Test
    void shouldRefuseToCloseAConfirmingRecordBeforeTheCooldownHasEnded() {
      // given
      var confirming = withConfirmingExtraDeposit(finishedCoolingExchange());
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));

      // when / then
      assertThatThrownBy(() -> handlerAt(SOME_COOLDOWN_START_CLOCK).orderExtraDeposit(SOME_EXCHANGE_ID,
        depositIdOf(confirming), order(ExtraDepositOrderKind.CLOSE, REASON), ALICE_USER))
        .isInstanceOf(ExtraDepositNotActionableException.class);
      then(exchanges).should(never()).save(any());
      then(publisher).shouldHaveNoInteractions();
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldRecordTheCloseOfAConfirmingRecordOnceTheCooldownHasEnded() {
      // given
      var confirming = withConfirmingExtraDeposit(finishedCoolingExchange());
      var depositId = depositIdOf(confirming);
      var close = order(ExtraDepositOrderKind.CLOSE, REASON);
      var expected = confirming.orderExtraDeposit(depositId, close, SOME_COOLDOWN_END_CLOCK).exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(confirming));
      given(exchanges.save(expected)).willReturn(expected);

      // when
      handlerAt(SOME_COOLDOWN_END_CLOCK).orderExtraDeposit(SOME_EXCHANGE_ID, depositId, close, ALICE_USER);

      // then
      then(publisher).should().publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
      then(actions).should().save(argThat(action -> action.action() == OperatorActionType.CLOSE_EXTRA_DEPOSIT));
    }

    @Test
    void shouldRetryTheRefusedPostingOfAReopenedRecordInTheRequest() {
      // given
      var refused = withReopenedExtraDepositPosted(finishedCoolingExchange(), PostingOutcome.REFUSED);
      var depositId = depositIdOf(refused);
      var retry = order(ExtraDepositOrderKind.RETRY, REASON);
      var amount = wrongAssetSeen(12).amount();
      var posting = new ExtraDepositPostingRequested(SOME_EXCHANGE_ID, SOME_EXCHANGE_ID + ":X"
        + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID) + ":DEPOSIT:2", ExtraDeposit.DEPOSIT_RECEIVED,
        List.of(
          new PostingEntry(LedgerAccount.CUSTODY, EntrySide.DEBIT, amount),
          new PostingEntry(LedgerAccount.OWED_TO_GUESTS, EntrySide.CREDIT, amount)));
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(refused));
      given(exchanges.save(any())).willAnswer(invocation -> invocation.getArgument(0));

      // when
      var actual = handler.orderExtraDeposit(SOME_EXCHANGE_ID, depositId, retry, ALICE_USER);

      // then
      assertThat(actual.requireExtraDeposit(EXTRA_TRANSFER_ID).getCurrentState())
        .isEqualTo(ExtraDeposit.Status.DEPOSIT_POSTING_TRIGGERED);
      then(publisher).should().publish(posting);
      then(actions).should()
        .save(argThat(action -> action.action() == OperatorActionType.RETRY_EXTRA_DEPOSIT_STEP));
    }

    @Test
    void shouldRefuseARetryWithNothingToRetry() {
      // given
      var posted = withPostedExtraDeposit(createdExchange());
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(posted));

      // when / then
      assertThatThrownBy(() -> handler.orderExtraDeposit(SOME_EXCHANGE_ID, depositIdOf(posted),
        order(ExtraDepositOrderKind.RETRY, REASON), ALICE_USER))
        .isInstanceOf(ExtraDepositRetryNotOfferedException.class);
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerNotFoundForAnotherDeposit() {
      // given
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(createdExchange()));
      var unknown = UUID.fromString("0f9e8d7c-6b5a-4940-8a3b-2c1d0e9f8a7b");

      // when / then
      assertThatThrownBy(() -> handler.orderExtraDeposit(SOME_EXCHANGE_ID, unknown,
        order(ExtraDepositOrderKind.CLOSE, REASON), ALICE_USER))
        .isInstanceOf(ExtraDepositNotFoundException.class);
    }
  }

  @Nested
  class CooldownDepositReviews {

    private static final String KEY = "8a4f3b5c-6d7e-4f8a-9b0c-1d2e3f4a5b6c";

    private static CooldownReviewAction refund(Exchange held) {
      return cooldownReview(CooldownReviewAction.Kind.REFUND, KEY, cooldownScreeningReference(held), false,
        SOME_ACTION_CLOCK);
    }

    @Test
    void shouldApplyTheDecisionSignalTheWorkflowAndRecordTheAction() {
      // given
      var held = withHeldCooldownDeposit(finishedCoolingExchange(), ScreeningDecision.HOLD);
      var depositId = held.requireExtraDeposit(EXTRA_TRANSFER_ID).publicId();
      var expected = new ExchangeStateUpdater().apply(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        refund(held), SOME_ACTION_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));
      given(exchanges.save(expected)).willReturn(expected);
      var action = OperatorAction.keyed(ALICE_USER, OperatorActionType.REFUND_COOLDOWN_DEPOSIT,
        new OperatorActionSubject(SubjectType.EXCHANGE, SOME_EXCHANGE_ID.toString()),
        "extra deposit %s: %s".formatted(depositId, SOME_COOLDOWN_REVIEW_REASON), KEY, SOME_ACTION_CLOCK);

      // when
      handler.reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, refund(held), ALICE_USER);

      // then
      then(exchanges).should().save(expected);
      then(publisher).should().publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
      then(actions).should().save(argThatIsEqualIgnoringTimestampsAnd(action, "id", "publicId"));
    }

    @Test
    void shouldWriteNothingWhenTheSameDecisionIsSentAgain() {
      // given
      var held = withHeldCooldownDeposit(finishedCoolingExchange(), ScreeningDecision.HOLD);
      var decided = new ExchangeStateUpdater().apply(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        refund(held), SOME_ACTION_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(decided));

      // when
      var actual = handler.reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, refund(held), ALICE_USER);

      // then
      assertThat(actual).isEqualTo(decided);
      then(exchanges).should().findByPublicId(SOME_EXCHANGE_ID);
      then(exchanges).shouldHaveNoMoreInteractions();
      then(publisher).shouldHaveNoInteractions();
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldRefuseTheKeyOfAnotherDecision() {
      // given
      var held = withHeldCooldownDeposit(finishedCoolingExchange(), ScreeningDecision.HOLD);
      var kept = new ExchangeStateUpdater().apply(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        cooldownReview(CooldownReviewAction.Kind.KEEP, KEY, cooldownScreeningReference(held), false,
          SOME_ACTION_CLOCK),
        SOME_ACTION_CLOCK)).getLast().exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(kept));

      // when / then
      assertThatThrownBy(() -> handler.reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, refund(held),
        ALICE_USER)).isInstanceOf(IdempotencyException.class);
      then(exchanges).should(never()).save(any());
    }

    @Test
    void shouldRefuseADecisionMadeOnAScreeningOlderThanTheLatestHold() {
      // given
      var held = withHeldCooldownDeposit(finishedCoolingExchange(), ScreeningDecision.HOLD);
      var updater = new ExchangeStateUpdater();
      var again = updater.apply(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
        cooldownReview(CooldownReviewAction.Kind.RESCREEN, "9b5a4c6d-7e8f-4a9b-8c1d-2e3f4a5b6c7d",
          cooldownScreeningReference(held), true, SOME_ACTION_CLOCK),
        SOME_ACTION_CLOCK)).getLast().exchange();
      var secondReference = again.requireExtraDeposit(EXTRA_TRANSFER_ID).awaitedReference().orElseThrow();
      var heldAgain = updater.apply(again, again.extraDepositScreenedSteps(EXTRA_TRANSFER_ID, secondReference,
        ScreeningDecision.HOLD, RefundFeeQuote.NOT_READ, SOME_ADDRESS_COOLDOWN, SOME_ACTION_CLOCK)).getLast()
        .exchange();
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(heldAgain));

      // when / then
      assertThatThrownBy(() -> handler.reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, refund(held),
        ALICE_USER)).isInstanceOf(ConcurrentChangeException.class);
      then(exchanges).should(never()).save(any());
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerAConcurrentChangeForADecisionOnARecordThatMovedSinceItWasRead() {
      // given
      var screened = withScreenedCooldownDeposit(finishedCoolingExchange());
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(screened));

      // when / then
      assertThatThrownBy(() -> handler.reviewCooldownDeposit(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, refund(screened),
        ALICE_USER)).isInstanceOf(ConcurrentChangeException.class);
      then(exchanges).should(never()).save(any());
      then(actions).shouldHaveNoInteractions();
    }

    @Test
    void shouldAnswerNotFoundForATransferWithNoCooldownDeposit() {
      // given
      var held = withHeldCooldownDeposit(finishedCoolingExchange(), ScreeningDecision.HOLD);
      given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(held));

      // when / then
      assertThatThrownBy(() -> handler.reviewCooldownDeposit(SOME_EXCHANGE_ID, "another-transfer", refund(held),
        ALICE_USER)).isInstanceOf(ExtraDepositNotFoundException.class);
    }
  }

  @Test
  void shouldTellADepositInTheHoldingWalletOfTheOperatorsRefundAddress() {
    // given
    var moved = withMovedCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());
    var set = moved.setRefundAddress(SOME_REFUND_ADDRESS_ORDER).exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(moved));
    given(exchanges.save(set)).willReturn(set);

    // when
    handler.setRefundAddress(SOME_EXCHANGE_ID, SOME_REFUND_ADDRESS_ORDER, ALICE_USER);

    // then
    then(publisher).should().publish(new ExtraDepositChanged(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID));
  }
}
