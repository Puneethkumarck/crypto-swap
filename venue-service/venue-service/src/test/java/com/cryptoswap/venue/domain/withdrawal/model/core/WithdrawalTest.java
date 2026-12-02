package com.cryptoswap.venue.domain.withdrawal.model.core;

import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.CLAIM;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.CLAIM_ENDED_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.FEE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.RECIPIENT_ADDRESS;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.REQUESTED_AT;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.REQUEST_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SETTLED_AT;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SETTLE_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SOME_FAILURE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.SOME_REFUSAL;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.TOO_LATE_CLOCK;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.TRANSACTION_HASH;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.VENUE_WITHDRAWAL_REFERENCE;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.WITHDRAW_ETH;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.aRequestWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.acceptedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.attemptedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.completedWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.newWithdrawal;
import static com.cryptoswap.venue.test.fixtures.WithdrawalFixtures.refusedWithdrawal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.common.model.UserDetails;
import com.cryptoswap.venue.domain.exceptions.WithdrawalRuleViolationException;
import com.cryptoswap.venue.domain.exceptions.WithdrawalStateMachineException;
import com.cryptoswap.venue.domain.statemachine.StateMachine.Transition;
import com.cryptoswap.venue.domain.withdrawal.model.WithdrawalChangeResult;
import com.cryptoswap.venue.domain.withdrawal.model.events.WithdrawalSettled;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WithdrawalTest {

  private static final StatusHistory TRIGGERED_AT_REQUEST = new StatusHistory(Withdrawal.Status.SEND_TRIGGERED,
    REQUESTED_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, null);
  private static final StatusHistory ACCEPTED_AT_REQUEST = new StatusHistory(
    Withdrawal.Status.CONFIRMATION_TRIGGERED, REQUESTED_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, null);

  private static CryptoAmount eth(String value) {
    return new CryptoAmount(new BigDecimal(value), Asset.ETH);
  }

  private static StatusHistory settledAs(Withdrawal.Status status, String reason) {
    return new StatusHistory(status, SETTLED_AT.atZone(ZoneOffset.UTC), UserDetails.SYSTEM_USER, reason);
  }

  @Test
  void shouldRecordANewWithdrawalBeingSentAndClaimedByItsDelivery() {
    // given
    var expected = Withdrawal.builder()
      .id(UUID.randomUUID())
      .publicId(UUID.randomUUID())
      .exchangeId(WITHDRAW_ETH.exchangeId())
      .idempotencyReference(WITHDRAW_ETH.idempotencyReference())
      .amount(eth("0.5"))
      .address(RECIPIENT_ADDRESS)
      .requestedAt(REQUESTED_AT)
      .claimedUntil(REQUESTED_AT.plus(CLAIM))
      .failedChecks(0)
      .statusHistory(List.of(TRIGGERED_AT_REQUEST))
      .build();

    // when
    var withdrawal = Withdrawal.createNew(WITHDRAW_ETH, REQUEST_CLOCK, CLAIM);

    // then
    assertThat(withdrawal).usingRecursiveComparison().ignoringFields("id", "publicId").isEqualTo(expected);
  }

  @Test
  void shouldAllowExactlyItsListedTransitions() {
    // when
    var transitions = Withdrawal.STATE_MACHINE.transitions();

    // then
    assertThat(transitions).containsExactlyInAnyOrder(
      new Transition<>(Withdrawal.Status.SEND_TRIGGERED, Withdrawal.Status.SEND_FAILED),
      new Transition<>(Withdrawal.Status.SEND_TRIGGERED, Withdrawal.Status.CONFIRMATION_TRIGGERED),
      new Transition<>(Withdrawal.Status.CONFIRMATION_TRIGGERED, Withdrawal.Status.CONFIRMATION_COMPLETED),
      new Transition<>(Withdrawal.Status.CONFIRMATION_TRIGGERED, Withdrawal.Status.CONFIRMATION_FAILED),
      new Transition<>(Withdrawal.Status.CONFIRMATION_TRIGGERED, Withdrawal.Status.CONFIRMATION_PARKED));
  }

  @ParameterizedTest
  @CsvSource({"SEND_TRIGGERED,PROCESSING", "SEND_FAILED,FAILED", "CONFIRMATION_TRIGGERED,PROCESSING",
    "CONFIRMATION_COMPLETED,COMPLETED", "CONFIRMATION_FAILED,FAILED", "CONFIRMATION_PARKED,PROCESSING"})
  void shouldMapEachStatusToOneExternalStatus(Withdrawal.Status status, Withdrawal.ExternalStatus external) {
    // when
    var mapped = status.external();

    // then
    assertThat(mapped).isEqualTo(external);
  }

  @ParameterizedTest
  @CsvSource({"PROCESSING,false", "COMPLETED,true", "FAILED,true"})
  void shouldMarkTheFinalExternalStatuses(Withdrawal.ExternalStatus status, boolean finalState) {
    // when
    var isFinal = status.isFinalState();

    // then
    assertThat(isFinal).isEqualTo(finalState);
  }

  @Test
  void shouldGiveTheOrderUnderItsPublicId() {
    // given
    var withdrawal = newWithdrawal();

    // when
    var order = withdrawal.order();

    // then
    assertThat(order).isEqualTo(new WithdrawalOrder(withdrawal.publicId().toString(), eth("0.5"), RECIPIENT_ADDRESS));
  }

  @Nested
  class WhenMatchingARequest {

    @Test
    void shouldMatchTheSameRequestWrittenWithAnotherScale() {
      // given
      var request = aRequestWithdrawal().amount(new CryptoAmount(new BigDecimal("0.500"), Asset.ETH)).build();

      // when
      var matches = newWithdrawal().matches(request);

      // then
      assertThat(matches).isTrue();
    }

    @Test
    void shouldNotMatchAnotherExchange() {
      // when
      var matches = newWithdrawal().matches(aRequestWithdrawal().exchangeId(UUID.randomUUID()).build());

      // then
      assertThat(matches).isFalse();
    }

    @Test
    void shouldNotMatchAnotherAmount() {
      // when
      var matches = newWithdrawal().matches(aRequestWithdrawal().amount(eth("0.6")).build());

      // then
      assertThat(matches).isFalse();
    }

    @Test
    void shouldNotMatchAnotherAsset() {
      // when
      var matches = newWithdrawal().matches(aRequestWithdrawal()
        .amount(new CryptoAmount(new BigDecimal("0.5"), Asset.BTC)).build());

      // then
      assertThat(matches).isFalse();
    }

    @Test
    void shouldNotMatchAnotherAddress() {
      // when
      var matches = newWithdrawal().matches(aRequestWithdrawal().address("0xother").build());

      // then
      assertThat(matches).isFalse();
    }
  }

  @Nested
  class WhenSending {

    @ParameterizedTest
    @CsvSource({"-1,true", "0,false"})
    void shouldBeClaimedUntilItsClaimEnds(long microsAfterTheClaim, boolean claimed) {
      // given
      var withdrawal = newWithdrawal();

      // when
      var isClaimed = withdrawal.isClaimedAt(REQUESTED_AT.plus(CLAIM).plusNanos(microsAfterTheClaim * 1000));

      // then
      assertThat(isClaimed).isEqualTo(claimed);
    }

    @Test
    void shouldKeepTheFirstAttemptsTimeAndClaimAgain() {
      // given
      var attempted = attemptedWithdrawal();

      // when
      var again = attempted.recordSendAttempt(CLAIM_ENDED_CLOCK, CLAIM).withdrawal();

      // then
      assertThat(again).isEqualTo(attempted.toBuilder()
        .claimedUntil(CLAIM_ENDED_CLOCK.instant().plus(CLAIM))
        .build());
    }

    @Test
    void shouldForgetTheAttemptAndTheClaim() {
      // given
      var attempted = attemptedWithdrawal();

      // when
      var forgotten = attempted.unclaim().withdrawal().forgetSendAttempt().withdrawal();

      // then
      assertThat(forgotten).isEqualTo(attempted.toBuilder().claimedUntil(null).sendAttemptedAt(null).build());
    }

    @ParameterizedTest
    @CsvSource({"-1,true", "0,false"})
    void shouldAllowAResendOnlyWithinTheHorizonOfTheFirstAttempt(long microsAfterTheHorizon, boolean allowed) {
      // given
      var attempted = attemptedWithdrawal();

      // when
      var mayResend = attempted.mayResendAt(TOO_LATE_CLOCK.instant().plusNanos(microsAfterTheHorizon * 1000));

      // then
      assertThat(mayResend).isEqualTo(allowed);
    }

    @Test
    void shouldAllowAFirstSendAtAnyTime() {
      // given
      var withdrawal = newWithdrawal();

      // when
      var maySend = withdrawal.mayResendAt(TOO_LATE_CLOCK.instant());

      // then
      assertThat(maySend).isTrue();
    }

    @Test
    void shouldAcceptItWithTheVenuesReferenceAndPublishNothing() {
      // given
      var attempted = attemptedWithdrawal();
      var expected = attempted.toBuilder()
        .venueWithdrawalReference(VENUE_WITHDRAWAL_REFERENCE)
        .claimedUntil(null)
        .statusHistory(List.of(TRIGGERED_AT_REQUEST, ACCEPTED_AT_REQUEST))
        .build();

      // when
      var result = attempted.accept(VENUE_WITHDRAWAL_REFERENCE, REQUEST_CLOCK);

      // then
      assertThat(result).isEqualTo(new WithdrawalChangeResult(expected, null));
    }

    @Test
    void shouldRefuseToAcceptAWithdrawalNeverSent() {
      // given
      var withdrawal = newWithdrawal();

      // when / then
      assertThatThrownBy(() -> withdrawal.accept(VENUE_WITHDRAWAL_REFERENCE, REQUEST_CLOCK))
        .isInstanceOf(WithdrawalRuleViolationException.class)
        .hasMessage("Withdrawal %s was never sent, so the Venue cannot have accepted it"
          .formatted(withdrawal.publicId()));
    }

    @Test
    void shouldFailARefusedSendAndPublishTheResult() {
      // given
      var attempted = attemptedWithdrawal();
      var expected = attempted.toBuilder()
        .failureReason(SOME_REFUSAL)
        .settledAt(SETTLED_AT)
        .claimedUntil(null)
        .statusHistory(List.of(TRIGGERED_AT_REQUEST, settledAs(Withdrawal.Status.SEND_FAILED, SOME_REFUSAL)))
        .build();

      // when
      var result = attempted.failSend(SOME_REFUSAL, SETTLE_CLOCK);

      // then
      assertThat(result).isEqualTo(new WithdrawalChangeResult(expected, new WithdrawalSettled(attempted.publicId(),
        attempted.exchangeId(), attempted.idempotencyReference(), eth("0.5"), RECIPIENT_ADDRESS, false, null, null,
        null, SOME_REFUSAL, SETTLED_AT)));
    }

    @Test
    void shouldRefuseAClaimOnceTheVenueAcceptedIt() {
      // given
      var accepted = acceptedWithdrawal();

      // when / then
      assertThatThrownBy(() -> accepted.claim(CLAIM_ENDED_CLOCK, CLAIM))
        .isInstanceOf(WithdrawalRuleViolationException.class)
        .hasMessage("Withdrawal %s is CONFIRMATION_TRIGGERED, not being sent".formatted(accepted.publicId()));
    }
  }

  @Nested
  class WhenConfirming {

    @Test
    void shouldCompleteItWithTheHashAndFeeAndPublishTheResult() {
      // given
      var accepted = acceptedWithdrawal();
      var expected = accepted.toBuilder()
        .transactionHash(TRANSACTION_HASH)
        .fee(eth("0.00123"))
        .settledAt(SETTLED_AT)
        .statusHistory(List.of(TRIGGERED_AT_REQUEST, ACCEPTED_AT_REQUEST,
          settledAs(Withdrawal.Status.CONFIRMATION_COMPLETED, null)))
        .build();

      // when
      var result = accepted.complete(TRANSACTION_HASH, FEE, SETTLE_CLOCK);

      // then
      assertThat(result).isEqualTo(new WithdrawalChangeResult(expected, new WithdrawalSettled(accepted.publicId(),
        accepted.exchangeId(), accepted.idempotencyReference(), eth("0.5"), RECIPIENT_ADDRESS, true,
        VENUE_WITHDRAWAL_REFERENCE, TRANSACTION_HASH, eth("0.00123"), null, SETTLED_AT)));
    }

    @Test
    void shouldRoundAFeeFinerThanTheAssetUp() {
      // given
      var accepted = Withdrawal.createNew(aRequestWithdrawal()
        .amount(new CryptoAmount(new BigDecimal("0.1"), Asset.BTC)).build(), REQUEST_CLOCK, CLAIM)
        .recordSendAttempt(REQUEST_CLOCK, CLAIM).withdrawal()
        .accept(VENUE_WITHDRAWAL_REFERENCE, REQUEST_CLOCK).withdrawal();

      // when
      var completed = accepted.complete(TRANSACTION_HASH, new BigDecimal("0.000000001"), SETTLE_CLOCK).withdrawal();

      // then
      assertThat(completed.fee()).isEqualTo(new CryptoAmount(new BigDecimal("0.00000001"), Asset.BTC));
    }

    @Test
    void shouldRefuseANegativeFee() {
      // given
      var accepted = acceptedWithdrawal();
      var fee = new BigDecimal("-0.1");

      // when / then
      assertThatThrownBy(() -> accepted.complete(TRANSACTION_HASH, fee, SETTLE_CLOCK))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("A withdrawal fee is not negative, got -0.1");
    }

    @Test
    void shouldFailItWhenTheVenueReportsItFailed() {
      // given
      var accepted = acceptedWithdrawal();

      // when
      var result = accepted.failConfirmation(SOME_FAILURE, SETTLE_CLOCK);

      // then
      assertThat(result).isEqualTo(new WithdrawalChangeResult(accepted.toBuilder()
        .failureReason(SOME_FAILURE)
        .settledAt(SETTLED_AT)
        .statusHistory(List.of(TRIGGERED_AT_REQUEST, ACCEPTED_AT_REQUEST,
          settledAs(Withdrawal.Status.CONFIRMATION_FAILED, SOME_FAILURE)))
        .build(),
        new WithdrawalSettled(accepted.publicId(), accepted.exchangeId(), accepted.idempotencyReference(),
          eth("0.5"), RECIPIENT_ADDRESS, false, VENUE_WITHDRAWAL_REFERENCE, null, null, SOME_FAILURE, SETTLED_AT)));
    }

    @Test
    void shouldCountAFailedCheckBelowTheLimit() {
      // given
      var accepted = acceptedWithdrawal();

      // when
      var result = accepted.recordFailedCheck(2, "no hash", SETTLE_CLOCK);

      // then
      assertThat(result).isEqualTo(new WithdrawalChangeResult(accepted.toBuilder().failedChecks(1).build(), null));
    }

    @Test
    void shouldParkItAtTheLimitAndPublishNothing() {
      // given
      var accepted = acceptedWithdrawal().recordFailedCheck(2, "no hash", SETTLE_CLOCK).withdrawal();

      // when
      var result = accepted.recordFailedCheck(2, "no hash", SETTLE_CLOCK);

      // then
      assertThat(result).isEqualTo(new WithdrawalChangeResult(accepted.toBuilder()
        .failedChecks(2)
        .statusHistory(List.of(TRIGGERED_AT_REQUEST, ACCEPTED_AT_REQUEST,
          settledAs(Withdrawal.Status.CONFIRMATION_PARKED, "no hash")))
        .build(), null));
    }

    @Test
    void shouldRefuseToCountAFailedCheckOfAWithdrawalNotAwaitingConfirmation() {
      // given
      var withdrawal = newWithdrawal();

      // when / then
      assertThatThrownBy(() -> withdrawal.recordFailedCheck(2, "no hash", SETTLE_CLOCK))
        .isInstanceOf(WithdrawalStateMachineException.class)
        .hasMessage("Withdrawal %s cannot move from SEND_TRIGGERED to CONFIRMATION_PARKED"
          .formatted(withdrawal.publicId()));
    }
  }

  @Nested
  class WhenSettled {

    @Test
    void shouldRefuseToCompleteItAgain() {
      // given
      var completed = completedWithdrawal();

      // when / then
      assertThatThrownBy(() -> completed.complete(TRANSACTION_HASH, FEE, SETTLE_CLOCK))
        .isInstanceOf(WithdrawalStateMachineException.class)
        .hasMessage("Withdrawal %s cannot move from CONFIRMATION_COMPLETED to CONFIRMATION_COMPLETED"
          .formatted(completed.publicId()));
    }

    @Test
    void shouldRefuseToFailARefusedWithdrawalAgain() {
      // given
      var refused = refusedWithdrawal();

      // when / then
      assertThatThrownBy(() -> refused.failConfirmation(SOME_FAILURE, SETTLE_CLOCK))
        .isInstanceOf(WithdrawalStateMachineException.class)
        .hasMessage("Withdrawal %s cannot move from SEND_FAILED to CONFIRMATION_FAILED".formatted(refused.publicId()));
    }
  }

  @Nested
  class WhenBoundingAReason {

    @Test
    void shouldKeepAReasonThatFits() {
      // given
      var reason = "r".repeat(Withdrawal.MAX_REASON_LENGTH);

      // when
      var bounded = Withdrawal.bounded(reason);

      // then
      assertThat(bounded).isEqualTo(reason);
    }

    @Test
    void shouldCutALongReasonToTheColumn() {
      // when
      var bounded = Withdrawal.bounded("r".repeat(300));

      // then
      assertThat(bounded).isEqualTo("r".repeat(252) + "...");
    }

    @Test
    void shouldNotCutASurrogatePairInHalf() {
      // given
      var reason = "r".repeat(251) + "😀" + "r".repeat(10);

      // when
      var bounded = Withdrawal.bounded(reason);

      // then
      assertThat(bounded).isEqualTo("r".repeat(251) + "...");
    }
  }
}
