package com.cryptoswap.exchange.domain.exchange;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.SOME_COOLDOWN_START_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.expiredCoolingExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.finishedCoolingExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.SOME_COOLDOWN_REFUND_FEE;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownReview;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownScreeningReference;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withAddressForMovedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withHeldCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMoveFailedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withMovedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreenedCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreeningCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withWaitingCooldownDeposit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositStep;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundFeeQuote;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExtraDepositStepperTest {

  @Mock
  private ExchangeRepository exchanges;
  @Mock
  private RefundFeeProvider refundFees;
  @Mock
  private ExchangeCommandHandler commandHandler;

  @InjectMocks
  private ExtraDepositStepper stepper;

  @Test
  void shouldReadTheFeeBeforeRefundingAScreenedBtcCooldownDeposit() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withScreenedCooldownDeposit(finishedCoolingExchange())));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_COOLDOWN_REFUND_FEE);
    given(commandHandler.nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
      RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE))).willReturn(ExtraDepositStep.WAITING_FOR_A_CHANGE);

    // when
    var actual = stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    assertThat(actual).isEqualTo(ExtraDepositStep.WAITING_FOR_A_CHANGE);
  }

  @Test
  void shouldReadTheFeeBeforeRefundingAHeldDepositAfterReview() {
    // given
    var held = withHeldCooldownDeposit(finishedCoolingExchange(), ScreeningDecision.HOLD);
    var decided = new ExchangeStateUpdater().apply(held, held.reviewCooldownDepositSteps(EXTRA_TRANSFER_ID,
      cooldownReview(CooldownReviewAction.Kind.REFUND, "8a4f3b5c-6d7e-4f8a-9b0c-1d2e3f4a5b6c",
        cooldownScreeningReference(held), false, SOME_COOLDOWN_START_CLOCK),
      SOME_COOLDOWN_START_CLOCK))
      .getLast().exchange();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(decided));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_COOLDOWN_REFUND_FEE);
    given(commandHandler.nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
      RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE))).willReturn(ExtraDepositStep.WAITING_FOR_A_CHANGE);

    // when
    var actual = stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    assertThat(actual).isEqualTo(ExtraDepositStep.WAITING_FOR_A_CHANGE);
  }

  @Test
  void shouldStepAgainWhenAnOperatorOrderLeftTheDepositWithNothingToWaitFor() {
    // given
    var cooling = expiredCoolingExchangeWithoutRefundAddress();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(
      Optional.of(withMoveFailedCooldownDeposit(cooling)), Optional.of(withWaitingCooldownDeposit(cooling)),
      Optional.of(withWaitingCooldownDeposit(cooling)));
    var moveDue = ExtraDepositStep.waitingUntil(SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK.instant());
    given(commandHandler.nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ))
      .willReturn(ExtraDepositStep.WAITING_FOR_A_CHANGE, moveDue);

    // when
    var actual = stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    assertThat(actual).isEqualTo(moveDue);
  }

  @Test
  void shouldAnswerAnUnusableFeeAsRefused() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withScreenedCooldownDeposit(finishedCoolingExchange())));
    given(refundFees.refundFeeOf(Asset.BTC)).willThrow(DependencyRefusedException.unusableAnswer("custody-service",
      "no fee", null));

    // when
    stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    then(commandHandler).should().nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, RefundFeeQuote.REFUSED);
  }

  @Test
  void shouldAnswerAnUnavailableFeeReadAsRefusedSoAnOperatorCanAct() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withScreenedCooldownDeposit(finishedCoolingExchange())));
    given(refundFees.refundFeeOf(Asset.BTC)).willThrow(DependencyUnavailableException.of("custody-service", 503,
      new IllegalStateException("down")));

    // when
    stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    then(commandHandler).should().nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, RefundFeeQuote.REFUSED);
  }

  @Test
  void shouldNotReadTheFeeWhenNoRefundIsDue() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withScreeningCooldownDeposit(finishedCoolingExchange())));

    // when
    stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    then(refundFees).shouldHaveNoInteractions();
    then(commandHandler).should().nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, RefundFeeQuote.NOT_READ);
  }

  @Test
  void shouldReadTheFeeAndMoveAWaitingDepositAtTheWakeUp() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withWaitingCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress())));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_COOLDOWN_REFUND_FEE);

    // when
    stepper.wakeUp(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK.instant());

    // then
    then(commandHandler).should().moveExtraDepositToHolding(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
      RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE));
  }

  @Test
  void shouldMoveWithARefusedFeeWhenCustodyServiceGivesNone() {
    // given
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID))
      .willReturn(Optional.of(withWaitingCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress())));
    given(refundFees.refundFeeOf(Asset.BTC)).willThrow(DependencyUnavailableException.of("custody-service", 503,
      new IllegalStateException("down")));

    // when
    stepper.wakeUp(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, SOME_COOLDOWN_DEPOSIT_MOVE_CLOCK.instant());

    // then
    then(commandHandler).should().moveExtraDepositToHolding(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
      RefundFeeQuote.REFUSED);
  }

  @Test
  void shouldReleaseTheAddressAtAWakeUpAfterTheMove() {
    // given
    var moved = withMovedCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());
    var releaseAt = Objects.requireNonNull(moved.depositAddressCooldown()).endsAt();
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(moved));

    // when
    stepper.wakeUp(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, releaseAt);

    // then
    then(refundFees).shouldHaveNoInteractions();
    then(commandHandler).should().releaseAddressAfterCooldown(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID, releaseAt);
  }

  @Test
  void shouldReadTheClaimFeeWhenAnAddressIsOnFileForADepositInTheHoldingWallet() {
    // given
    var addressed = withAddressForMovedCooldownDeposit(expiredCoolingExchangeWithoutRefundAddress());
    given(exchanges.findByPublicId(SOME_EXCHANGE_ID)).willReturn(Optional.of(addressed));
    given(refundFees.refundFeeOf(Asset.BTC)).willReturn(SOME_COOLDOWN_REFUND_FEE);

    // when
    stepper.next(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID);

    // then
    then(commandHandler).should().nextExtraDepositStep(SOME_EXCHANGE_ID, EXTRA_TRANSFER_ID,
      RefundFeeQuote.of(SOME_COOLDOWN_REFUND_FEE));
  }
}
